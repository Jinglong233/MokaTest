package com.mokatest.platform.demos.qa.ai.requirementreview.service;

import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.util.SaResult;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.mokatest.platform.demos.ai.service.AiChatClientProvider;
import com.mokatest.platform.demos.ai.service.AiUsageRecorder;
import com.mokatest.platform.demos.config.saTokenConfig.ProjectContextHolder;
import com.mokatest.platform.demos.config.saTokenConfig.TeamContextHolder;
import com.mokatest.platform.demos.exception.BusinessException;
import com.mokatest.platform.demos.qa.ai.common.RequirementContextSnapshotService;
import com.mokatest.platform.demos.qa.ai.requirementreview.domain.AiRequirementReview;
import com.mokatest.platform.demos.qa.ai.requirementreview.dto.RequirementReviewFinding;
import com.mokatest.platform.demos.qa.ai.requirementreview.dto.RequirementReviewFindingUpdate;
import com.mokatest.platform.demos.qa.ai.requirementreview.dto.RequirementReviewRequest;
import com.mokatest.platform.demos.qa.ai.requirementreview.mapper.AiRequirementReviewMapper;
import com.mokatest.platform.demos.qa.ai.requirementreview.stream.RequirementReviewStreamRegistry;
import com.mokatest.platform.demos.qa.ai.requirementreview.stream.RequirementReviewStreamState;
import com.mokatest.platform.demos.qa.common.ProjectEntityGuard;
import com.mokatest.platform.demos.qa.domain.Requirement;
import com.mokatest.platform.demos.qa.mapper.RequirementMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;

/**
 * AI 需求评审：发起或停止评审、流式输出问题、保留历史记录、处理问题状态与重评对比。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiRequirementReviewService {

    public static final String STATUS_RUNNING = "RUNNING";
    public static final String STATUS_COMPLETED = "COMPLETED";
    public static final String STATUS_STOPPED = "STOPPED";
    public static final String STATUS_FAILED = "FAILED";

    private static final Set<String> FINDING_STATUSES = Set.of(
            "OPEN", "ADOPTED", "PENDING_CONFIRM", "IGNORED", "RESOLVED");

    private static final Map<String, String> STATUS_LABELS = Map.of(
            STATUS_RUNNING, "评审中",
            STATUS_COMPLETED, "已完成",
            STATUS_STOPPED, "已停止",
            STATUS_FAILED, "评审失败");

    private static final Duration MODEL_TIMEOUT = Duration.ofMinutes(5);
    private static final int MAX_RECORD_LIST = 50;

    private final AiRequirementReviewMapper reviewMapper;
    private final RequirementMapper requirementMapper;
    private final RequirementContextSnapshotService snapshotService;
    private final AiChatClientProvider chatClientProvider;
    private final AiUsageRecorder usageRecorder;
    private final RequirementReviewStreamRegistry registry;
    private final ExecutorService aiExecutor;
    private final RequirementReviewPromptService promptService;

    // ==================== 接口实现 ====================

    /**
     * 发起需求评审（SSE），每次评审独立创建记录。
     */
    public Flux<ServerSentEvent<String>> stream(RequirementReviewRequest request) {
        Integer projectId = requireProjectId();
        if (request == null) {
            throw new BusinessException("缺少请求参数");
        }
        if (request.getRequirementId() == null) {
            throw new BusinessException("requirementId 不能为空");
        }
        int userId = StpUtil.getLoginIdAsInt();
        Integer teamId = TeamContextHolder.getTeamId();
        Requirement requirement = ProjectEntityGuard.requireInProject(
                requirementMapper.selectById(request.getRequirementId()));
        if (!StringUtils.hasText(requirement.getTitle()) && !StringUtils.hasText(requirement.getDescription())) {
            throw new BusinessException("需求内容为空，无法发起评审");
        }
        ensureNoRunningReview(projectId, requirement.getId());
        ChatClient chatClient = chatClientProvider.getChatClient(projectId);
        AiRequirementReview previous = findPreviousCompleted(projectId, requirement.getId());
        List<RequirementReviewFinding> previousFindings = previous == null
                ? new ArrayList<>() : parseFindings(previous.getFindings());
        Map<String, Object> snapshot = snapshotService.buildSnapshot(projectId, requirement);

        Date now = new Date();
        AiRequirementReview review = new AiRequirementReview();
        review.setReviewNo(newReviewNo());
        review.setProjectId(projectId);
        review.setRequirementId(requirement.getId());
        review.setStatus(STATUS_RUNNING);
        review.setInputSnapshot(JSON.toJSONString(snapshot));
        review.setFindings("[]");
        review.setPreviousReviewId(previous == null ? null : previous.getId());
        review.setCreateUserId(userId);
        review.setCreateTime(now);
        review.setUpdateTime(now);
        review.setIsDeleted(0);
        try {
            reviewMapper.insert(review);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException("该需求正在评审中");
        }

        RequirementReviewStreamState state = new RequirementReviewStreamState(
                review.getReviewNo(), projectId, teamId, userId);
        if (registry.register(state) == null) {
            throw new BusinessException("该需求正在评审中");
        }
        emitStart(state);
        String reviewNo = review.getReviewNo();
        aiExecutor.execute(() -> {
            try {
                runReview(state, chatClient, reviewNo, snapshot, previousFindings);
            } catch (Exception e) {
                log.error("需求评审异常 reviewNo={}", reviewNo, e);
                handleUnexpected(state);
            }
        });
        return state.flux();
    }

    /**
     * 流式重连：有活跃流时回放事件；否则直接返回阶段和最新详情。
     */
    public Flux<ServerSentEvent<String>> reconnect(String reviewNo) {
        requireProjectId();
        AiRequirementReview review = loadRecord(requireReviewNo(reviewNo));
        RequirementReviewStreamState state = registry.get(review.getReviewNo());
        if (state != null && !state.isFinalized()) {
            return state.flux();
        }
        return Flux.just(
                sse("stage", JSON.toJSONString(Map.of("stage", "REVIEW"))),
                sse("result", JSON.toJSONString(buildView(review))));
    }

    /**
     * 停止进行中的评审；无活跃流时幂等返回。
     */
    public SaResult stop(String reviewNo) {
        requireProjectId();
        String no = requireReviewNo(reviewNo);
        AiRequirementReview review = ProjectEntityGuard.requireInProject(selectByReviewNo(no));
        RequirementReviewStreamState state = registry.get(no);
        if (state != null && !state.isFinalized()) {
            state.requestStop();
            return SaResult.ok();
        }
        recoverStaleIfNeeded(review);
        return SaResult.ok();
    }

    /**
     * 查询当前项目下某个需求（或全部需求）的评审记录列表。
     */
    public SaResult listRecords(Integer requirementId) {
        Integer projectId = requireProjectId();
        QueryWrapper<AiRequirementReview> wrapper = new QueryWrapper<AiRequirementReview>()
                .eq("project_id", projectId)
                .orderByDesc("create_time")
                .orderByDesc("id")
                .last("LIMIT " + MAX_RECORD_LIST);
        if (requirementId != null) {
            wrapper.eq("requirement_id", requirementId);
        }
        List<AiRequirementReview> records = reviewMapper.selectList(wrapper);
        List<Map<String, Object>> summaries = new ArrayList<>();
        for (AiRequirementReview record : records) {
            recoverStaleIfNeeded(record);
            summaries.add(buildSummary(record));
        }
        return SaResult.ok().setData(summaries);
    }

    /**
     * 查询评审详情。
     */
    public SaResult getRecord(String reviewNo) {
        requireProjectId();
        AiRequirementReview review = loadRecord(requireReviewNo(reviewNo));
        return SaResult.ok().setData(buildView(review));
    }

    /**
     * 保存问题处理结果：只更新处理状态、确认答复与处理人，不改问题正文。
     */
    @Transactional(rollbackFor = Exception.class)
    public SaResult saveFindings(String reviewNo, List<RequirementReviewFindingUpdate> updates) {
        requireProjectId();
        int userId = StpUtil.getLoginIdAsInt();
        String no = requireReviewNo(reviewNo);
        AiRequirementReview review = lockRecord(no);
        if (STATUS_RUNNING.equals(review.getStatus()) || registry.isActive(no)) {
            throw new BusinessException("评审进行中，无法处理问题");
        }
        if (updates == null || updates.isEmpty()) {
            throw new BusinessException("问题处理列表不能为空");
        }
        List<RequirementReviewFinding> findings = parseFindings(review.getFindings());
        Map<String, RequirementReviewFinding> findingById = new LinkedHashMap<>();
        for (RequirementReviewFinding finding : findings) {
            if (finding != null && StringUtils.hasText(finding.getFindingId())) {
                findingById.put(finding.getFindingId(), finding);
            }
        }
        Date now = new Date();
        Set<String> seen = new LinkedHashSet<>();
        for (RequirementReviewFindingUpdate update : updates) {
            if (update == null) {
                continue;
            }
            String findingId = trimToNull(update.getFindingId());
            if (findingId == null) {
                throw new BusinessException("findingId 不能为空");
            }
            if (!seen.add(findingId)) {
                throw new BusinessException("问题标识重复");
            }
            RequirementReviewFinding finding = findingById.get(findingId);
            if (finding == null) {
                throw new BusinessException("问题不存在或已失效，请刷新后重试");
            }
            String status = trimToNull(update.getStatus());
            status = status == null ? null : status.toUpperCase(Locale.ROOT);
            if (status == null || !FINDING_STATUSES.contains(status)) {
                throw new BusinessException("问题处理状态不合法");
            }
            finding.setStatus(status);
            if ("OPEN".equals(status)) {
                finding.setConfirmAnswer(null);
                finding.setHandledUserId(null);
                finding.setHandledTime(null);
            } else {
                finding.setConfirmAnswer(trimToNull(update.getConfirmAnswer()));
                finding.setHandledUserId(userId);
                finding.setHandledTime(now);
            }
        }
        if (seen.isEmpty()) {
            throw new BusinessException("问题处理列表不能为空");
        }
        UpdateWrapper<AiRequirementReview> wrapper = baseUpdate(no)
                .set("findings", JSON.toJSONString(findings))
                .set("update_time", now);
        if (reviewMapper.update(null, wrapper) == 0) {
            throw new BusinessException("评审记录已变化，请刷新后重试");
        }
        return SaResult.ok().setData(buildView(reloadRecord(no)));
    }

    /**
     * 逻辑删除评审记录；进行中的评审先请求停止。
     */
    public SaResult deleteRecord(String reviewNo) {
        requireProjectId();
        String no = requireReviewNo(reviewNo);
        AiRequirementReview review = loadRecord(no);
        RequirementReviewStreamState state = registry.get(review.getReviewNo());
        if (state != null && !state.isFinalized()) {
            state.requestStop();
        }
        Date now = new Date();
        UpdateWrapper<AiRequirementReview> wrapper = baseUpdate(no)
                .set("is_deleted", 1)
                .set("deleted_at", now)
                .set("update_time", now);
        if (reviewMapper.update(null, wrapper) == 0) {
            throw new BusinessException("评审记录已变化，请刷新后重试");
        }
        return SaResult.ok();
    }

    // ==================== 异步评审 ====================

    private void runReview(RequirementReviewStreamState state, ChatClient chatClient, String reviewNo,
                           Map<String, Object> snapshot, List<RequirementReviewFinding> previousFindings) {
        List<RequirementReviewFinding> findings = null;
        String lastError = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            if (state.isStopRequested()) {
                break;
            }
            String system = promptService.systemPrompt();
            String user = promptService.buildInput(snapshot, previousFindings);
            ModelCallResult call = callStreamingModel(chatClient, system, user,
                    AiUsageRecorder.SCENE_REQUIREMENT_REVIEW, "需求评审", state);
            if (call.stopped || state.isStopRequested()) {
                break;
            }
            if (call.error != null) {
                lastError = call.error;
                break;
            }
            try {
                findings = promptService.parseFindings(call.content.toString(), previousFindings);
                lastError = null;
                break;
            } catch (IllegalArgumentException e) {
                lastError = e.getMessage();
            }
        }
        if (state.isStopRequested()) {
            finalizeStopped(state);
            return;
        }
        if (findings == null) {
            failReview(state, lastError == null ? "需求评审失败" : lastError);
            return;
        }
        UpdateWrapper<AiRequirementReview> wrapper = baseUpdate(reviewNo)
                .eq("status", STATUS_RUNNING)
                .set("findings", JSON.toJSONString(findings))
                .set("status", STATUS_COMPLETED)
                .set("last_error", null)
                .set("update_time", new Date());
        if (reviewMapper.update(null, wrapper) == 0) {
            finishStream(state, "error", "评审状态已变化，请刷新后重试");
            return;
        }
        AiRequirementReview fresh = selectByReviewNo(reviewNo);
        finishStream(state, "result", JSON.toJSONString(buildView(fresh)));
    }

    private void failReview(RequirementReviewStreamState state, String error) {
        String message = truncate(error, 1000);
        UpdateWrapper<AiRequirementReview> wrapper = baseUpdate(state.getReviewNo())
                .eq("status", STATUS_RUNNING)
                .set("status", STATUS_FAILED)
                .set("last_error", message)
                .set("update_time", new Date());
        reviewMapper.update(null, wrapper);
        finishStream(state, "error", error);
    }

    private void finalizeStopped(RequirementReviewStreamState state) {
        UpdateWrapper<AiRequirementReview> wrapper = baseUpdate(state.getReviewNo())
                .eq("status", STATUS_RUNNING)
                .set("status", STATUS_STOPPED)
                .set("last_error", "已停止评审")
                .set("update_time", new Date());
        reviewMapper.update(null, wrapper);
        finishStream(state, "stopped", "已停止评审");
    }

    private void handleUnexpected(RequirementReviewStreamState state) {
        if (state.isFinalized()) {
            return;
        }
        if (state.isStopRequested()) {
            finalizeStopped(state);
        } else {
            failReview(state, "需求评审失败，请稍后重试");
        }
    }

    private ModelCallResult callStreamingModel(ChatClient chatClient, String system, String user, String scene,
                                               String promptSummary, RequirementReviewStreamState state) {
        ModelCallResult result = new ModelCallResult();
        long startedAt = System.currentTimeMillis();
        try {
            chatClient.prompt()
                    .system(system)
                    .user(user)
                    .stream()
                    .chatResponse()
                    .takeUntilOther(state.stopSignal())
                    .timeout(MODEL_TIMEOUT)
                    .doOnNext(response -> {
                        if (response == null || state.isStopRequested()) {
                            return;
                        }
                        if (response.getResult() != null && response.getResult().getOutput() != null) {
                            String text = response.getResult().getOutput().getText();
                            if (text != null && !text.isEmpty()) {
                                result.content.append(text);
                                state.emitDelta(text);
                            }
                            if (response.getResult().getMetadata() != null
                                    && response.getResult().getMetadata().getFinishReason() != null) {
                                result.finishReason = response.getResult().getMetadata().getFinishReason();
                            }
                        }
                        ChatResponseMetadata metadata = response.getMetadata();
                        if (metadata != null) {
                            if (StringUtils.hasText(metadata.getModel())) {
                                result.modelName = metadata.getModel();
                            }
                            Usage usage = metadata.getUsage();
                            if (usage != null) {
                                result.inputTokens = usage.getPromptTokens();
                                result.outputTokens = usage.getCompletionTokens();
                            }
                        }
                    })
                    .then()
                    .block();
        } catch (Exception e) {
            if (isTimeout(e)) {
                result.error = "模型调用超时";
            } else {
                result.error = StringUtils.hasText(e.getMessage()) ? e.getMessage() : "模型调用失败";
            }
            log.warn("需求评审模型调用失败 reviewNo={} scene={}: {}", state.getReviewNo(), scene, e.getMessage());
        }
        result.stopped = state.isStopRequested();
        String finishReason = result.stopped ? "abort"
                : (StringUtils.hasText(result.finishReason) ? result.finishReason
                : (result.error == null ? "stop" : "error"));
        boolean success = result.error == null && !result.stopped;
        usageRecorder.record(state.getProjectId(), state.getTeamId(), state.getUserId(), scene,
                result.modelName, result.inputTokens, result.outputTokens, finishReason,
                System.currentTimeMillis() - startedAt, success, result.error, promptSummary);
        return result;
    }

    private void emitStart(RequirementReviewStreamState state) {
        state.emitJson("record", state.recordEvent());
        state.emitJson("stage", Map.of("stage", "REVIEW"));
    }

    private void finishStream(RequirementReviewStreamState state, String event, String data) {
        if (!state.markFinalized()) {
            return;
        }
        state.emit(event, data == null ? "" : data);
        state.complete();
        registry.remove(state.getReviewNo(), state);
    }

    private static ServerSentEvent<String> sse(String event, String data) {
        return ServerSentEvent.builder(data == null ? "" : data).event(event).build();
    }

    // ==================== 数据校验与转换 ====================

    private void ensureNoRunningReview(Integer projectId, Integer requirementId) {
        List<AiRequirementReview> running = reviewMapper.selectList(new QueryWrapper<AiRequirementReview>()
                .eq("project_id", projectId)
                .eq("requirement_id", requirementId)
                .eq("status", STATUS_RUNNING));
        if (running == null) {
            return;
        }
        for (AiRequirementReview record : running) {
            recoverStaleIfNeeded(record);
            if (STATUS_RUNNING.equals(record.getStatus())) {
                throw new BusinessException("该需求正在评审中");
            }
        }
    }

    private AiRequirementReview findPreviousCompleted(Integer projectId, Integer requirementId) {
        return reviewMapper.selectOne(new QueryWrapper<AiRequirementReview>()
                .eq("project_id", projectId)
                .eq("requirement_id", requirementId)
                .eq("status", STATUS_COMPLETED)
                .orderByDesc("create_time")
                .orderByDesc("id")
                .last("LIMIT 1"));
    }

    private boolean isRequirementChanged(AiRequirementReview review) {
        return snapshotService.isRequirementChanged(parseSnapshot(review),
                review.getProjectId(), review.getRequirementId());
    }

    private Map<String, Object> buildView(AiRequirementReview review) {
        List<RequirementReviewFinding> findings = parseFindings(review.getFindings());
        Map<String, Object> view = new LinkedHashMap<>(buildSummary(review));
        view.put("inputSnapshot", parseSnapshot(review));
        view.put("findings", findings);
        AiRequirementReview previous = review.getPreviousReviewId() == null
                ? null : reviewMapper.selectById(review.getPreviousReviewId());
        if (previous != null && Objects.equals(previous.getProjectId(), review.getProjectId())) {
            view.put("previousReviewNo", previous.getReviewNo());
            view.put("comparison", buildComparison(findings, previous));
        } else {
            view.put("previousReviewNo", null);
            view.put("comparison", null);
        }
        return view;
    }

    private Map<String, Object> buildComparison(List<RequirementReviewFinding> currentFindings,
                                                AiRequirementReview previous) {
        List<RequirementReviewFinding> previousFindings = parseFindings(previous.getFindings());
        Set<String> previousIds = new LinkedHashSet<>();
        for (RequirementReviewFinding finding : previousFindings) {
            if (finding != null && StringUtils.hasText(finding.getFindingId())) {
                previousIds.add(finding.getFindingId());
            }
        }
        List<RequirementReviewFinding> newFindings = new ArrayList<>();
        List<RequirementReviewFinding> continuingFindings = new ArrayList<>();
        Set<String> matchedIds = new LinkedHashSet<>();
        for (RequirementReviewFinding finding : currentFindings) {
            String previousId = finding == null ? null : finding.getPreviousFindingId();
            if (previousId != null && previousIds.contains(previousId)) {
                continuingFindings.add(finding);
                matchedIds.add(previousId);
            } else {
                newFindings.add(finding);
            }
        }
        List<RequirementReviewFinding> notDetectedFindings = new ArrayList<>();
        for (RequirementReviewFinding finding : previousFindings) {
            if (finding != null && StringUtils.hasText(finding.getFindingId())
                    && !matchedIds.contains(finding.getFindingId())) {
                notDetectedFindings.add(finding);
            }
        }
        Map<String, Object> comparison = new LinkedHashMap<>();
        comparison.put("previousReviewNo", previous.getReviewNo());
        comparison.put("newFindings", newFindings);
        comparison.put("continuingFindings", continuingFindings);
        comparison.put("notDetectedFindings", notDetectedFindings);
        return comparison;
    }

    private Map<String, Object> buildSummary(AiRequirementReview review) {
        List<RequirementReviewFinding> findings = parseFindings(review.getFindings());
        int blockerCount = 0;
        int majorCount = 0;
        int minorCount = 0;
        int openCount = 0;
        for (RequirementReviewFinding finding : findings) {
            if (finding == null) {
                continue;
            }
            if ("BLOCKER".equals(finding.getSeverity())) {
                blockerCount++;
            } else if ("MINOR".equals(finding.getSeverity())) {
                minorCount++;
            } else {
                majorCount++;
            }
            if ("OPEN".equals(finding.getStatus())) {
                openCount++;
            }
        }
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("reviewNo", review.getReviewNo());
        summary.put("requirementId", review.getRequirementId());
        summary.put("status", review.getStatus());
        summary.put("statusLabel", STATUS_LABELS.getOrDefault(review.getStatus(), review.getStatus()));
        summary.put("requirementChanged", isRequirementChanged(review));
        summary.put("blockerCount", blockerCount);
        summary.put("majorCount", majorCount);
        summary.put("minorCount", minorCount);
        summary.put("totalCount", findings.size());
        summary.put("openCount", openCount);
        summary.put("previousReviewId", review.getPreviousReviewId());
        summary.put("lastError", review.getLastError());
        summary.put("createUserId", review.getCreateUserId());
        summary.put("createTime", review.getCreateTime());
        summary.put("updateTime", review.getUpdateTime());
        RequirementReviewStreamState state = registry.get(review.getReviewNo());
        summary.put("activeStream", state != null && !state.isFinalized());
        return summary;
    }

    // ==================== 基础查询与辅助 ====================

    private AiRequirementReview loadRecord(String reviewNo) {
        String no = requireReviewNo(reviewNo);
        AiRequirementReview review = ProjectEntityGuard.requireInProject(selectByReviewNo(no));
        recoverStaleIfNeeded(review);
        return review;
    }

    private AiRequirementReview lockRecord(String reviewNo) {
        String no = requireReviewNo(reviewNo);
        AiRequirementReview review = reviewMapper.selectOne(new QueryWrapper<AiRequirementReview>()
                .eq("review_no", no)
                .last("FOR UPDATE"));
        return ProjectEntityGuard.requireInProject(review);
    }

    private AiRequirementReview selectByReviewNo(String reviewNo) {
        if (!StringUtils.hasText(reviewNo)) {
            return null;
        }
        return reviewMapper.selectOne(new QueryWrapper<AiRequirementReview>()
                .eq("review_no", reviewNo)
                .last("LIMIT 1"));
    }

    private AiRequirementReview reloadRecord(String reviewNo) {
        AiRequirementReview review = selectByReviewNo(reviewNo);
        return ProjectEntityGuard.requireInProject(review);
    }

    private void recoverStaleIfNeeded(AiRequirementReview review) {
        if (review == null || !STATUS_RUNNING.equals(review.getStatus())) {
            return;
        }
        if (registry.isActive(review.getReviewNo())) {
            return;
        }
        Date now = new Date();
        UpdateWrapper<AiRequirementReview> wrapper = baseUpdate(review.getReviewNo())
                .eq("status", STATUS_RUNNING)
                .set("status", STATUS_FAILED)
                .set("last_error", "上次评审已中断")
                .set("update_time", now);
        if (reviewMapper.update(null, wrapper) > 0) {
            review.setStatus(STATUS_FAILED);
            review.setLastError("上次评审已中断");
            review.setUpdateTime(now);
        }
    }

    private UpdateWrapper<AiRequirementReview> baseUpdate(String reviewNo) {
        return new UpdateWrapper<AiRequirementReview>()
                .eq("review_no", reviewNo)
                .eq("is_deleted", 0);
    }

    private Map<String, Object> parseSnapshot(AiRequirementReview review) {
        if (review == null || !StringUtils.hasText(review.getInputSnapshot())) {
            return new LinkedHashMap<>();
        }
        try {
            JSONObject object = JSON.parseObject(review.getInputSnapshot());
            if (object == null) {
                return new LinkedHashMap<>();
            }
            return new LinkedHashMap<>(object);
        } catch (Exception e) {
            log.warn("解析需求评审快照失败 reviewNo={}: {}",
                    review.getReviewNo(), e.getMessage());
            return new LinkedHashMap<>();
        }
    }

    private List<RequirementReviewFinding> parseFindings(String json) {
        if (!StringUtils.hasText(json)) {
            return new ArrayList<>();
        }
        try {
            List<RequirementReviewFinding> list = JSON.parseArray(json, RequirementReviewFinding.class);
            return list == null ? new ArrayList<>() : list;
        } catch (Exception e) {
            log.warn("解析需求评审问题数据失败: {}", e.getMessage());
            return new ArrayList<>();
        }
    }

    private Integer requireProjectId() {
        Integer projectId = ProjectContextHolder.getProjectId();
        if (projectId == null) {
            throw new BusinessException("缺少项目上下文");
        }
        return projectId;
    }

    private String requireReviewNo(String reviewNo) {
        String no = trimToNull(reviewNo);
        if (no == null) {
            throw new BusinessException("reviewNo 不能为空");
        }
        return no;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static boolean isTimeout(Throwable error) {
        Throwable current = error;
        while (current != null) {
            if (current instanceof java.util.concurrent.TimeoutException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static String newReviewNo() {
        return "rr_" + UUID.randomUUID().toString().replace("-", "");
    }

    private static class ModelCallResult {
        private final StringBuilder content = new StringBuilder();
        private boolean stopped;
        private String error;
        private String modelName;
        private Integer inputTokens;
        private Integer outputTokens;
        private String finishReason;
    }
}
