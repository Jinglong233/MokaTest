package com.mokatest.platform.demos.qa.ai.casegen.service;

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
import com.mokatest.platform.demos.qa.ai.casegen.domain.AiCaseGenRecord;
import com.mokatest.platform.demos.qa.ai.casegen.dto.CaseGenAdoptRequest;
import com.mokatest.platform.demos.qa.ai.casegen.dto.CaseGenCaseDraft;
import com.mokatest.platform.demos.qa.ai.casegen.dto.CaseGenCasesRequest;
import com.mokatest.platform.demos.qa.ai.casegen.dto.CaseGenConfirmRequest;
import com.mokatest.platform.demos.qa.ai.casegen.dto.CaseGenPointsRequest;
import com.mokatest.platform.demos.qa.ai.casegen.dto.CaseGenTestPoint;
import com.mokatest.platform.demos.qa.ai.casegen.mapper.AiCaseGenRecordMapper;
import com.mokatest.platform.demos.qa.ai.casegen.stream.AiCaseGenStreamRegistry;
import com.mokatest.platform.demos.qa.ai.casegen.stream.AiCaseGenStreamState;
import com.mokatest.platform.demos.qa.ai.common.RequirementContextSnapshotService;
import com.mokatest.platform.demos.qa.common.ProjectEntityGuard;
import com.mokatest.platform.demos.qa.domain.Requirement;
import com.mokatest.platform.demos.qa.domain.TestCase;
import com.mokatest.platform.demos.qa.mapper.RequirementMapper;
import com.mokatest.platform.demos.qa.service.TestCaseService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.Usage;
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
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.stream.Collectors;

/**
 * AI 需求生成功能用例任务：测试点生成与确认、用例草稿生成与调整、采纳正式用例。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiCaseGenService {

    public static final String STATUS_POINTS_GENERATING = "POINTS_GENERATING";
    public static final String STATUS_POINTS_PENDING_CONFIRM = "POINTS_PENDING_CONFIRM";
    public static final String STATUS_POINTS_CONFIRMED = "POINTS_CONFIRMED";
    public static final String STATUS_CASES_GENERATING = "CASES_GENERATING";
    public static final String STATUS_CASES_PENDING_REVIEW = "CASES_PENDING_REVIEW";
    public static final String STATUS_COMPLETED = "COMPLETED";

    private static final String POINT_PENDING = "PENDING";
    private static final String POINT_GENERATING = "GENERATING";
    private static final String POINT_READY = "READY";
    private static final String POINT_FAILED = "FAILED";
    private static final String POINT_SKIPPED = "SKIPPED";

    private static final String DRAFT_ACTIVE = "ACTIVE";
    private static final String DRAFT_SUPERSEDED = "SUPERSEDED";

    private static final Set<String> PRIORITIES = Set.of("P0", "P1", "P2");
    private static final Map<String, String> STATUS_LABELS = Map.of(
            STATUS_POINTS_GENERATING, "测试点生成中",
            STATUS_POINTS_PENDING_CONFIRM, "待确认测试点",
            STATUS_POINTS_CONFIRMED, "已确认测试点",
            STATUS_CASES_GENERATING, "用例生成中",
            STATUS_CASES_PENDING_REVIEW, "待审核用例",
            STATUS_COMPLETED, "已完成");

    private static final Duration MODEL_TIMEOUT = Duration.ofMinutes(5);
    private static final int MAX_RECORD_LIST = 50;
    private static final int MAX_GENERATED_SUMMARY = 50;
    private static final int MAX_UNCOVERED_TITLES = 10;

    private final AiCaseGenRecordMapper recordMapper;
    private final RequirementMapper requirementMapper;
    private final AiChatClientProvider chatClientProvider;
    private final AiUsageRecorder usageRecorder;
    private final RequirementContextSnapshotService snapshotService;
    private final TestCaseService testCaseService;
    private final AiCaseGenStreamRegistry registry;
    private final ExecutorService aiExecutor;
    private final AiCaseGenPromptService promptService;

    // ==================== 接口实现 ====================

    /**
     * 生成测试点（无 recordNo 时创建任务并固定需求快照；有 recordNo 时按指令调整当前草稿）。
     */
    public Flux<ServerSentEvent<String>> pointsStream(CaseGenPointsRequest request) {
        Integer projectId = requireProjectId();
        if (request == null) {
            throw new BusinessException("缺少请求参数");
        }
        int userId = StpUtil.getLoginIdAsInt();
        Integer teamId = TeamContextHolder.getTeamId();
        String recordNo = trimToNull(request.getRecordNo());
        if (recordNo == null) {
            return startNewPointsStream(request, projectId, teamId, userId);
        }
        return adjustPointsStream(request, recordNo, projectId, teamId, userId);
    }

    private Flux<ServerSentEvent<String>> startNewPointsStream(CaseGenPointsRequest request, Integer projectId,
                                                               Integer teamId, int userId) {
        if (request.getRequirementId() == null) {
            throw new BusinessException("requirementId 不能为空");
        }
        Requirement requirement = ProjectEntityGuard.requireInProject(
                requirementMapper.selectById(request.getRequirementId()));
        if (!StringUtils.hasText(requirement.getTitle()) && !StringUtils.hasText(requirement.getDescription())) {
            throw new BusinessException("需求内容为空，无法生成测试点");
        }
        ChatClient chatClient = chatClientProvider.getChatClient(projectId);

        Map<String, Object> snapshot = snapshotService.buildSnapshot(projectId, requirement);
        Date now = new Date();
        AiCaseGenRecord record = new AiCaseGenRecord();
        record.setRecordNo(newRecordNo());
        record.setProjectId(projectId);
        record.setRequirementId(requirement.getId());
        record.setStatus(STATUS_POINTS_GENERATING);
        record.setInputSnapshot(JSON.toJSONString(snapshot));
        record.setTestPointsDraft("[]");
        record.setTestPointsConfirmed("[]");
        record.setCaseDrafts("[]");
        record.setCreateUserId(userId);
        record.setCreateTime(now);
        record.setUpdateTime(now);
        record.setIsDeleted(0);
        recordMapper.insert(record);

        AiCaseGenStreamState state = new AiCaseGenStreamState(record.getRecordNo(),
                AiCaseGenStreamState.KIND_POINTS, null, projectId, teamId, userId);
        if (registry.register(state) == null) {
            throw new BusinessException("当前任务正在生成中，请先停止");
        }
        emitStart(state, "TEST_POINTS");
        String recordNo = record.getRecordNo();
        aiExecutor.execute(() -> {
            try {
                runPointsGeneration(state, chatClient, recordNo, snapshot,
                        new ArrayList<>(), request.getInstruction());
            } catch (Exception e) {
                log.error("测试点生成异常 recordNo={}", recordNo, e);
                handlePointsUnexpected(state);
            }
        });
        return state.flux();
    }

    private Flux<ServerSentEvent<String>> adjustPointsStream(CaseGenPointsRequest request, String recordNo,
                                                             Integer projectId, Integer teamId, int userId) {
        AiCaseGenRecord record = loadRecord(recordNo);
        if (!STATUS_POINTS_PENDING_CONFIRM.equals(record.getStatus())) {
            throw new BusinessException("当前阶段不能调整测试点");
        }
        if (registry.isActive(recordNo)) {
            throw new BusinessException("当前任务正在生成中，请先停止");
        }
        ChatClient chatClient = chatClientProvider.getChatClient(projectId);
        Map<String, Object> snapshot = parseSnapshot(record);
        List<CaseGenTestPoint> currentPoints = parsePoints(record.getTestPointsDraft());

        AiCaseGenStreamState state = new AiCaseGenStreamState(recordNo,
                AiCaseGenStreamState.KIND_POINTS, null, projectId, teamId, userId);
        if (registry.register(state) == null) {
            throw new BusinessException("当前任务正在生成中，请先停止");
        }
        UpdateWrapper<AiCaseGenRecord> wrapper = baseUpdate(recordNo)
                .eq("status", STATUS_POINTS_PENDING_CONFIRM)
                .set("status", STATUS_POINTS_GENERATING)
                .set("last_error", null)
                .set("update_time", new Date());
        if (recordMapper.update(null, wrapper) == 0) {
            registry.remove(recordNo, state);
            throw new BusinessException("任务状态已变化，请刷新后重试");
        }
        emitStart(state, "TEST_POINTS");
        aiExecutor.execute(() -> {
            try {
                runPointsGeneration(state, chatClient, recordNo, snapshot, currentPoints,
                        request.getInstruction());
            } catch (Exception e) {
                log.error("测试点生成异常 recordNo={}", recordNo, e);
                handlePointsUnexpected(state);
            }
        });
        return state.flux();
    }

    /**
     * 保存测试点草稿（仅待确认测试点阶段）。
     */
    public SaResult saveTestPoints(String recordNo, List<CaseGenTestPoint> testPoints) {
        requireProjectId();
        AiCaseGenRecord record = loadRecord(trimToNull(recordNo));
        ensureStatus(record, STATUS_POINTS_PENDING_CONFIRM, "当前阶段不能修改测试点");
        if (registry.isActive(record.getRecordNo())) {
            throw new BusinessException("当前任务正在生成中，请先停止");
        }
        List<CaseGenTestPoint> normalized = normalizePointsForSave(testPoints);
        UpdateWrapper<AiCaseGenRecord> wrapper = baseUpdate(record.getRecordNo())
                .eq("status", STATUS_POINTS_PENDING_CONFIRM)
                .set("test_points_draft", JSON.toJSONString(normalized))
                .set("last_error", null)
                .set("update_time", new Date());
        if (recordMapper.update(null, wrapper) == 0) {
            throw new BusinessException("任务状态已变化，请刷新后重试");
        }
        return SaResult.ok().setData(buildView(reloadRecord(record.getRecordNo())));
    }

    /**
     * 确认测试点：锁定测试点并进入用例生成阶段。
     */
    @Transactional(rollbackFor = Exception.class)
    public SaResult confirmTestPoints(String recordNo, CaseGenConfirmRequest request) {
        requireProjectId();
        int userId = StpUtil.getLoginIdAsInt();
        String no = requireRecordNo(recordNo);
        AiCaseGenRecord record = lockRecord(no);
        ensureStatus(record, STATUS_POINTS_PENDING_CONFIRM, "当前阶段不能确认测试点");
        if (registry.isActive(no)) {
            throw new BusinessException("当前任务正在生成中，请先停止");
        }
        assertRequirementCurrent(record, request == null ? null : request.getConfirmOutdated());

        List<CaseGenTestPoint> draft = parsePoints(record.getTestPointsDraft());
        List<CaseGenTestPoint> confirmed = new ArrayList<>();
        int includedCount = 0;
        Set<String> ids = new LinkedHashSet<>();
        for (int i = 0; i < draft.size(); i++) {
            CaseGenTestPoint point = draft.get(i);
            if (point == null) {
                continue;
            }
            String title = trimToNull(point.getTitle());
            if (title == null) {
                throw new BusinessException("测试点标题不能为空");
            }
            String tpId = trimToNull(point.getTpId());
            if (tpId == null || !ids.add(tpId)) {
                tpId = newId("tp_");
                ids.add(tpId);
            }
            point.setTpId(tpId);
            point.setTitle(title);
            point.setDescription(point.getDescription() == null ? "" : point.getDescription().trim());
            point.setQuotes(point.getQuotes() == null ? new ArrayList<>() : point.getQuotes());
            point.setSourceRefs(point.getSourceRefs() == null ? new ArrayList<>() : point.getSourceRefs());
            boolean included = !Boolean.FALSE.equals(point.getIncluded());
            point.setIncluded(included);
            point.setSort(confirmed.size());
            point.setCaseStatus(included ? POINT_PENDING : POINT_SKIPPED);
            point.setCaseError(null);
            if (included) {
                includedCount++;
            }
            confirmed.add(point);
        }
        if (includedCount == 0) {
            throw new BusinessException("请至少保留一个测试点再确认");
        }

        Date now = new Date();
        UpdateWrapper<AiCaseGenRecord> wrapper = baseUpdate(no)
                .eq("status", STATUS_POINTS_PENDING_CONFIRM)
                .set("test_points_draft", JSON.toJSONString(confirmed))
                .set("test_points_confirmed", JSON.toJSONString(confirmed))
                .set("status", STATUS_POINTS_CONFIRMED)
                .set("points_confirm_user_id", userId)
                .set("points_confirm_time", now)
                .set("last_error", null)
                .set("update_time", now);
        if (recordMapper.update(null, wrapper) == 0) {
            throw new BusinessException("任务状态已变化，请刷新后重试");
        }
        return SaResult.ok().setData(buildView(reloadRecord(no)));
    }

    /**
     * 生成或调整用例草稿（SSE）。
     */
    public Flux<ServerSentEvent<String>> casesStream(CaseGenCasesRequest request) {
        Integer projectId = requireProjectId();
        if (request == null) {
            throw new BusinessException("缺少请求参数");
        }
        String no = requireRecordNo(request.getRecordNo());
        AiCaseGenRecord record = loadRecord(no);
        if (registry.isActive(no)) {
            throw new BusinessException("当前任务正在生成中，请先停止");
        }
        if (!STATUS_POINTS_CONFIRMED.equals(record.getStatus())
                && !STATUS_CASES_PENDING_REVIEW.equals(record.getStatus())) {
            throw new BusinessException("当前阶段不能生成用例，请先确认测试点");
        }
        assertRequirementCurrent(record, request.getConfirmOutdated());
        if (!StringUtils.hasText(record.getTestPointsConfirmed())) {
            throw new BusinessException("请先确认测试点");
        }
        List<CaseGenTestPoint> confirmedPoints = parsePoints(record.getTestPointsConfirmed());
        if (confirmedPoints.isEmpty()) {
            throw new BusinessException("请先确认测试点");
        }
        String targetTpId = trimToNull(request.getTargetTpId());
        List<String> candidateTpIds = new ArrayList<>();
        if (targetTpId != null) {
            CaseGenTestPoint target = findPoint(confirmedPoints, targetTpId);
            if (target == null || Boolean.FALSE.equals(target.getIncluded())) {
                throw new BusinessException("测试点不存在或未纳入生成");
            }
            candidateTpIds.add(targetTpId);
        } else {
            for (CaseGenTestPoint point : confirmedPoints) {
                if (Boolean.FALSE.equals(point.getIncluded())) {
                    continue;
                }
                String status = point.getCaseStatus();
                if (!StringUtils.hasText(status) || POINT_PENDING.equals(status)
                        || POINT_FAILED.equals(status)) {
                    candidateTpIds.add(point.getTpId());
                }
            }
            if (candidateTpIds.isEmpty()) {
                throw new BusinessException("当前没有待生成的测试点（如需重新生成，请指定测试点）");
            }
        }

        int userId = StpUtil.getLoginIdAsInt();
        Integer teamId = TeamContextHolder.getTeamId();
        ChatClient chatClient = chatClientProvider.getChatClient(projectId);
        Map<String, Object> snapshot = parseSnapshot(record);
        List<CaseGenCaseDraft> allDrafts = parseCaseDrafts(record.getCaseDrafts());

        AiCaseGenStreamState state = new AiCaseGenStreamState(no,
                AiCaseGenStreamState.KIND_CASES, targetTpId, projectId, teamId, userId);
        if (registry.register(state) == null) {
            throw new BusinessException("当前任务正在生成中，请先停止");
        }
        UpdateWrapper<AiCaseGenRecord> wrapper = baseUpdate(no)
                .in("status", STATUS_POINTS_CONFIRMED, STATUS_CASES_PENDING_REVIEW)
                .set("status", STATUS_CASES_GENERATING)
                .set("last_error", null)
                .set("update_time", new Date());
        if (recordMapper.update(null, wrapper) == 0) {
            registry.remove(no, state);
            throw new BusinessException("任务状态已变化，请刷新后重试");
        }
        emitStart(state, "CASES");
        List<CaseGenTestPoint> points = new ArrayList<>(confirmedPoints);
        aiExecutor.execute(() -> {
            try {
                runCasesGeneration(state, chatClient, no, snapshot, points, allDrafts,
                        candidateTpIds, request.getInstruction());
            } catch (Exception e) {
                log.error("用例草稿生成异常 recordNo={}", no, e);
                if (state.isStopRequested()) {
                    finalizeCasesStopped(state, no, points, allDrafts);
                } else {
                    failCasesUnexpected(state, no);
                }
            }
        });
        return state.flux();
    }

    /**
     * 保存用例草稿编辑结果（仅待审核用例阶段）。
     */
    public SaResult saveDrafts(String recordNo, List<CaseGenCaseDraft> drafts) {
        requireProjectId();
        AiCaseGenRecord record = loadRecord(trimToNull(recordNo));
        ensureStatus(record, STATUS_CASES_PENDING_REVIEW, "当前阶段不能修改用例草稿");
        if (registry.isActive(record.getRecordNo())) {
            throw new BusinessException("当前任务正在生成中，请先停止");
        }
        List<CaseGenTestPoint> confirmed = parsePoints(record.getTestPointsConfirmed());
        Set<String> validTpIds = confirmed.stream()
                .filter(point -> !Boolean.FALSE.equals(point.getIncluded()))
                .map(CaseGenTestPoint::getTpId)
                .filter(StringUtils::hasText)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        List<CaseGenCaseDraft> existing = parseCaseDrafts(record.getCaseDrafts());
        List<CaseGenCaseDraft> normalized = normalizeDraftsForSave(drafts, existing, validTpIds);
        UpdateWrapper<AiCaseGenRecord> wrapper = baseUpdate(record.getRecordNo())
                .eq("status", STATUS_CASES_PENDING_REVIEW)
                .set("case_drafts", JSON.toJSONString(normalized))
                .set("last_error", null)
                .set("update_time", new Date());
        if (recordMapper.update(null, wrapper) == 0) {
            throw new BusinessException("任务状态已变化，请刷新后重试");
        }
        return SaResult.ok().setData(buildView(reloadRecord(record.getRecordNo())));
    }

    /**
     * 停止进行中的生成；无活跃流时幂等返回。
     */
    public SaResult stop(String recordNo, String tpId) {
        requireProjectId();
        String no = requireRecordNo(recordNo);
        AiCaseGenRecord record = ProjectEntityGuard.requireInProject(selectByRecordNo(no));
        AiCaseGenStreamState state = registry.get(no);
        if (state != null && !state.isFinalized()) {
            String requestedTpId = trimToNull(tpId);
            if (requestedTpId != null && !requestedTpId.equals(state.getCurrentTpId())) {
                throw new BusinessException("指定测试点当前未在生成");
            }
            state.requestStop();
            return SaResult.ok();
        }
        recoverStaleIfNeeded(record);
        return SaResult.ok();
    }

    /**
     * 流式重连：有活跃流时回放事件；否则直接返回阶段和最新详情。
     */
    public Flux<ServerSentEvent<String>> stream(String recordNo, String tpId) {
        requireProjectId();
        String no = requireRecordNo(recordNo);
        AiCaseGenRecord record = loadRecord(no);
        AiCaseGenStreamState state = registry.get(no);
        if (state != null && !state.isFinalized()) {
            return state.flux();
        }
        String stage = isPointsStage(record.getStatus()) ? "TEST_POINTS" : "CASES";
        return Flux.just(
                sse("stage", JSON.toJSONString(Map.of("stage", stage))),
                sse("result", JSON.toJSONString(buildView(record))));
    }

    /**
     * 查询任务详情。
     */
    public SaResult getRecord(String recordNo) {
        requireProjectId();
        AiCaseGenRecord record = loadRecord(trimToNull(recordNo));
        return SaResult.ok().setData(buildView(record));
    }

    /**
     * 查询当前项目下某个需求（或全部需求）的生成任务列表。
     */
    public SaResult listRecords(Integer requirementId) {
        Integer projectId = requireProjectId();
        QueryWrapper<AiCaseGenRecord> wrapper = new QueryWrapper<AiCaseGenRecord>()
                .eq("project_id", projectId)
                .orderByDesc("create_time")
                .orderByDesc("id")
                .last("LIMIT " + MAX_RECORD_LIST);
        if (requirementId != null) {
            wrapper.eq("requirement_id", requirementId);
        }
        List<AiCaseGenRecord> records = recordMapper.selectList(wrapper);
        List<Map<String, Object>> summaries = new ArrayList<>();
        for (AiCaseGenRecord record : records) {
            recoverStaleIfNeeded(record);
            summaries.add(buildSummary(record));
        }
        return SaResult.ok().setData(summaries);
    }

    /**
     * 将选中的有效草稿采纳为正式功能用例。
     */
    @Transactional(rollbackFor = Exception.class)
    public SaResult adopt(CaseGenAdoptRequest request) {
        requireProjectId();
        if (request == null) {
            throw new BusinessException("缺少请求参数");
        }
        String no = requireRecordNo(request.getRecordNo());
        int userId = StpUtil.getLoginIdAsInt();
        AiCaseGenRecord record = lockRecord(no);
        if (registry.isActive(no)) {
            throw new BusinessException("当前任务正在生成中，请先停止");
        }
        List<String> requestedIds = new ArrayList<>();
        Set<String> dedupe = new LinkedHashSet<>();
        if (request.getDraftIds() != null) {
            for (String draftId : request.getDraftIds()) {
                String normalizedId = trimToNull(draftId);
                if (normalizedId != null && dedupe.add(normalizedId)) {
                    requestedIds.add(normalizedId);
                }
            }
        }
        if (requestedIds.isEmpty()) {
            throw new BusinessException("请选择要采纳的用例草稿");
        }
        List<CaseGenCaseDraft> allDrafts = parseCaseDrafts(record.getCaseDrafts());
        Map<String, CaseGenCaseDraft> draftById = allDrafts.stream()
                .filter(draft -> StringUtils.hasText(draft.getDraftId()))
                .collect(Collectors.toMap(CaseGenCaseDraft::getDraftId, draft -> draft, (a, b) -> a));

        if (STATUS_COMPLETED.equals(record.getStatus())) {
            List<Map<String, Object>> adopted = new ArrayList<>();
            for (String draftId : requestedIds) {
                CaseGenCaseDraft draft = draftById.get(draftId);
                if (draft == null || draft.getAdoptedCaseId() == null) {
                    throw new BusinessException("所选草稿未采纳或已失效，请刷新后重试");
                }
                adopted.add(adoptedItem(draftId, draft.getAdoptedCaseId()));
            }
            List<Map<String, Object>> uncovered = uncoveredPoints(
                    parsePoints(record.getTestPointsConfirmed()), allDrafts);
            return SaResult.ok().setData(adoptResult(no, adopted, uncovered));
        }
        ensureStatus(record, STATUS_CASES_PENDING_REVIEW, "当前阶段不能采纳用例");
        assertRequirementCurrent(record, request.getConfirmOutdated());

        List<Map<String, Object>> adopted = new ArrayList<>();
        List<CaseGenCaseDraft> selected = new ArrayList<>();
        for (String draftId : requestedIds) {
            CaseGenCaseDraft draft = draftById.get(draftId);
            if (draft == null || !DRAFT_ACTIVE.equals(draft.getStatus())) {
                throw new BusinessException("用例草稿不存在或已失效，请刷新后重试");
            }
            if (draft.getAdoptedCaseId() != null) {
                throw new BusinessException("所选用例草稿已采纳，请勿重复提交");
            }
            validateDraftForAdopt(draft);
            selected.add(draft);
        }
        List<Map<String, Object>> uncovered = uncoveredPoints(parsePoints(record.getTestPointsConfirmed()), allDrafts);
        if (!uncovered.isEmpty() && !Boolean.TRUE.equals(request.getConfirmUncovered())) {
            throw new BusinessException("以下测试点尚无有效用例：" + joinTitles(uncovered, MAX_UNCOVERED_TITLES)
                    + "（共 " + uncovered.size() + " 个）。请先补生成，或确认按当前内容完结后重试");
        }
        for (CaseGenCaseDraft draft : selected) {
            TestCase testCase = toTestCase(record, draft);
            SaResult saved = testCaseService.saveOrUpdateCase(testCase);
            if (saved == null || saved.getCode() != 200 || !(saved.getData() instanceof Number)) {
                String message = saved != null && StringUtils.hasText(saved.getMsg())
                        ? saved.getMsg() : "保存正式用例失败";
                throw new BusinessException(message);
            }
            int caseId = ((Number) saved.getData()).intValue();
            draft.setAdoptedCaseId(caseId);
            adopted.add(adoptedItem(draft.getDraftId(), caseId));
        }
        Date now = new Date();
        UpdateWrapper<AiCaseGenRecord> wrapper = baseUpdate(no)
                .eq("status", STATUS_CASES_PENDING_REVIEW)
                .set("case_drafts", JSON.toJSONString(allDrafts))
                .set("status", STATUS_COMPLETED)
                .set("adopt_user_id", userId)
                .set("adopt_time", now)
                .set("last_error", null)
                .set("update_time", now);
        if (recordMapper.update(null, wrapper) == 0) {
            throw new BusinessException("任务状态已变化，请刷新后重试");
        }
        return SaResult.ok().setData(adoptResult(no, adopted, uncovered));
    }

    /**
     * 删除未产出正式用例的任务；有正式用例或已完成的任务不允许删除。
     */
    public SaResult deleteRecord(String recordNo) {
        requireProjectId();
        String no = requireRecordNo(recordNo);
        AiCaseGenRecord record = loadRecord(no);
        if (STATUS_COMPLETED.equals(record.getStatus())) {
            throw new BusinessException("已完成的任务不能删除");
        }
        List<CaseGenCaseDraft> drafts = parseCaseDrafts(record.getCaseDrafts());
        for (CaseGenCaseDraft draft : drafts) {
            if (draft.getAdoptedCaseId() != null) {
                throw new BusinessException("已采纳正式用例的任务不能删除");
            }
        }
        AiCaseGenStreamState state = registry.get(no);
        if (state != null && !state.isFinalized()) {
            state.requestStop();
        }
        Date now = new Date();
        UpdateWrapper<AiCaseGenRecord> wrapper = baseUpdate(no)
                .ne("status", STATUS_COMPLETED)
                .set("is_deleted", 1)
                .set("deleted_at", now)
                .set("update_time", now);
        if (recordMapper.update(null, wrapper) == 0) {
            throw new BusinessException("任务状态已变化，请刷新后重试");
        }
        return SaResult.ok();
    }

    // ==================== 异步生成 ====================

    private void runPointsGeneration(AiCaseGenStreamState state, ChatClient chatClient, String recordNo,
                                     Map<String, Object> snapshot, List<CaseGenTestPoint> currentPoints,
                                     String instruction) {
        List<CaseGenTestPoint> generated = null;
        String lastError = null;
        String constraintError = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            if (state.isStopRequested()) {
                break;
            }
            String system = promptService.testPointsSystemPrompt();
            String user = promptService.buildTestPointsInput(snapshot, currentPoints, instruction, constraintError);
            ModelCallResult call = callStreamingModel(chatClient, system, user,
                    AiUsageRecorder.SCENE_CASE_GEN_POINTS, "测试点生成", state);
            if (call.stopped || state.isStopRequested()) {
                break;
            }
            if (call.error != null) {
                lastError = call.error;
                break;
            }
            try {
                List<CaseGenTestPoint> parsed = promptService.parseTestPoints(call.content.toString());
                promptService.validateTestPoints(parsed, snapshot);
                generated = parsed;
                lastError = null;
                break;
            } catch (IllegalArgumentException e) {
                lastError = e.getMessage();
                constraintError = lastError;
            }
        }
        if (state.isStopRequested()) {
            finalizePointsStopped(state);
            return;
        }
        if (generated == null) {
            failPointsGeneration(state, lastError == null ? "测试点生成失败" : lastError);
            return;
        }
        UpdateWrapper<AiCaseGenRecord> wrapper = baseUpdate(recordNo)
                .eq("status", STATUS_POINTS_GENERATING)
                .set("test_points_draft", JSON.toJSONString(generated))
                .set("status", STATUS_POINTS_PENDING_CONFIRM)
                .set("last_error", null)
                .set("update_time", new Date());
        if (recordMapper.update(null, wrapper) == 0) {
            finishStream(state, "error", "任务状态已变化，请刷新后重试");
            return;
        }
        AiCaseGenRecord fresh = selectByRecordNo(recordNo);
        finishStream(state, "result", JSON.toJSONString(buildView(fresh)));
    }

    private void failPointsGeneration(AiCaseGenStreamState state, String error) {
        String message = truncate(error, 1000);
        UpdateWrapper<AiCaseGenRecord> wrapper = baseUpdate(state.getRecordNo())
                .eq("status", STATUS_POINTS_GENERATING)
                .set("status", STATUS_POINTS_PENDING_CONFIRM)
                .set("last_error", message)
                .set("update_time", new Date());
        recordMapper.update(null, wrapper);
        finishStream(state, "error", error);
    }

    private void finalizePointsStopped(AiCaseGenStreamState state) {
        UpdateWrapper<AiCaseGenRecord> wrapper = baseUpdate(state.getRecordNo())
                .eq("status", STATUS_POINTS_GENERATING)
                .set("status", STATUS_POINTS_PENDING_CONFIRM)
                .set("last_error", "已停止生成")
                .set("update_time", new Date());
        recordMapper.update(null, wrapper);
        finishStream(state, "stopped", "已停止生成");
    }

    private void handlePointsUnexpected(AiCaseGenStreamState state) {
        if (state.isFinalized()) {
            return;
        }
        if (state.isStopRequested()) {
            finalizePointsStopped(state);
        } else {
            failPointsGeneration(state, "测试点生成失败，请稍后重试");
        }
    }

    private void failCasesUnexpected(AiCaseGenStreamState state, String recordNo) {
        if (state.isFinalized()) {
            return;
        }
        AiCaseGenRecord fresh = selectByRecordNo(recordNo);
        if (fresh != null) {
            List<CaseGenTestPoint> points = parsePoints(fresh.getTestPointsConfirmed());
            List<CaseGenCaseDraft> drafts = parseCaseDrafts(fresh.getCaseDrafts());
            for (CaseGenTestPoint point : points) {
                if (POINT_GENERATING.equals(point.getCaseStatus())) {
                    boolean hasActive = !activeDraftsForTp(drafts, point.getTpId()).isEmpty();
                    point.setCaseStatus(hasActive ? POINT_READY : POINT_PENDING);
                    point.setCaseError(null);
                }
            }
            UpdateWrapper<AiCaseGenRecord> wrapper = baseUpdate(recordNo)
                    .eq("status", STATUS_CASES_GENERATING)
                    .set("status", STATUS_CASES_PENDING_REVIEW)
                    .set("test_points_confirmed", JSON.toJSONString(points))
                    .set("last_error", "用例生成失败，请稍后重试")
                    .set("update_time", new Date());
            recordMapper.update(null, wrapper);
        }
        finishStream(state, "error", "用例生成失败，请稍后重试");
    }

    private void runCasesGeneration(AiCaseGenStreamState state, ChatClient chatClient, String recordNo,
                                    Map<String, Object> snapshot, List<CaseGenTestPoint> points,
                                    List<CaseGenCaseDraft> allDrafts, List<String> candidateTpIds,
                                    String instruction) {
        int attempted = 0;
        int successCount = 0;
        String lastError = null;
        boolean abort = false;
        for (String tpId : candidateTpIds) {
            if (state.isStopRequested()) {
                break;
            }
            CaseGenTestPoint point = findPoint(points, tpId);
            if (point == null) {
                continue;
            }
            attempted++;
            state.setCurrentTpId(tpId);
            point.setCaseStatus(POINT_GENERATING);
            point.setCaseError(null);
            if (!updateCasesGenerating(recordNo, points, allDrafts)) {
                if (state.isStopRequested()) {
                    break;
                }
                abort = true;
                lastError = "任务状态已变化，请刷新后重试";
                break;
            }
            Map<String, Object> startData = new LinkedHashMap<>();
            startData.put("tpId", tpId);
            startData.put("title", point.getTitle());
            state.emitJson("point_start", startData);

            List<CaseGenCaseDraft> currentDrafts = activeDraftsForTp(allDrafts, tpId);
            List<Map<String, Object>> generatedCases = generatedCaseSummary(allDrafts, points, tpId);
            List<CaseGenCaseDraft> newDrafts = null;
            String pointError = null;
            String constraintError = null;
            for (int attempt = 0; attempt < 2; attempt++) {
                if (state.isStopRequested()) {
                    break;
                }
                String system = promptService.casesSystemPrompt();
                String user = promptService.buildCasesInput(snapshot, point, currentDrafts, generatedCases,
                        instruction, constraintError);
                ModelCallResult call = callStreamingModel(chatClient, system, user,
                        AiUsageRecorder.SCENE_CASE_GEN_CASES, "用例草稿生成", state);
                if (call.stopped || state.isStopRequested()) {
                    break;
                }
                if (call.error != null) {
                    pointError = call.error;
                    break;
                }
                try {
                    newDrafts = promptService.parseCaseDrafts(call.content.toString(), tpId);
                    pointError = null;
                    break;
                } catch (IllegalArgumentException e) {
                    pointError = e.getMessage();
                    constraintError = pointError;
                }
            }
            if (state.isStopRequested()) {
                break;
            }
            if (newDrafts != null) {
                for (CaseGenCaseDraft draft : allDrafts) {
                    if (tpId.equals(draft.getTpId()) && !DRAFT_SUPERSEDED.equals(draft.getStatus())) {
                        draft.setStatus(DRAFT_SUPERSEDED);
                    }
                }
                allDrafts.addAll(newDrafts);
                point.setCaseStatus(POINT_READY);
                point.setCaseError(null);
                if (!updateCasesGenerating(recordNo, points, allDrafts)) {
                    if (state.isStopRequested()) {
                        break;
                    }
                    abort = true;
                    lastError = "任务状态已变化，请刷新后重试";
                    break;
                }
                successCount++;
                for (CaseGenCaseDraft draft : newDrafts) {
                    state.emitJson("case", draft);
                }
                Map<String, Object> doneData = new LinkedHashMap<>();
                doneData.put("tpId", tpId);
                doneData.put("status", POINT_READY);
                doneData.put("caseCount", newDrafts.size());
                state.emitJson("point_done", doneData);
            } else {
                String message = pointError == null ? "用例草稿生成失败" : pointError;
                point.setCaseStatus(POINT_FAILED);
                point.setCaseError(truncate(message, 500));
                if (!updateCasesGenerating(recordNo, points, allDrafts)) {
                    if (state.isStopRequested()) {
                        break;
                    }
                    abort = true;
                    lastError = "任务状态已变化，请刷新后重试";
                    break;
                }
                lastError = message;
                Map<String, Object> doneData = new LinkedHashMap<>();
                doneData.put("tpId", tpId);
                doneData.put("status", POINT_FAILED);
                doneData.put("caseCount", 0);
                doneData.put("error", message);
                state.emitJson("point_done", doneData);
            }
        }

        if (state.isStopRequested()) {
            finalizeCasesStopped(state, recordNo, points, allDrafts);
            return;
        }
        String taskError = lastError == null ? null : truncate(lastError, 1000);
        UpdateWrapper<AiCaseGenRecord> wrapper = baseUpdate(recordNo)
                .eq("status", STATUS_CASES_GENERATING)
                .set("status", STATUS_CASES_PENDING_REVIEW)
                .set("test_points_confirmed", JSON.toJSONString(points))
                .set("case_drafts", JSON.toJSONString(allDrafts))
                .set("last_error", taskError)
                .set("update_time", new Date());
        if (recordMapper.update(null, wrapper) == 0) {
            finishStream(state, "error", abort ? lastError : "任务状态已变化，请刷新后重试");
            return;
        }
        if (successCount == 0 && attempted > 0) {
            finishStream(state, "error", taskError == null ? "用例生成失败" : taskError);
            return;
        }
        AiCaseGenRecord fresh = selectByRecordNo(recordNo);
        finishStream(state, "result", JSON.toJSONString(buildView(fresh)));
    }

    private void finalizeCasesStopped(AiCaseGenStreamState state, String recordNo,
                                      List<CaseGenTestPoint> points, List<CaseGenCaseDraft> allDrafts) {
        for (CaseGenTestPoint point : points) {
            if (POINT_GENERATING.equals(point.getCaseStatus())) {
                boolean hasActive = !activeDraftsForTp(allDrafts, point.getTpId()).isEmpty();
                point.setCaseStatus(hasActive ? POINT_READY : POINT_PENDING);
                point.setCaseError(null);
            }
        }
        UpdateWrapper<AiCaseGenRecord> wrapper = baseUpdate(recordNo)
                .eq("status", STATUS_CASES_GENERATING)
                .set("status", STATUS_CASES_PENDING_REVIEW)
                .set("test_points_confirmed", JSON.toJSONString(points))
                .set("case_drafts", JSON.toJSONString(allDrafts))
                .set("last_error", "已停止生成")
                .set("update_time", new Date());
        recordMapper.update(null, wrapper);
        finishStream(state, "stopped", "已停止生成");
    }

    private boolean updateCasesGenerating(String recordNo, List<CaseGenTestPoint> points,
                                          List<CaseGenCaseDraft> allDrafts) {
        UpdateWrapper<AiCaseGenRecord> wrapper = baseUpdate(recordNo)
                .eq("status", STATUS_CASES_GENERATING)
                .set("test_points_confirmed", JSON.toJSONString(points))
                .set("case_drafts", JSON.toJSONString(allDrafts))
                .set("update_time", new Date());
        return recordMapper.update(null, wrapper) > 0;
    }

    private ModelCallResult callStreamingModel(ChatClient chatClient, String system, String user, String scene,
                                               String promptSummary, AiCaseGenStreamState state) {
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
            log.warn("用例生成模型调用失败 recordNo={} scene={}: {}", state.getRecordNo(), scene, e.getMessage());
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

    private void emitStart(AiCaseGenStreamState state, String stage) {
        state.emitJson("record", state.recordEvent());
        state.emitJson("stage", Map.of("stage", stage));
    }

    private void finishStream(AiCaseGenStreamState state, String event, String data) {
        if (!state.markFinalized()) {
            return;
        }
        state.emit(event, data == null ? "" : data);
        state.complete();
        registry.remove(state.getRecordNo(), state);
    }

    private static ServerSentEvent<String> sse(String event, String data) {
        return ServerSentEvent.builder(data == null ? "" : data).event(event).build();
    }

    // ==================== 数据校验与转换 ====================

    private boolean isRequirementChanged(AiCaseGenRecord record) {
        return snapshotService.isRequirementChanged(parseSnapshot(record),
                record.getProjectId(), record.getRequirementId());
    }

    private void assertRequirementCurrent(AiCaseGenRecord record, Boolean confirmOutdated) {
        if (isRequirementChanged(record) && !Boolean.TRUE.equals(confirmOutdated)) {
            throw new BusinessException("需求已更新，当前任务基于创建时的需求内容，请确认继续或新建任务");
        }
    }

    private Map<String, Object> buildView(AiCaseGenRecord record) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("recordNo", record.getRecordNo());
        view.put("requirementId", record.getRequirementId());
        view.put("status", record.getStatus());
        view.put("statusLabel", STATUS_LABELS.getOrDefault(record.getStatus(), record.getStatus()));
        view.put("requirementChanged", isRequirementChanged(record));
        view.put("inputSnapshot", parseSnapshot(record));
        List<CaseGenTestPoint> draftPoints = parsePoints(record.getTestPointsDraft());
        List<CaseGenTestPoint> confirmedPoints = parsePoints(record.getTestPointsConfirmed());
        List<CaseGenCaseDraft> allDrafts = parseCaseDrafts(record.getCaseDrafts());
        List<CaseGenCaseDraft> active = activeDrafts(allDrafts);
        view.put("testPointsDraft", draftPoints);
        view.put("testPointsConfirmed", confirmedPoints);
        view.put("caseDrafts", active);
        view.put("coverage", buildCoverage(confirmedPoints, allDrafts));
        view.put("lastError", record.getLastError());
        view.put("pointsConfirmUserId", record.getPointsConfirmUserId());
        view.put("pointsConfirmTime", record.getPointsConfirmTime());
        view.put("adoptUserId", record.getAdoptUserId());
        view.put("adoptTime", record.getAdoptTime());
        view.put("createUserId", record.getCreateUserId());
        view.put("createTime", record.getCreateTime());
        view.put("updateTime", record.getUpdateTime());
        AiCaseGenStreamState state = registry.get(record.getRecordNo());
        boolean activeStream = state != null && !state.isFinalized();
        view.put("activeStream", activeStream);
        view.put("currentTpId", activeStream ? state.getCurrentTpId() : null);
        return view;
    }

    private Map<String, Object> buildSummary(AiCaseGenRecord record) {
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("recordNo", record.getRecordNo());
        summary.put("requirementId", record.getRequirementId());
        summary.put("status", record.getStatus());
        summary.put("statusLabel", STATUS_LABELS.getOrDefault(record.getStatus(), record.getStatus()));
        summary.put("requirementChanged", isRequirementChanged(record));
        List<CaseGenTestPoint> confirmed = parsePoints(record.getTestPointsConfirmed());
        List<CaseGenTestPoint> points = confirmed.isEmpty() ? parsePoints(record.getTestPointsDraft()) : confirmed;
        int includedCount = 0;
        for (CaseGenTestPoint point : points) {
            if (!Boolean.FALSE.equals(point.getIncluded())) {
                includedCount++;
            }
        }
        List<CaseGenCaseDraft> allDrafts = parseCaseDrafts(record.getCaseDrafts());
        List<CaseGenCaseDraft> active = activeDrafts(allDrafts);
        summary.put("uncoveredPointCount", uncoveredPoints(confirmed, allDrafts).size());
        int adoptedCount = 0;
        for (CaseGenCaseDraft draft : allDrafts) {
            if (draft.getAdoptedCaseId() != null) {
                adoptedCount++;
            }
        }
        summary.put("testPointCount", points.size());
        summary.put("includedPointCount", includedCount);
        summary.put("activeDraftCount", active.size());
        summary.put("adoptedCaseCount", adoptedCount);
        summary.put("lastError", record.getLastError());
        summary.put("adoptTime", record.getAdoptTime());
        summary.put("createTime", record.getCreateTime());
        summary.put("updateTime", record.getUpdateTime());
        AiCaseGenStreamState state = registry.get(record.getRecordNo());
        summary.put("activeStream", state != null && !state.isFinalized());
        return summary;
    }

    private List<CaseGenTestPoint> normalizePointsForSave(List<CaseGenTestPoint> input) {
        if (input == null) {
            throw new BusinessException("测试点列表不能为空");
        }
        List<CaseGenTestPoint> result = new ArrayList<>();
        Set<String> ids = new LinkedHashSet<>();
        for (CaseGenTestPoint item : input) {
            if (item == null) {
                continue;
            }
            String title = trimToNull(item.getTitle());
            if (title == null) {
                throw new BusinessException("测试点标题不能为空");
            }
            String tpId = trimToNull(item.getTpId());
            if (tpId == null) {
                tpId = newId("tp_");
            }
            if (!ids.add(tpId)) {
                throw new BusinessException("测试点标识重复");
            }
            CaseGenTestPoint point = new CaseGenTestPoint();
            point.setTpId(tpId);
            point.setTitle(title);
            point.setDescription(item.getDescription() == null ? "" : item.getDescription().trim());
            point.setQuotes(cleanStringList(item.getQuotes()));
            point.setSourceRefs(cleanStringList(item.getSourceRefs()));
            point.setIncluded(!Boolean.FALSE.equals(item.getIncluded()));
            point.setSort(result.size());
            result.add(point);
        }
        return result;
    }

    private List<CaseGenCaseDraft> normalizeDraftsForSave(List<CaseGenCaseDraft> input,
                                                          List<CaseGenCaseDraft> existingAll,
                                                          Set<String> validTpIds) {
        if (input == null) {
            throw new BusinessException("用例草稿列表不能为空");
        }
        Map<String, CaseGenCaseDraft> existingById = new LinkedHashMap<>();
        List<CaseGenCaseDraft> result = new ArrayList<>();
        for (CaseGenCaseDraft existing : existingAll) {
            if (existing != null && StringUtils.hasText(existing.getDraftId())) {
                existingById.put(existing.getDraftId(), existing);
                if (DRAFT_SUPERSEDED.equals(existing.getStatus())) {
                    result.add(existing);
                }
            }
        }
        Set<String> ids = new LinkedHashSet<>();
        for (CaseGenCaseDraft item : input) {
            if (item == null) {
                continue;
            }
            String draftId = trimToNull(item.getDraftId());
            if (draftId == null) {
                draftId = newId("draft_");
            }
            if (!ids.add(draftId)) {
                throw new BusinessException("用例草稿标识重复");
            }
            CaseGenCaseDraft existing = existingById.get(draftId);
            if (existing != null && DRAFT_SUPERSEDED.equals(existing.getStatus())) {
                throw new BusinessException("用例草稿已失效，请刷新后重试");
            }
            String tpId = trimToNull(item.getTpId());
            if (tpId == null || !validTpIds.contains(tpId)) {
                throw new BusinessException("用例草稿关联的测试点不存在");
            }
            String caseName = trimToNull(item.getCaseName());
            if (caseName == null) {
                throw new BusinessException("用例名称不能为空");
            }
            List<TestCase.TestStepItem> steps = normalizeStepsForSave(item.getTestSteps());
            if (steps.isEmpty()) {
                throw new BusinessException("用例至少需要一个有效测试步骤");
            }
            String priority = normalizePriorityForSave(item.getPriority());
            CaseGenCaseDraft target = new CaseGenCaseDraft();
            target.setDraftId(draftId);
            target.setTpId(tpId);
            target.setCaseName(caseName);
            target.setPreCondition(item.getPreCondition());
            target.setTestSteps(steps);
            target.setCaseType("FUNCTION");
            target.setPriority(priority);
            target.setTags(trimToNull(item.getTags()));
            target.setStatus(DRAFT_ACTIVE);
            target.setAdoptedCaseId(existing == null ? null : existing.getAdoptedCaseId());
            result.add(target);
        }
        return result;
    }

    private List<TestCase.TestStepItem> normalizeStepsForSave(List<TestCase.TestStepItem> input) {
        List<TestCase.TestStepItem> result = new ArrayList<>();
        if (input == null) {
            return result;
        }
        for (TestCase.TestStepItem item : input) {
            if (item == null) {
                continue;
            }
            String step = trimToNull(item.getStep());
            String expected = trimToNull(item.getExpected());
            if (step == null && expected == null) {
                continue;
            }
            if (step == null || expected == null) {
                throw new BusinessException("测试步骤需同时填写操作和预期结果");
            }
            TestCase.TestStepItem normalized = new TestCase.TestStepItem();
            normalized.setStep(step);
            normalized.setExpected(expected);
            result.add(normalized);
        }
        return result;
    }

    private String normalizePriorityForSave(String priority) {
        String value = trimToNull(priority);
        if (value == null) {
            return "P1";
        }
        String upper = value.toUpperCase();
        if (!PRIORITIES.contains(upper)) {
            throw new BusinessException("优先级只能是 P0、P1、P2");
        }
        return upper;
    }

    private void validateDraftForAdopt(CaseGenCaseDraft draft) {
        if (!StringUtils.hasText(draft.getCaseName())) {
            throw new BusinessException("用例草稿名称不能为空");
        }
        String priority = trimToNull(draft.getPriority());
        if (priority != null && !PRIORITIES.contains(priority.toUpperCase())) {
            throw new BusinessException("用例草稿优先级不合法");
        }
        List<TestCase.TestStepItem> steps = draft.getTestSteps();
        if (steps == null || steps.isEmpty()) {
            throw new BusinessException("用例草稿缺少测试步骤");
        }
        for (TestCase.TestStepItem step : steps) {
            if (step == null || !StringUtils.hasText(step.getStep())
                    || !StringUtils.hasText(step.getExpected())) {
                throw new BusinessException("用例草稿步骤不完整，请先编辑保存");
            }
        }
    }

    private TestCase toTestCase(AiCaseGenRecord record, CaseGenCaseDraft draft) {
        List<TestCase.TestStepItem> steps = new ArrayList<>();
        for (TestCase.TestStepItem step : draft.getTestSteps()) {
            TestCase.TestStepItem item = new TestCase.TestStepItem();
            item.setStep(step.getStep().trim());
            item.setExpected(step.getExpected().trim());
            steps.add(item);
        }
        TestCase testCase = new TestCase();
        testCase.setCaseName(draft.getCaseName().trim());
        testCase.setPreCondition(draft.getPreCondition());
        testCase.setTestSteps(steps);
        testCase.setCaseType("FUNCTION");
        testCase.setPriority(StringUtils.hasText(draft.getPriority()) ? draft.getPriority().trim().toUpperCase() : "P1");
        testCase.setTags(trimToNull(draft.getTags()));
        testCase.setRequirementId(record.getRequirementId());
        return testCase;
    }

    // ==================== 基础查询与辅助 ====================

    private AiCaseGenRecord loadRecord(String recordNo) {
        String no = requireRecordNo(recordNo);
        AiCaseGenRecord record = ProjectEntityGuard.requireInProject(selectByRecordNo(no));
        recoverStaleIfNeeded(record);
        return record;
    }

    private AiCaseGenRecord lockRecord(String recordNo) {
        String no = requireRecordNo(recordNo);
        AiCaseGenRecord record = recordMapper.selectOne(new QueryWrapper<AiCaseGenRecord>()
                .eq("record_no", no)
                .last("FOR UPDATE"));
        return ProjectEntityGuard.requireInProject(record);
    }

    private AiCaseGenRecord selectByRecordNo(String recordNo) {
        if (!StringUtils.hasText(recordNo)) {
            return null;
        }
        return recordMapper.selectOne(new QueryWrapper<AiCaseGenRecord>()
                .eq("record_no", recordNo)
                .last("LIMIT 1"));
    }

    private AiCaseGenRecord reloadRecord(String recordNo) {
        AiCaseGenRecord record = selectByRecordNo(recordNo);
        return ProjectEntityGuard.requireInProject(record);
    }

    private void recoverStaleIfNeeded(AiCaseGenRecord record) {
        if (record == null) {
            return;
        }
        String status = record.getStatus();
        if (!STATUS_POINTS_GENERATING.equals(status) && !STATUS_CASES_GENERATING.equals(status)) {
            return;
        }
        if (registry.isActive(record.getRecordNo())) {
            return;
        }
        Date now = new Date();
        if (STATUS_POINTS_GENERATING.equals(status)) {
            UpdateWrapper<AiCaseGenRecord> wrapper = baseUpdate(record.getRecordNo())
                    .eq("status", STATUS_POINTS_GENERATING)
                    .set("status", STATUS_POINTS_PENDING_CONFIRM)
                    .set("last_error", "上次生成已中断")
                    .set("update_time", now);
            if (recordMapper.update(null, wrapper) > 0) {
                record.setStatus(STATUS_POINTS_PENDING_CONFIRM);
                record.setLastError("上次生成已中断");
                record.setUpdateTime(now);
            }
            return;
        }
        List<CaseGenTestPoint> points = parsePoints(record.getTestPointsConfirmed());
        List<CaseGenCaseDraft> allDrafts = parseCaseDrafts(record.getCaseDrafts());
        boolean hasGenerating = false;
        for (CaseGenTestPoint point : points) {
            if (POINT_GENERATING.equals(point.getCaseStatus())) {
                hasGenerating = true;
                boolean hasActive = !activeDraftsForTp(allDrafts, point.getTpId()).isEmpty();
                point.setCaseStatus(hasActive ? POINT_READY : POINT_PENDING);
                point.setCaseError(null);
            }
        }
        if (!hasGenerating) {
            UpdateWrapper<AiCaseGenRecord> wrapper = baseUpdate(record.getRecordNo())
                    .eq("status", STATUS_CASES_GENERATING)
                    .set("status", STATUS_CASES_PENDING_REVIEW)
                    .set("last_error", "上次生成已中断")
                    .set("update_time", now);
            if (recordMapper.update(null, wrapper) > 0) {
                record.setStatus(STATUS_CASES_PENDING_REVIEW);
                record.setLastError("上次生成已中断");
                record.setUpdateTime(now);
            }
            return;
        }
        UpdateWrapper<AiCaseGenRecord> wrapper = baseUpdate(record.getRecordNo())
                .eq("status", STATUS_CASES_GENERATING)
                .set("status", STATUS_CASES_PENDING_REVIEW)
                .set("test_points_confirmed", JSON.toJSONString(points))
                .set("last_error", "上次生成已中断")
                .set("update_time", now);
        if (recordMapper.update(null, wrapper) > 0) {
            record.setStatus(STATUS_CASES_PENDING_REVIEW);
            record.setTestPointsConfirmed(JSON.toJSONString(points));
            record.setLastError("上次生成已中断");
            record.setUpdateTime(now);
        }
    }

    private UpdateWrapper<AiCaseGenRecord> baseUpdate(String recordNo) {
        return new UpdateWrapper<AiCaseGenRecord>()
                .eq("record_no", recordNo)
                .eq("is_deleted", 0);
    }

    private void ensureStatus(AiCaseGenRecord record, String expected, String message) {
        if (!expected.equals(record.getStatus())) {
            throw new BusinessException(message);
        }
    }

    private Map<String, Object> parseSnapshot(AiCaseGenRecord record) {
        if (record == null || !StringUtils.hasText(record.getInputSnapshot())) {
            return new LinkedHashMap<>();
        }
        try {
            JSONObject object = JSON.parseObject(record.getInputSnapshot());
            if (object == null) {
                return new LinkedHashMap<>();
            }
            return new LinkedHashMap<>(object);
        } catch (Exception e) {
            log.warn("解析用例生成快照失败 recordNo={}: {}",
                    record == null ? null : record.getRecordNo(), e.getMessage());
            return new LinkedHashMap<>();
        }
    }

    private List<CaseGenTestPoint> parsePoints(String json) {
        if (!StringUtils.hasText(json)) {
            return new ArrayList<>();
        }
        try {
            List<CaseGenTestPoint> list = JSON.parseArray(json, CaseGenTestPoint.class);
            return list == null ? new ArrayList<>() : list;
        } catch (Exception e) {
            log.warn("解析测试点数据失败: {}", e.getMessage());
            return new ArrayList<>();
        }
    }

    private List<CaseGenCaseDraft> parseCaseDrafts(String json) {
        if (!StringUtils.hasText(json)) {
            return new ArrayList<>();
        }
        try {
            List<CaseGenCaseDraft> list = JSON.parseArray(json, CaseGenCaseDraft.class);
            return list == null ? new ArrayList<>() : list;
        } catch (Exception e) {
            log.warn("解析用例草稿数据失败: {}", e.getMessage());
            return new ArrayList<>();
        }
    }

    private List<CaseGenCaseDraft> activeDrafts(List<CaseGenCaseDraft> all) {
        List<CaseGenCaseDraft> result = new ArrayList<>();
        if (all == null) {
            return result;
        }
        for (CaseGenCaseDraft draft : all) {
            if (draft != null && !DRAFT_SUPERSEDED.equals(draft.getStatus())) {
                result.add(draft);
            }
        }
        return result;
    }

    private List<CaseGenCaseDraft> activeDraftsForTp(List<CaseGenCaseDraft> all, String tpId) {
        List<CaseGenCaseDraft> result = new ArrayList<>();
        if (all == null || !StringUtils.hasText(tpId)) {
            return result;
        }
        for (CaseGenCaseDraft draft : all) {
            if (draft != null && !DRAFT_SUPERSEDED.equals(draft.getStatus()) && tpId.equals(draft.getTpId())) {
                result.add(draft);
            }
        }
        return result;
    }

    /** 批间防重摘要：其他测试点已产出的有效用例名，按测试点+名称去重，上限 50 条 */
    private static List<Map<String, Object>> generatedCaseSummary(List<CaseGenCaseDraft> allDrafts,
                                                                  List<CaseGenTestPoint> points, String currentTpId) {
        List<Map<String, Object>> result = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (CaseGenCaseDraft draft : allDrafts) {
            if (draft == null || DRAFT_SUPERSEDED.equals(draft.getStatus())
                    || Objects.equals(currentTpId, draft.getTpId())) {
                continue;
            }
            if (!seen.add(draft.getTpId() + "|" + draft.getCaseName())) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("测试点", pointTitle(points, draft.getTpId()));
            item.put("用例名称", draft.getCaseName());
            result.add(item);
            if (result.size() >= MAX_GENERATED_SUMMARY) {
                break;
            }
        }
        return result;
    }

    private static String pointTitle(List<CaseGenTestPoint> points, String tpId) {
        for (CaseGenTestPoint point : points) {
            if (point != null && Objects.equals(tpId, point.getTpId())) {
                return point.getTitle();
            }
        }
        return null;
    }

    /** 覆盖明细：纳入点是否有有效草稿，供详情视图与列表摘要展示 */
    private List<Map<String, Object>> buildCoverage(List<CaseGenTestPoint> confirmed,
                                                    List<CaseGenCaseDraft> allDrafts) {
        List<Map<String, Object>> coverage = new ArrayList<>();
        for (CaseGenTestPoint point : confirmed) {
            if (point == null) {
                continue;
            }
            boolean included = !Boolean.FALSE.equals(point.getIncluded());
            int activeDraftCount = activeDraftsForTp(allDrafts, point.getTpId()).size();
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("tpId", point.getTpId());
            item.put("title", point.getTitle());
            item.put("included", included);
            item.put("caseStatus", point.getCaseStatus());
            item.put("activeDraftCount", activeDraftCount);
            item.put("covered", included && activeDraftCount > 0);
            coverage.add(item);
        }
        return coverage;
    }

    /** 未覆盖点：已确认且纳入、但没有有效草稿的测试点 */
    private List<Map<String, Object>> uncoveredPoints(List<CaseGenTestPoint> confirmed,
                                                      List<CaseGenCaseDraft> allDrafts) {
        List<Map<String, Object>> uncovered = new ArrayList<>();
        for (CaseGenTestPoint point : confirmed) {
            if (point == null || Boolean.FALSE.equals(point.getIncluded())) {
                continue;
            }
            if (activeDraftsForTp(allDrafts, point.getTpId()).isEmpty()) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("tpId", point.getTpId());
                item.put("title", point.getTitle());
                uncovered.add(item);
            }
        }
        return uncovered;
    }

    private static String joinTitles(List<Map<String, Object>> points, int max) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < points.size() && i < max; i++) {
            if (text.length() > 0) {
                text.append('、');
            }
            Object title = points.get(i).get("title");
            text.append(title == null ? points.get(i).get("tpId") : title);
        }
        if (points.size() > max) {
            text.append(" 等");
        }
        return text.toString();
    }

    private CaseGenTestPoint findPoint(List<CaseGenTestPoint> points, String tpId) {
        if (points == null || tpId == null) {
            return null;
        }
        for (CaseGenTestPoint point : points) {
            if (point != null && tpId.equals(point.getTpId())) {
                return point;
            }
        }
        return null;
    }

    private static List<String> cleanStringList(List<String> input) {
        List<String> result = new ArrayList<>();
        if (input == null) {
            return result;
        }
        Set<String> seen = new LinkedHashSet<>();
        for (String item : input) {
            String value = trimToNull(item);
            if (value != null && seen.add(value)) {
                result.add(value);
            }
        }
        return result;
    }

    private static Map<String, Object> adoptedItem(String draftId, Integer caseId) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("draftId", draftId);
        item.put("caseId", caseId);
        return item;
    }

    private static Map<String, Object> adoptResult(String recordNo, List<Map<String, Object>> adopted,
                                                   List<Map<String, Object>> uncovered) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("recordNo", recordNo);
        data.put("status", STATUS_COMPLETED);
        data.put("adopted", adopted);
        data.put("uncovered", uncovered == null ? new ArrayList<>() : uncovered);
        List<Integer> caseIds = new ArrayList<>();
        for (Map<String, Object> item : adopted) {
            Object caseId = item.get("caseId");
            if (caseId instanceof Number) {
                caseIds.add(((Number) caseId).intValue());
            }
        }
        data.put("caseIds", caseIds);
        return data;
    }

    private static boolean isPointsStage(String status) {
        return STATUS_POINTS_GENERATING.equals(status) || STATUS_POINTS_PENDING_CONFIRM.equals(status);
    }

    private Integer requireProjectId() {
        Integer projectId = ProjectContextHolder.getProjectId();
        if (projectId == null) {
            throw new BusinessException("缺少项目上下文");
        }
        return projectId;
    }

    private String requireRecordNo(String recordNo) {
        String no = trimToNull(recordNo);
        if (no == null) {
            throw new BusinessException("recordNo 不能为空");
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

    private static String newRecordNo() {
        return "cg_" + UUID.randomUUID().toString().replace("-", "");
    }

    private static String newId(String prefix) {
        return prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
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
