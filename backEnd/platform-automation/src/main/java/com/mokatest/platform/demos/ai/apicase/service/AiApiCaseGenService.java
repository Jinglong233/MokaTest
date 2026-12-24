package com.mokatest.platform.demos.ai.apicase.service;

import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.util.SaResult;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mokatest.platform.demos.ai.apicase.domain.AiApiCaseGenRecord;
import com.mokatest.platform.demos.ai.apicase.dto.ApiCaseAdoptRequest;
import com.mokatest.platform.demos.ai.apicase.dto.ApiCaseAppendRequest;
import com.mokatest.platform.demos.ai.apicase.dto.ApiCaseDraft;
import com.mokatest.platform.demos.ai.apicase.dto.ApiCaseGenerateRequest;
import com.mokatest.platform.demos.ai.apicase.dto.ApiCaseTrialRunRequest;
import com.mokatest.platform.demos.ai.apicase.dto.FixedParam;
import com.mokatest.platform.demos.ai.apicase.mapper.AiApiCaseGenRecordMapper;
import com.mokatest.platform.demos.ai.apicase.stream.AiApiCaseStreamRegistry;
import com.mokatest.platform.demos.ai.apicase.stream.AiApiCaseStreamState;
import com.mokatest.platform.demos.ai.service.AiChatClientProvider;
import com.mokatest.platform.demos.ai.service.AiUsageRecorder;
import com.mokatest.platform.demos.api.domain.ApiRequest;
import com.mokatest.platform.demos.api.domain.Environment;
import com.mokatest.platform.demos.api.domain.apiEnum.ApiNodeType;
import com.mokatest.platform.demos.api.domain.apiEnum.ApiType;
import com.mokatest.platform.demos.api.domain.requestModel.ServeParameter;
import com.mokatest.platform.demos.api.http.model.TestHttpResponse;
import com.mokatest.platform.demos.api.mapper.ApiRequestMapper;
import com.mokatest.platform.demos.api.mapper.EnvironmentMapper;
import com.mokatest.platform.demos.api.service.ApiRequestService;
import com.mokatest.platform.demos.api.util.ApiUrlSafetyChecker;
import com.mokatest.platform.demos.config.saTokenConfig.ProjectContextHolder;
import com.mokatest.platform.demos.config.saTokenConfig.TeamContextHolder;
import com.mokatest.platform.demos.exception.BusinessException;
import com.mokatest.platform.demos.listener.projectListener.Enum.UpdateDataType;
import com.mokatest.platform.demos.listener.projectListener.ProjectUpdateEvent;
import com.mokatest.platform.demos.result.AssertResult;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.beans.BeanUtils;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.SimpleDateFormat;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class AiApiCaseGenService {

    private static final Logger log = LoggerFactory.getLogger(AiApiCaseGenService.class);

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_GENERATING = "GENERATING";
    public static final int MAX_TRIAL_BATCH = 20;

    private static final Duration MODEL_TIMEOUT = Duration.ofMinutes(5);
    private static final long TRIAL_OVERALL_BUDGET_MS = 120_000L;
    private static final int MAX_COUNT = 20;
    private static final Pattern COUNT_PATTERN = Pattern.compile(
            "([0-9]{1,2}|[一二三四五六七八九十两])\\s*(?:条|个|cases?|CASES?)", Pattern.CASE_INSENSITIVE);
    private static final Map<Character, Integer> CN_NUM = Map.ofEntries(
            Map.entry('一', 1), Map.entry('二', 2), Map.entry('两', 2), Map.entry('三', 3),
            Map.entry('四', 4), Map.entry('五', 5), Map.entry('六', 6), Map.entry('七', 7),
            Map.entry('八', 8), Map.entry('九', 9), Map.entry('十', 10));

    private final AiApiCaseGenRecordMapper recordMapper;
    private final ApiRequestMapper apiRequestMapper;
    private final EnvironmentMapper environmentMapper;
    private final ApiRequestService apiRequestService;
    private final AiChatClientProvider chatClientProvider;
    private final AiUsageRecorder usageRecorder;
    private final AiApiCasePromptService promptService;
    private final ApiCaseDraftValidator validator;
    private final ApiCaseDraftMaterializer materializer;
    private final ApiCaseFormatValidator formatValidator;
    private final ApiCasePoolMerger poolMerger;
    private final AiApiCaseStreamRegistry registry;
    private final ExecutorService aiExecutor;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public AiApiCaseGenService(AiApiCaseGenRecordMapper recordMapper,
                               ApiRequestMapper apiRequestMapper,
                               EnvironmentMapper environmentMapper,
                               ApiRequestService apiRequestService,
                               AiChatClientProvider chatClientProvider,
                               AiUsageRecorder usageRecorder,
                               AiApiCasePromptService promptService,
                               ApiCaseDraftValidator validator,
                               ApiCaseDraftMaterializer materializer,
                               ApiCaseFormatValidator formatValidator,
                               ApiCasePoolMerger poolMerger,
                               AiApiCaseStreamRegistry registry,
                               @org.springframework.beans.factory.annotation.Qualifier("aiExecutor")
                               ExecutorService aiExecutor,
                               ApplicationEventPublisher eventPublisher) {
        this.recordMapper = recordMapper;
        this.apiRequestMapper = apiRequestMapper;
        this.environmentMapper = environmentMapper;
        this.apiRequestService = apiRequestService;
        this.chatClientProvider = chatClientProvider;
        this.usageRecorder = usageRecorder;
        this.promptService = promptService;
        this.validator = validator;
        this.materializer = materializer;
        this.formatValidator = formatValidator;
        this.poolMerger = poolMerger;
        this.registry = registry;
        this.aiExecutor = aiExecutor;
        this.eventPublisher = eventPublisher;
    }

    // ==================== 流式生成 ====================

    public reactor.core.publisher.Flux<ServerSentEvent<String>> generateStream(ApiCaseGenerateRequest request) {
        Integer projectId = requireProjectId();
        if (request == null || request.getApiId() == null) {
            throw new BusinessException("缺少接口 apiId");
        }
        int userId = StpUtil.getLoginIdAsInt();
        Integer teamId = TeamContextHolder.getTeamId();

        ApiRequest base = requireAnchorInterface(request.getApiId(), projectId);
        if (base.getApiType() != null && base.getApiType() != ApiType.HTTP) {
            throw new BusinessException("AI 生成接口用例暂仅支持 HTTP 接口");
        }
        List<ApiCaseTypeCatalog.TypeItem> selectedItems = resolveCaseTypes(request.getCaseTypes(), true);
        List<String> selectedCodes = selectedItems.stream().map(ApiCaseTypeCatalog.TypeItem::code).toList();
        List<FixedParam> fixedParams = normalizeFixedParamsSafe(request.getFixedParams());
        Integer envId = request.getEnvId() != null ? request.getEnvId()
                : (base.getEnvInfo() != null ? base.getEnvInfo().getEnvId() : null);
        checkEnvironment(envId, teamId);
        ChatClient chatClient = chatClientProvider.getChatClient(projectId);

        Date now = new Date();
        AiApiCaseGenRecord record = new AiApiCaseGenRecord();
        record.setRecordNo("acg_" + UUID.randomUUID().toString().replace("-", ""));
        record.setProjectId(projectId);
        record.setTeamId(teamId);
        record.setApiId(base.getId());
        record.setStatus(STATUS_GENERATING);
        String instruction = StringUtils.defaultIfBlank(request.getInstruction(), "生成常规接口用例（覆盖正常、必填缺失、边界值与常见异常）");
        record.setInputSummary(StringUtils.abbreviate(instruction, 200));
        record.setEnvId(envId);
        record.setFixedParams(writeJson(fixedParams));
        record.setInputSnapshot(buildSnapshotJson(base, selectedCodes));
        record.setCurrentDrafts("[]");
        record.setPreviousDrafts("[]");
        Map<String, Object> roundMap = newRoundMap(1, instruction);
        roundMap.put("caseTypes", selectedCodes);
        record.setRounds(writeJson(new ArrayList<>(List.of(roundMap))));
        record.setAdoptedDetail("[]");
        record.setLastRawText("");
        record.setCreateUserId(userId);
        record.setCreateTime(now);
        record.setUpdateTime(now);
        record.setIsDeleted(0);
        recordMapper.insert(record);

        AiApiCaseStreamState state = new AiApiCaseStreamState(record.getRecordNo(), projectId, teamId, userId, 1);
        if (registry.register(state) == null) {
            throw new BusinessException("当前会话正在生成中");
        }
        Integer defaultCount = Math.max(6, Math.min(selectedCodes.size(), MAX_COUNT));
        Integer targetCount = resolveTargetCount(instruction, request.getCount(), defaultCount);
        aiExecutor.execute(() -> runWithContext(projectId, teamId, () ->
                safeRunGeneration(record.getRecordNo(), chatClient, state, targetCount, null, null)));
        return state.flux(false);
    }

    public reactor.core.publisher.Flux<ServerSentEvent<String>> appendStream(ApiCaseAppendRequest request) {
        Integer projectId = requireProjectId();
        if (request == null || StringUtils.isBlank(request.getRecordNo())) {
            throw new BusinessException("缺少会话 recordNo");
        }
        String recordNo = request.getRecordNo().trim();
        AiApiCaseGenRecord record = loadRecordChecked(recordNo, projectId);
        recoverInterrupted(record);
        ensureIdle(record, recordNo);

        boolean hasInstruction = StringUtils.isNotBlank(request.getInstruction());
        boolean hasFeedback = request.getTrialFeedback() != null && !request.getTrialFeedback().isEmpty();
        if (!hasInstruction && !hasFeedback) {
            throw new BusinessException("请输入修改要求或提供试跑反馈");
        }
        String instruction = hasInstruction ? request.getInstruction().trim() : "根据试跑结果修正用例";
        Integer teamId = TeamContextHolder.getTeamId();
        int userId = StpUtil.getLoginIdAsInt();

        List<ApiCaseTypeCatalog.TypeItem> appendTypes = request.getCaseTypes() != null
                ? resolveCaseTypes(request.getCaseTypes(), true) : null;
        List<String> appendCaseCodes = appendTypes != null
                ? appendTypes.stream().map(ApiCaseTypeCatalog.TypeItem::code).toList() : null;
        Integer envId = request.getEnvId() != null ? request.getEnvId() : record.getEnvId();
        checkEnvironment(envId, teamId);
        List<FixedParam> fixedParams = request.getFixedParams() != null
                ? normalizeFixedParamsSafe(request.getFixedParams()) : parseFixedParams(record.getFixedParams());
        ChatClient chatClient = chatClientProvider.getChatClient(projectId);

        List<Map<String, Object>> rounds = parseMaps(record.getRounds());
        int nextRound = rounds.isEmpty() ? 1 : ((Number) rounds.get(rounds.size() - 1).getOrDefault("round", rounds.size()))
                .intValue() + 1;
        Map<String, Object> roundMap = newRoundMap(nextRound, instruction);
        if (appendCaseCodes != null) {
            roundMap.put("caseTypes", appendCaseCodes);
        }
        if (hasFeedback) {
            roundMap.put("trialFeedback", request.getTrialFeedback());
        }
        rounds.add(roundMap);

        AiApiCaseStreamState state = new AiApiCaseStreamState(recordNo, projectId, teamId, userId, nextRound);
        if (registry.register(state) == null) {
            throw new BusinessException("当前会话正在生成中，请先停止");
        }
        UpdateWrapper<AiApiCaseGenRecord> update = baseUpdate(recordNo, projectId)
                .eq("status", STATUS_ACTIVE)
                .set("status", STATUS_GENERATING)
                .set("env_id", envId)
                .set("fixed_params", writeJson(fixedParams))
                .set("previous_drafts", StringUtils.defaultIfBlank(record.getCurrentDrafts(), "[]"))
                .set("rounds", writeJson(rounds))
                .set("last_raw_text", "")
                .set("last_error", null)
                .set("update_time", new Date());
        if (recordMapper.update(null, update) == 0) {
            registry.remove(recordNo, state);
            throw new BusinessException("会话状态已变化，请刷新后重试");
        }

        Integer defaultAppendCount = appendCaseCodes != null
                ? Math.max(4, Math.min(appendCaseCodes.size(), MAX_COUNT)) : null;
        Integer targetCount = resolveTargetCount(instruction, null, defaultAppendCount);
        aiExecutor.execute(() -> runWithContext(projectId, teamId, () ->
                safeRunGeneration(recordNo, chatClient, state, targetCount, null, request.getTrialFeedback())));
        return state.flux(false);
    }

    public reactor.core.publisher.Flux<ServerSentEvent<String>> regenerateStream(String recordNo) {
        Integer projectId = requireProjectId();
        AiApiCaseGenRecord record = loadRecordChecked(StringUtils.trimToEmpty(recordNo), projectId);
        recoverInterrupted(record);
        ensureIdle(record, record.getRecordNo());

        List<Map<String, Object>> rounds = parseMaps(record.getRounds());
        if (rounds.isEmpty()) {
            throw new BusinessException("没有可重新生成的轮次");
        }
        Map<String, Object> lastRound = rounds.get(rounds.size() - 1);
        if ("GENERATING".equals(lastRound.get("status"))) {
            throw new BusinessException("最后一轮仍在生成中");
        }
        if (StringUtils.isBlank(record.getPreviousDrafts())) {
            throw new BusinessException("缺少上一轮开始前的草稿快照，请通过追加指令调整");
        }
        // 上一轮之后若发生过采纳，不允许回滚覆盖
        List<ApiCaseDraft> beforePool = parseDrafts(record.getPreviousDrafts());
        Map<String, Integer> prevAdopted = new HashMap<>();
        for (ApiCaseDraft d : beforePool) {
            prevAdopted.put(d.getDraftId(), d.getAdoptedCaseId());
        }
        for (ApiCaseDraft d : parseDrafts(record.getCurrentDrafts())) {
            if (!java.util.Objects.equals(prevAdopted.get(d.getDraftId()), d.getAdoptedCaseId())) {
                throw new BusinessException("上一轮生成后已有用例被采纳，不能回滚重跑，请通过追加指令调整");
            }
        }

        rounds.remove(rounds.size() - 1);
        String instruction = StringUtils.defaultIfBlank((String) lastRound.get("instruction"), "重新生成接口用例");
        Integer teamId = TeamContextHolder.getTeamId();
        int userId = StpUtil.getLoginIdAsInt();
        ChatClient chatClient = chatClientProvider.getChatClient(projectId);

        int roundNo = ((Number) lastRound.getOrDefault("round", rounds.size() + 1)).intValue();
        Map<String, Object> newRound = newRoundMap(roundNo, instruction);
        if (lastRound.get("caseTypes") != null) {
            newRound.put("caseTypes", lastRound.get("caseTypes"));
        }
        Object feedbackObj = lastRound.get("trialFeedback");
        List<ApiCaseAppendRequest.TrialFeedback> trialFeedback = null;
        if (feedbackObj != null) {
            newRound.put("trialFeedback", feedbackObj);
            trialFeedback = objectMapper.convertValue(feedbackObj,
                    new TypeReference<List<ApiCaseAppendRequest.TrialFeedback>>() {});
        }
        rounds.add(newRound);

        AiApiCaseStreamState state = new AiApiCaseStreamState(record.getRecordNo(), projectId, teamId, userId, roundNo);
        if (registry.register(state) == null) {
            throw new BusinessException("当前会话正在生成中，请先停止");
        }
        UpdateWrapper<AiApiCaseGenRecord> update = baseUpdate(record.getRecordNo(), projectId)
                .eq("status", STATUS_ACTIVE)
                .set("status", STATUS_GENERATING)
                .set("rounds", writeJson(rounds))
                .set("last_raw_text", "")
                .set("last_error", null)
                .set("update_time", new Date());
        if (recordMapper.update(null, update) == 0) {
            registry.remove(record.getRecordNo(), state);
            throw new BusinessException("会话状态已变化，请刷新后重试");
        }

        Integer targetCount = resolveTargetCount(instruction, null, null);
        final List<ApiCaseAppendRequest.TrialFeedback> feedbackFinal = trialFeedback;
        aiExecutor.execute(() -> runWithContext(projectId, teamId, () ->
                safeRunGeneration(record.getRecordNo(), chatClient, state, targetCount, beforePool, feedbackFinal)));
        return state.flux(false);
    }

    public reactor.core.publisher.Flux<ServerSentEvent<String>> attachStream(String recordNo) {
        Integer projectId = requireProjectId();
        AiApiCaseGenRecord record = loadRecordChecked(StringUtils.trimToEmpty(recordNo), projectId);
        AiApiCaseStreamState active = registry.get(record.getRecordNo());
        if (active != null && !active.isFinalized()) {
            return active.flux(true);
        }
        recoverInterrupted(record);
        com.mokatest.platform.demos.ai.stream.AiUiMessageStreamWriter writer =
                new com.mokatest.platform.demos.ai.stream.AiUiMessageStreamWriter();
        writer.start("idle_" + UUID.randomUUID().toString().replace("-", ""), Map.of("resumed", true));
        writer.data("data-record", Map.of("recordNo", record.getRecordNo()));
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("recordNo", record.getRecordNo());
        payload.put("idle", true);
        writer.data("data-result", payload);
        writer.finish("stop", null);
        writer.done();
        writer.complete();
        return writer.stream();
    }

    public SaResult stop(String recordNo) {
        Integer projectId = requireProjectId();
        AiApiCaseGenRecord record = loadRecordChecked(StringUtils.trimToEmpty(recordNo), projectId);
        AiApiCaseStreamState state = registry.get(record.getRecordNo());
        if (state != null && !state.isFinalized()) {
            state.requestStop();
        } else {
            recoverInterrupted(record);
        }
        return SaResult.ok("已停止");
    }

    private void safeRunGeneration(String recordNo, ChatClient chatClient, AiApiCaseStreamState state,
                                   Integer targetCount, List<ApiCaseDraft> poolBeforeOverride,
                                   List<ApiCaseAppendRequest.TrialFeedback> trialFeedback) {
        try {
            runGeneration(recordNo, chatClient, state, targetCount, poolBeforeOverride, trialFeedback);
        } catch (Exception e) {
            log.error("AI 接口用例后台生成异常 recordNo={}", recordNo, e);
            String msg = e instanceof BusinessException ? e.getMessage()
                    : (StringUtils.isNotBlank(e.getMessage()) ? e.getMessage() : "生成失败，请稍后重试");
            if (state.isStopRequested()) {
                try {
                    AiApiCaseGenRecord fresh = loadRecordByNo(recordNo);
                    if (fresh != null) {
                        List<Map<String, Object>> rounds = parseMaps(fresh.getRounds());
                        if (!rounds.isEmpty()) {
                            persistRoundStopped(fresh, rounds, rounds.get(rounds.size() - 1), state);
                        }
                    }
                } catch (Exception ignored) {
                }
                state.finishStopped();
                return;
            }
            try {
                AiApiCaseGenRecord fresh = loadRecordByNo(recordNo);
                if (fresh != null) {
                    List<Map<String, Object>> rounds = parseMaps(fresh.getRounds());
                    if (!rounds.isEmpty()) {
                        Map<String, Object> last = rounds.get(rounds.size() - 1);
                        if ("GENERATING".equals(last.get("status"))) {
                            last.put("status", "FAILED");
                            last.put("error", msg);
                        }
                    }
                    recordMapper.update(null, baseUpdate(recordNo, fresh.getProjectId())
                            .set("status", STATUS_ACTIVE)
                            .set("rounds", writeJson(rounds))
                            .set("last_error", msg)
                            .set("update_time", new Date()));
                }
            } catch (Exception dbErr) {
                log.warn("生成异常状态落库失败: {}", dbErr.getMessage());
            }
            state.finishError(StringUtils.abbreviate(msg, 500));
        } finally {
            registry.remove(recordNo, state);
        }
    }

    private void runGeneration(String recordNo, ChatClient chatClient, AiApiCaseStreamState state,
                               Integer targetCount, List<ApiCaseDraft> poolBeforeOverride,
                               List<ApiCaseAppendRequest.TrialFeedback> trialFeedback) {
        AiApiCaseGenRecord record = loadRecordByNo(recordNo);
        ApiRequest baseSnapshot = parseBaseSnapshot(record.getInputSnapshot());
        List<FixedParam> fixedParams = parseFixedParams(record.getFixedParams());
        Integer envId = record.getEnvId();

        List<Map<String, Object>> rounds = parseMaps(record.getRounds());
        Map<String, Object> currentRound = rounds.get(rounds.size() - 1);
        String instruction = String.valueOf(currentRound.getOrDefault("instruction", ""));
        if (trialFeedback == null && currentRound.get("trialFeedback") != null) {
            trialFeedback = objectMapper.convertValue(currentRound.get("trialFeedback"),
                    new TypeReference<List<ApiCaseAppendRequest.TrialFeedback>>() {});
        }

        List<ApiCaseDraft> poolBefore = poolBeforeOverride != null
                ? poolBeforeOverride : parseDrafts(record.getPreviousDrafts());
        List<ApiRequest> libraryCases = queryLibraryCases(record.getProjectId(), baseSnapshot.getId());
        List<ApiRequest> siblings = querySiblings(baseSnapshot, record.getProjectId());

        ApiCasePoolMerger.MergeOutcome outcome = null;
        String failureError = null;
        String lastValidationError = null;
        String lastAttemptRaw = null;

        List<String> roundCaseTypes = currentRound.get("caseTypes") != null
                ? objectMapper.convertValue(currentRound.get("caseTypes"), new TypeReference<List<String>>() {})
                : null;
        List<ApiCaseTypeCatalog.TypeItem> selectedTypes = ApiCaseTypeCatalog.resolveOrNull(roundCaseTypes);
        Set<String> allowedCaseTypes = selectedTypes != null
                ? selectedTypes.stream().map(ApiCaseTypeCatalog.TypeItem::code)
                .collect(java.util.stream.Collectors.toCollection(java.util.HashSet::new))
                : null;

        state.emitData("data-progress", Map.of("stage", "START", "round", state.getRound()));
        SingleCaseStreamProcessor lastLiveProcessor = null;

        for (int attempt = 1; attempt <= 2; attempt++) {
            if (state.isStopRequested()) {
                break;
            }
            if (attempt > 1) {
                // 进入回炉前通知前端清空本轮已发出的临时用例，再逐条回补本轮前原有草稿
                state.emitData("data-progress", Map.of("stage", "RESET_POOL",
                        "message", "上次输出未通过校验，正在重新生成"));
                for (ApiCaseDraft d : poolBefore) {
                    state.emitData("data-case", caseEventPayload(recordNo, d, "SYNC"));
                }
            }
            Map<String, Object> payload = promptService.buildUserPayload(baseSnapshot, baseSnapshot.getSpecSchema(),
                    fixedParams, poolBefore, libraryCases, siblings, rounds, instruction, targetCount, trialFeedback,
                    selectedTypes);
            if (lastValidationError != null) {
                payload.put("上次校验错误（本次必须修正）", StringUtils.abbreviate(lastValidationError, 1000));
                payload.put("上次原始输出（仅供修正格式参考）", truncate(lastAttemptRaw, 12000));
            }
            SingleCaseStreamProcessor processor = new SingleCaseStreamProcessor(recordNo, state, baseSnapshot,
                    envId, fixedParams, libraryCases, allowedCaseTypes, poolBefore);
            lastLiveProcessor = processor;
            ModelCallResult mr = callStreamingModel(chatClient, promptService.systemPrompt(),
                    promptService.toJson(payload), state, record.getProjectId(), record.getTeamId(),
                    record.getCreateUserId(), instruction, processor);
            if (mr.stopped || state.isStopRequested()) {
                List<ApiCaseDraft> partialPool = processor.getWorkingPool();
                persistRoundStopped(record, rounds, currentRound, state, partialPool);
                registry.remove(recordNo, state);
                state.finishStopped();
                return;
            }
            if (StringUtils.isNotBlank(mr.error)) {
                failureError = mr.error;
                break;
            }

            lastAttemptRaw = mr.content.toString();
            try {
                AiApiCasePromptService.RawModelOutput raw = promptService.parseRaw(lastAttemptRaw);
                outcome = poolMerger.apply(raw, poolBefore, baseSnapshot, envId, fixedParams,
                        libraryCases, attempt == 2, allowedCaseTypes);
                break;
            } catch (IllegalArgumentException e) {
                lastValidationError = e.getMessage();
                log.warn("接口用例生成结果校验未通过 recordNo={} attempt={}: {}", recordNo, attempt, lastValidationError);
            }
        }

        if (state.isStopRequested()) {
            List<ApiCaseDraft> partialPool = lastLiveProcessor != null
                    ? lastLiveProcessor.getWorkingPool() : poolBefore;
            persistRoundStopped(record, rounds, currentRound, state, partialPool);
            registry.remove(recordNo, state);
            state.finishStopped();
            return;
        }
        if (outcome == null) {
            String msg = StringUtils.defaultIfBlank(failureError, lastValidationError);
            msg = StringUtils.defaultIfBlank(msg, "生成结果解析失败，请重试");
            // 把前端实时收到但未通过最终校验的临时用例回滚到本轮开始前状态（同样逐条下发）
            List<ApiCaseDraft> livePool = lastLiveProcessor != null
                    ? lastLiveProcessor.getWorkingPool() : poolBefore;
            reconcilePoolEvents(state, recordNo, livePool, poolBefore);
            persistRoundFailed(record, rounds, currentRound, state, msg);
            registry.remove(recordNo, state);
            state.finishError(msg);
            return;
        }

        // 用单条 data-case / REMOVE 事件把前端实时列表精确对齐到最终落库结果
        reconcilePoolEvents(state, recordNo, lastLiveProcessor.getWorkingPool(), outcome.newPool);

        Date now = new Date();
        currentRound.put("status", "DONE");
        currentRound.put("reply", outcome.reply);
        currentRound.put("addCount", outcome.addedCount);
        currentRound.put("updateCount", outcome.updatedCount);
        currentRound.put("removeCount", outcome.removedCount);
        currentRound.put("skippedDuplicates", outcome.skippedDuplicates);
        currentRound.put("uncertainties", outcome.uncertainties);
        currentRound.put("warnings", outcome.warnings);
        currentRound.remove("error");

        UpdateWrapper<AiApiCaseGenRecord> update = baseUpdate(recordNo, record.getProjectId())
                .set("status", STATUS_ACTIVE)
                .set("current_drafts", poolToJson(outcome.newPool))
                .set("rounds", writeJson(rounds))
                .set("last_error", null)
                .set("update_time", now);
        recordMapper.update(null, update);

        // 终态 data-result 只发汇总信息，不再整批携带用例数组
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("recordNo", recordNo);
        result.put("round", currentRound.get("round"));
        result.put("reply", outcome.reply);
        result.put("addedCount", outcome.addedCount);
        result.put("updatedCount", outcome.updatedCount);
        result.put("removedCount", outcome.removedCount);
        result.put("skippedDuplicates", outcome.skippedDuplicates);
        result.put("uncertainties", outcome.uncertainties);
        result.put("warnings", outcome.warnings);
        result.put("finalDraftIds", outcome.newPool.stream().map(ApiCaseDraft::getDraftId).toList());
        registry.remove(recordNo, state);
        state.finishResult(result);
    }

    private void reconcilePoolEvents(AiApiCaseStreamState state, String recordNo,
                                     List<ApiCaseDraft> livePool, List<ApiCaseDraft> targetPool) {
        Map<String, ApiCaseDraft> liveMap = new LinkedHashMap<>();
        for (ApiCaseDraft d : livePool) liveMap.put(d.getDraftId(), d);
        Map<String, ApiCaseDraft> targetMap = new LinkedHashMap<>();
        for (ApiCaseDraft d : targetPool) targetMap.put(d.getDraftId(), d);

        for (ApiCaseDraft target : targetPool) {
            ApiCaseDraft live = liveMap.get(target.getDraftId());
            if (live == null) {
                state.emitData("data-case", caseEventPayload(recordNo, target, "ADD"));
            } else if (!objectMapper.valueToTree(target).equals(objectMapper.valueToTree(live))) {
                state.emitData("data-case", caseEventPayload(recordNo, target, "UPDATE"));
            }
        }
        List<String> removed = new ArrayList<>();
        for (String id : liveMap.keySet()) {
            if (!targetMap.containsKey(id)) removed.add(id);
        }
        if (!removed.isEmpty()) {
            Map<String, Object> ev = new LinkedHashMap<>();
            ev.put("stage", "REMOVE");
            ev.put("draftIds", removed);
            state.emitData("data-progress", ev);
        }
    }

    private Map<String, Object> caseEventPayload(String recordNo, ApiCaseDraft d, String action) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("recordNo", recordNo);
        payload.put("draftId", d.getDraftId());
        payload.put("action", action);
        payload.put("case", d);
        return payload;
    }

    private ModelCallResult callStreamingModel(ChatClient chatClient, String system, String user,
                                               AiApiCaseStreamState state, Integer projectId, Integer teamId,
                                               Integer userId, String promptSummary,
                                               SingleCaseStreamProcessor processor) {
        ModelCallResult result = new ModelCallResult();
        long startedAt = System.currentTimeMillis();
        long[] lastFlush = {System.currentTimeMillis()};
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
                                state.appendInternalRaw(text);
                                if (processor != null) {
                                    processor.onModelText(result.content.toString());
                                }
                            }
                            if (response.getResult().getMetadata() != null
                                    && response.getResult().getMetadata().getFinishReason() != null) {
                                result.finishReason = response.getResult().getMetadata().getFinishReason();
                            }
                        }
                        ChatResponseMetadata metadata = response.getMetadata();
                        if (metadata != null) {
                            if (StringUtils.isNotBlank(metadata.getModel())) {
                                result.modelName = metadata.getModel();
                            }
                            Usage usage = metadata.getUsage();
                            if (usage != null) {
                                result.inputTokens = usage.getPromptTokens();
                                result.outputTokens = usage.getCompletionTokens();
                            }
                        }
                        long now = System.currentTimeMillis();
                        if (now - lastFlush[0] > 3000) {
                            lastFlush[0] = now;
                            persistRawTextQuietly(state.getRecordNo(), state.rawTextSnapshot());
                        }
                    })
                    .then()
                    .block();
        } catch (Exception e) {
            result.error = StringUtils.isNotBlank(e.getMessage()) ? e.getMessage() : "模型调用失败";
            log.warn("AI 接口用例模型调用失败 recordNo={}: {}", state.getRecordNo(), e.getMessage());
        }
        result.stopped = state.isStopRequested();
        String finishReason = result.stopped ? "abort"
                : (StringUtils.isNotBlank(result.finishReason) ? result.finishReason
                : (result.error == null ? "stop" : "error"));
        boolean success = result.error == null && !result.stopped;
        usageRecorder.record(projectId, teamId, userId, AiUsageRecorder.SCENE_API_CASE_GEN, result.modelName,
                result.inputTokens, result.outputTokens, finishReason, System.currentTimeMillis() - startedAt,
                success, result.error, promptSummary);
        return result;
    }

    // ==================== 草稿池查询/保存/试跑/采纳 ====================

    public SaResult getRecord(String recordNo) {
        Integer projectId = requireProjectId();
        AiApiCaseGenRecord record = loadRecordChecked(recordNo, projectId);
        recoverInterrupted(record);
        return SaResult.ok().setData(buildDetailView(record));
    }

    public SaResult listRecords(Integer apiId) {
        Integer projectId = requireProjectId();
        if (apiId == null) {
            throw new BusinessException("缺少接口 apiId");
        }
        QueryWrapper<AiApiCaseGenRecord> query = new QueryWrapper<>();
        query.eq("project_id", projectId).eq("api_id", apiId)
                .orderByDesc("create_time").last("limit 50");
        List<AiApiCaseGenRecord> records = recordMapper.selectList(query);
        List<Map<String, Object>> result = new ArrayList<>();
        for (AiApiCaseGenRecord r : records) {
            recoverInterrupted(r);
            List<Map<String, Object>> rounds = parseMaps(r.getRounds());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("recordNo", r.getRecordNo());
            item.put("apiId", r.getApiId());
            item.put("status", r.getStatus());
            item.put("inputSummary", r.getInputSummary());
            item.put("lastError", r.getLastError());
            item.put("draftCount", parseDrafts(r.getCurrentDrafts()).size());
            item.put("roundCount", rounds.size());
            item.put("createTime", r.getCreateTime());
            item.put("updateTime", r.getUpdateTime());
            result.add(item);
        }
        return SaResult.ok().setData(result);
    }

    public SaResult saveDrafts(String recordNo, List<ApiCaseDraft> submitted) {
        Integer projectId = requireProjectId();
        AiApiCaseGenRecord record = loadRecordChecked(recordNo, projectId);
        ensureIdle(record, record.getRecordNo());
        if (submitted == null || submitted.isEmpty()) {
            throw new BusinessException("提交的草稿列表不能为空");
        }

        ApiRequest baseSnapshot = parseBaseSnapshot(record.getInputSnapshot());
        List<FixedParam> fixedParams = parseFixedParams(record.getFixedParams());
        List<ApiCaseDraft> pool = parseDrafts(record.getCurrentDrafts());
        Map<String, ApiCaseDraft> patchMap = new LinkedHashMap<>();
        for (ApiCaseDraft item : submitted) {
            if (item == null || StringUtils.isBlank(item.getDraftId())) {
                throw new BusinessException("编辑草稿必须携带 draftId");
            }
            patchMap.put(item.getDraftId(), item);
        }

        List<ApiCaseDraft> mergedPool = new ArrayList<>();
        for (ApiCaseDraft existing : pool) {
            ApiCaseDraft target = existing;
            ApiCaseDraft patch = patchMap.remove(existing.getDraftId());
            try {
                if (patch != null && existing.getAdoptedCaseId() == null) {
                    target = poolMerger.applyManualEdit(existing, patch, baseSnapshot, record.getEnvId(), fixedParams);
                } else if (patch == null) {
                    ApiRequest entity = materializer.toPlainApiRequest(existing);
                    formatValidator.validate(entity);
                }
                mergedPool.add(target);
            } catch (IllegalArgumentException e) {
                throw new BusinessException("用例「" + target.getApiName() + "」格式校验失败：" + e.getMessage());
            }
        }
        if (!patchMap.isEmpty()) {
            throw new BusinessException("部分草稿已被更新，请刷新草稿池后重试");
        }
        Map<String, String> fpToId = new HashMap<>();
        Map<String, String> idToName = new HashMap<>();
        for (ApiCaseDraft d : mergedPool) idToName.put(d.getDraftId(), d.getApiName());
        for (ApiCaseDraft d : mergedPool) {
            String fp = ApiCaseFingerprint.caseFingerprint(d);
            String otherId = fpToId.putIfAbsent(fp, d.getDraftId());
            if (otherId != null && !otherId.equals(d.getDraftId())) {
                throw new BusinessException("草稿「" + d.getApiName() + "」与「" + idToName.get(otherId)
                        + "」的入参和预期状态码完全重复");
            }
        }

        UpdateWrapper<AiApiCaseGenRecord> update = baseUpdate(record.getRecordNo(), projectId)
                .set("current_drafts", poolToJson(mergedPool))
                .set("update_time", new Date());
        recordMapper.update(null, update);
        return SaResult.ok().setData(buildDetailView(reloadById(record.getId())));
    }

    public SaResult trialRun(ApiCaseTrialRunRequest request) {
        Integer projectId = requireProjectId();
        if (request == null || StringUtils.isBlank(request.getRecordNo())) {
            throw new BusinessException("缺少会话 recordNo");
        }
        AiApiCaseGenRecord record = loadRecordChecked(request.getRecordNo().trim(), projectId);
        Integer teamId = TeamContextHolder.getTeamId();
        ApiRequest baseSnapshot = parseBaseSnapshot(record.getInputSnapshot());
        List<FixedParam> fixedParams = parseFixedParams(record.getFixedParams());
        List<ApiCaseDraft> pool = parseDrafts(record.getCurrentDrafts());

        List<ApiCaseDraft> targets = new ArrayList<>();
        if (request.getItems() != null && !request.getItems().isEmpty()) {
            Map<String, ApiCaseDraft> poolMap = new HashMap<>();
            for (ApiCaseDraft d : pool) poolMap.put(d.getDraftId(), d);
            for (ApiCaseDraft item : request.getItems()) {
                if (item == null || item.getDraftId() == null || !poolMap.containsKey(item.getDraftId())) {
                    throw new BusinessException("试跑草稿必须对应当前草稿池中的 draftId");
                }
                targets.add(poolMerger.applyManualEdit(poolMap.get(item.getDraftId()), item,
                        baseSnapshot, record.getEnvId(), fixedParams));
            }
        } else {
            Set<String> idFilter = request.getDraftIds() != null
                    ? new java.util.HashSet<>(request.getDraftIds()) : null;
            for (ApiCaseDraft d : pool) {
                if (idFilter == null || idFilter.contains(d.getDraftId())) {
                    targets.add(d);
                }
            }
        }
        if (targets.isEmpty()) {
            throw new BusinessException("请至少选择一条要试跑的草稿");
        }
        if (targets.size() > MAX_TRIAL_BATCH) {
            throw new BusinessException("单次试跑最多选择 " + MAX_TRIAL_BATCH + " 条草稿");
        }

        Integer envId = request.getEnvId() != null ? request.getEnvId() : record.getEnvId();
        Environment env = checkEnvironment(envId, teamId);
        List<Map<String, Object>> results = new ArrayList<>();
        long start = System.currentTimeMillis();

        for (ApiCaseDraft draft : targets) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("draftId", draft.getDraftId());
            row.put("caseName", draft.getApiName());
            try {
                ApiRequest reqObj = materializer.toPlainApiRequest(draft);
                reqObj.setId(null);
                reqObj.setCreateUserId(record.getCreateUserId());
                reqObj.setProjectId(projectId);
                if (reqObj.getTeamId() == null) reqObj.setTeamId(teamId != null ? teamId : baseSnapshot.getTeamId());
                formatValidator.validate(reqObj);
                if (env != null) {
                    String serveAddress = firstServeAddress(env);
                    if (StringUtils.isNotBlank(serveAddress)) {
                        reqObj.getEnvInfo().setBaseUrl(serveAddress);
                    }
                    reqObj.getEnvInfo().setEnvName(env.getEnvName());
                }
                String unsafeReason = ApiUrlSafetyChecker.check(reqObj);
                if (unsafeReason != null) {
                    row.put("passed", false);
                    row.put("errorMessage", unsafeReason);
                    results.add(row);
                    continue;
                }
                if (System.currentTimeMillis() - start > TRIAL_OVERALL_BUDGET_MS) {
                    row.put("passed", false);
                    row.put("errorMessage", "试跑整体超时，剩余草稿未执行");
                    results.add(row);
                    continue;
                }
                SaResult sa = apiRequestService.debugByConfig(reqObj);
                Object data = sa != null ? sa.getData() : null;
                if (data instanceof TestHttpResponse resp) {
                    row.put("statusCode", resp.getStatusCode());
                    row.put("responseTimeMs", resp.getResponseTimeMs());
                    row.put("assertionResults", resp.getAssertionResults());
                    row.put("responseBody", truncate(resp.getBodyAsString(), 2000));
                    row.put("errorMessage", resp.getErrorMessage());
                    row.put("passed", computeAssertionsPassed(resp));
                } else {
                    row.put("passed", false);
                    row.put("errorMessage", sa != null && StringUtils.isNotBlank(sa.getMsg())
                            ? sa.getMsg() : "试跑执行失败");
                }
            } catch (Exception e) {
                row.put("passed", false);
                row.put("errorMessage", "试跑异常：" + e.getMessage());
            }
            results.add(row);
        }
        return SaResult.ok().setData(results);
    }

    @Transactional(rollbackFor = Exception.class)
    public SaResult adopt(ApiCaseAdoptRequest request) {
        Integer projectId = requireProjectId();
        int userId = StpUtil.getLoginIdAsInt();
        if (request == null || StringUtils.isBlank(request.getRecordNo())) {
            throw new BusinessException("缺少会话 recordNo");
        }
        if (request.getItems() == null || request.getItems().isEmpty()) {
            throw new BusinessException("请至少选择一条用例入库");
        }
        String recordNo = request.getRecordNo().trim();
        AiApiCaseGenRecord record = recordMapper.selectOne(new QueryWrapper<AiApiCaseGenRecord>()
                .eq("record_no", recordNo).last("for update"));
        if (record == null || !projectId.equals(record.getProjectId())) {
            throw new BusinessException("会话记录不存在或无权访问");
        }
        ensureIdle(record, recordNo);

        ApiRequest baseSnapshot = parseBaseSnapshot(record.getInputSnapshot());
        List<FixedParam> fixedParams = parseFixedParams(record.getFixedParams());
        ApiRequest currentBase = requireAnchorInterface(record.getApiId(), projectId);
        String currentFp = ApiCaseFingerprint.interfaceFingerprint(currentBase);
        String snapshotFp = String.valueOf(parseMap(record.getInputSnapshot()).get("baseFingerprint"));
        if (!currentFp.equals(snapshotFp) && !Boolean.TRUE.equals(request.getConfirmOutdated())) {
            throw new BusinessException("接口定义已更新，当前草稿基于创建时的接口快照，请确认后继续或重新生成");
        }

        List<ApiCaseDraft> pool = parseDrafts(record.getCurrentDrafts());
        Map<String, ApiCaseDraft> poolMap = new HashMap<>();
        for (ApiCaseDraft d : pool) poolMap.put(d.getDraftId(), d);

        List<Map<String, Object>> adoptedDetail = parseMaps(record.getAdoptedDetail());
        Set<String> adoptedDraftIds = new java.util.HashSet<>();
        for (Map<String, Object> entry : adoptedDetail) {
            Object id = entry.get("draftId");
            if (id != null) adoptedDraftIds.add(String.valueOf(id));
        }

        List<ApiRequest> existingCases = queryLibraryCases(projectId, record.getApiId());
        Set<String> existingNames = new java.util.HashSet<>();
        Map<String, String> existingFps = new HashMap<>();
        for (ApiRequest c : existingCases) {
            if (c.getApiName() != null) existingNames.add(c.getApiName().trim());
            existingFps.putIfAbsent(ApiCaseFingerprint.caseFingerprint(c), c.getApiName());
        }

        List<Integer> savedIds = new ArrayList<>();
        List<String> newAdoptedDraftIds = new ArrayList<>();
        List<String> duplicateNames = new ArrayList<>();
        List<Map<String, Object>> duplicateDrafts = new ArrayList<>();
        Set<String> batchNames = new java.util.HashSet<>();
        int skipped = 0;
        Date now = new Date();

        for (ApiCaseDraft item : request.getItems()) {
            if (item == null || StringUtils.isBlank(item.getDraftId())) {
                throw new BusinessException("采纳项缺少 draftId");
            }
            ApiCaseDraft poolDraft = poolMap.get(item.getDraftId());
            if (poolDraft == null) {
                throw new BusinessException("所选草稿已不在草稿池中，请刷新后重试：" + item.getDraftId());
            }
            if (adoptedDraftIds.contains(poolDraft.getDraftId()) || poolDraft.getAdoptedCaseId() != null) {
                skipped++;
                continue;
            }

            ApiCaseDraft candidate;
            try {
                candidate = poolMerger.applyManualEdit(poolDraft, item, baseSnapshot, record.getEnvId(), fixedParams);
            } catch (IllegalArgumentException e) {
                throw new BusinessException("草稿「" + poolDraft.getApiName() + "」格式校验失败：" + e.getMessage());
            }
            ApiRequest entity = materializer.toPlainApiRequest(candidate);
            entity.setId(null);
            entity.setProjectId(projectId);
            entity.setTeamId(record.getTeamId() != null ? record.getTeamId()
                    : (baseSnapshot.getTeamId() != null ? baseSnapshot.getTeamId() : 0));
            entity.setCreateUserId(userId);
            entity.setUpdateUserId(userId);
            entity.setCreateTime(now);
            entity.setUpdateTime(now);
            entity.setIsDeleted(0);
            entity.setSourceDratId(record.getApiId());
            // 落库前最后一次格式校验，保证与用例列表格式完全一致
            formatValidator.validate(entity);

            String caseFp = ApiCaseFingerprint.caseFingerprint(entity);
            String name = entity.getApiName();
            if (existingFps.containsKey(caseFp)) {
                Map<String, Object> dup = new LinkedHashMap<>();
                dup.put("draftId", poolDraft.getDraftId());
                dup.put("caseName", name);
                dup.put("conflictWith", existingFps.get(caseFp));
                duplicateDrafts.add(dup);
                skipped++;
                continue;
            }
            if (existingNames.contains(name) || !batchNames.add(name)) {
                duplicateNames.add(name);
                skipped++;
                continue;
            }

            if (apiRequestMapper.insert(entity) != 1) {
                throw new BusinessException("用例入库失败：" + name);
            }
            savedIds.add(entity.getId());
            newAdoptedDraftIds.add(poolDraft.getDraftId());
            existingNames.add(name);
            existingFps.put(caseFp, name);
            adoptedDraftIds.add(poolDraft.getDraftId());
            poolDraft.setAdoptedCaseId(entity.getId());

            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("draftId", poolDraft.getDraftId());
            entry.put("caseId", entity.getId());
            entry.put("caseName", name);
            entry.put("adoptedAt", now);
            adoptedDetail.add(entry);
        }

        if (savedIds.isEmpty()) {
            throw new BusinessException("所选条目均已入库或为重复项，无需重复入库");
        }

        UpdateWrapper<AiApiCaseGenRecord> update = baseUpdate(recordNo, projectId)
                .set("current_drafts", poolToJson(pool))
                .set("adopted_detail", writeJson(adoptedDetail))
                .set("update_time", now);
        recordMapper.update(null, update);
        eventPublisher.publishEvent(new ProjectUpdateEvent(this, savedIds.size(),
                String.valueOf(projectId), UpdateDataType.API));

        String msg = "已入库 " + savedIds.size() + " 条用例";
        if (skipped > 0) {
            msg += "，跳过 " + skipped + " 条已入库或重复项";
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("savedIds", savedIds);
        result.put("adoptedDraftIds", newAdoptedDraftIds);
        result.put("skippedCount", skipped);
        result.put("duplicateNames", duplicateNames);
        result.put("duplicateDrafts", duplicateDrafts);
        return SaResult.ok(msg).setData(result);
    }

    public SaResult deleteRecord(String recordNo) {
        Integer projectId = requireProjectId();
        AiApiCaseGenRecord record = loadRecordChecked(StringUtils.trimToEmpty(recordNo), projectId);
        AiApiCaseStreamState state = registry.get(record.getRecordNo());
        if (state != null && !state.isFinalized()) {
            state.requestStop();
        }
        UpdateWrapper<AiApiCaseGenRecord> update = baseUpdate(record.getRecordNo(), projectId)
                .set("status", STATUS_ACTIVE)
                .set("is_deleted", 1)
                .set("deleted_at", new Date())
                .set("update_time", new Date());
        recordMapper.update(null, update);
        return SaResult.ok("已删除");
    }

    // ==================== 内部辅助 ====================

    private Map<String, Object> buildDetailView(AiApiCaseGenRecord record) {
        ApiRequest baseSnapshot = parseBaseSnapshot(record.getInputSnapshot());
        List<FixedParam> fixedParams = parseFixedParams(record.getFixedParams());
        List<ApiCaseDraft> pool = parseDrafts(record.getCurrentDrafts());
        boolean apiChanged = true;
        ApiRequest currentBase = apiRequestMapper.selectById(record.getApiId());
        if (currentBase != null && currentBase.getProjectId().equals(record.getProjectId())) {
            String currentFp = ApiCaseFingerprint.interfaceFingerprint(currentBase);
            apiChanged = !currentFp.equals(String.valueOf(parseMap(record.getInputSnapshot()).get("baseFingerprint")));
        }

        Map<String, Integer> adoptedMap = new LinkedHashMap<>();
        for (Map<String, Object> entry : parseMaps(record.getAdoptedDetail())) {
            Object draftId = entry.get("draftId");
            Object caseId = entry.get("caseId");
            if (draftId != null && caseId instanceof Number num) {
                adoptedMap.put(String.valueOf(draftId), num.intValue());
            }
        }

        Map<String, Object> view = new LinkedHashMap<>();
        view.put("recordNo", record.getRecordNo());
        view.put("apiId", record.getApiId());
        view.put("status", record.getStatus());
        view.put("envId", record.getEnvId());
        view.put("fixedParams", fixedParams);
        view.put("caseTypes", parseMap(record.getInputSnapshot()).get("caseTypes"));
        view.put("inputSummary", record.getInputSummary());
        view.put("apiChanged", apiChanged);
        view.put("drafts", pool);
        view.put("rounds", parseMaps(record.getRounds()));
        view.put("adoptedMap", adoptedMap);
        view.put("lastRawText", record.getLastRawText());
        view.put("lastError", record.getLastError());
        view.put("createTime", record.getCreateTime());
        view.put("updateTime", record.getUpdateTime());
        return view;
    }

    private void persistRoundStopped(AiApiCaseGenRecord record, List<Map<String, Object>> rounds,
                                     Map<String, Object> currentRound, AiApiCaseStreamState state) {
        persistRoundStopped(record, rounds, currentRound, state, null);
    }

    private void persistRoundStopped(AiApiCaseGenRecord record, List<Map<String, Object>> rounds,
                                     Map<String, Object> currentRound, AiApiCaseStreamState state,
                                     List<ApiCaseDraft> partialPool) {
        currentRound.put("status", "STOPPED");
        currentRound.put("reply", "已停止生成");
        currentRound.put("error", "已停止生成");
        UpdateWrapper<AiApiCaseGenRecord> update = baseUpdate(record.getRecordNo(), record.getProjectId())
                .set("status", STATUS_ACTIVE)
                .set("rounds", writeJson(rounds))
                .set("last_raw_text", state.rawTextSnapshot())
                .set("last_error", "已停止生成")
                .set("update_time", new Date());
        if (partialPool != null) {
            update.set("current_drafts", poolToJson(partialPool));
        }
        recordMapper.update(null, update);
    }

    private void persistRoundFailed(AiApiCaseGenRecord record, List<Map<String, Object>> rounds,
                                    Map<String, Object> currentRound, AiApiCaseStreamState state, String msg) {
        currentRound.put("status", "FAILED");
        currentRound.put("error", msg);
        recordMapper.update(null, baseUpdate(record.getRecordNo(), record.getProjectId())
                .set("status", STATUS_ACTIVE)
                .set("rounds", writeJson(rounds))
                .set("last_raw_text", state.rawTextSnapshot())
                .set("last_error", msg)
                .set("update_time", new Date()));
    }

    private void persistRawTextQuietly(String recordNo, String rawText) {
        try {
            recordMapper.update(null, new UpdateWrapper<AiApiCaseGenRecord>()
                    .eq("record_no", recordNo)
                    .set("last_raw_text", rawText)
                    .set("update_time", new Date()));
        } catch (Exception e) {
            log.debug("流式中间结果落库失败（忽略）: {}", e.getMessage());
        }
    }

    private void recoverInterrupted(AiApiCaseGenRecord record) {
        if (STATUS_GENERATING.equals(record.getStatus()) && !registry.isActive(record.getRecordNo())) {
            List<Map<String, Object>> rounds = parseMaps(record.getRounds());
            if (!rounds.isEmpty()) {
                Map<String, Object> last = rounds.get(rounds.size() - 1);
                if ("GENERATING".equals(last.get("status"))) {
                    last.put("status", "STOPPED");
                    last.put("error", "上次生成已中断");
                    last.put("reply", "上次生成已中断");
                }
            }
            Date now = new Date();
            recordMapper.update(null, baseUpdate(record.getRecordNo(), record.getProjectId())
                    .set("status", STATUS_ACTIVE)
                    .set("rounds", writeJson(rounds))
                    .set("last_error", "上次生成已中断")
                    .set("update_time", now));
            record.setStatus(STATUS_ACTIVE);
            record.setRounds(writeJson(rounds));
            record.setLastError("上次生成已中断");
            record.setUpdateTime(now);
        }
    }

    private void ensureIdle(AiApiCaseGenRecord record, String recordNo) {
        if (STATUS_GENERATING.equals(record.getStatus()) || registry.isActive(recordNo)) {
            throw new BusinessException("当前会话正在生成中，请等待完成或先停止");
        }
    }

    private AiApiCaseGenRecord loadRecordChecked(String recordNo, Integer projectId) {
        if (StringUtils.isBlank(recordNo)) {
            throw new BusinessException("缺少会话 recordNo");
        }
        AiApiCaseGenRecord record = loadRecordByNo(recordNo.trim());
        if (record == null || !projectId.equals(record.getProjectId())) {
            throw new BusinessException("会话记录不存在或无权访问");
        }
        return record;
    }

    private AiApiCaseGenRecord loadRecordByNo(String recordNo) {
        return recordMapper.selectOne(new QueryWrapper<AiApiCaseGenRecord>()
                .eq("record_no", recordNo));
    }

    private AiApiCaseGenRecord reloadById(Long id) {
        return recordMapper.selectById(id);
    }

    private ApiRequest requireAnchorInterface(Integer apiId, Integer projectId) {
        ApiRequest api = apiRequestMapper.selectById(apiId);
        if (api == null || !projectId.equals(api.getProjectId())
                || api.getApiNode() != ApiNodeType.INTERFACE
                || (api.getSourceDratId() != null && api.getSourceDratId() != 0)) {
            throw new BusinessException("锚定接口不存在或不属于当前项目");
        }
        return api;
    }

    private Environment checkEnvironment(Integer envId, Integer teamId) {
        if (envId == null || envId <= 0) {
            return null;
        }
        Environment env = environmentMapper.selectById(envId);
        if (env == null || (env.getIsDeleted() != null && env.getIsDeleted() != 0)) {
            throw new BusinessException("所选环境不存在");
        }
        if (teamId != null && env.getTeamId() != null && !teamId.equals(env.getTeamId())) {
            throw new BusinessException("所选环境不属于当前团队");
        }
        return env;
    }

    private String firstServeAddress(Environment env) {
        if (env.getServe() == null) return null;
        for (ServeParameter sp : env.getServe()) {
            if (sp != null && StringUtils.isNotBlank(sp.getAddress())) {
                return sp.getAddress().trim();
            }
        }
        return null;
    }

    private boolean computeAssertionsPassed(TestHttpResponse resp) {
        List<AssertResult> results = resp.getAssertionResults();
        if (results != null && !results.isEmpty()) {
            for (AssertResult r : results) {
                if (r != null && !Boolean.TRUE.equals(r.getSuccess())) {
                    return false;
                }
            }
            return true;
        }
        // 负向用例预期返回 400 时 http2xx 为 false，不能按 isSuccess() 误判
        return resp.getErrorMessage() == null && resp.getStatusCode() > 0;
    }

    private List<ApiRequest> queryLibraryCases(Integer projectId, Integer apiId) {
        QueryWrapper<ApiRequest> query = new QueryWrapper<>();
        query.eq("project_id", projectId).eq("source_drat_id", apiId);
        List<ApiRequest> list = apiRequestMapper.selectList(query);
        return list != null ? list : new ArrayList<>();
    }

    private List<ApiRequest> querySiblings(ApiRequest base, Integer projectId) {
        QueryWrapper<ApiRequest> query = new QueryWrapper<>();
        query.eq("project_id", projectId)
                .eq("parent_id", base.getParentId() == null ? 0 : base.getParentId())
                .eq("api_node", ApiNodeType.INTERFACE)
                .ne("id", base.getId())
                .and(w -> w.isNull("source_drat_id").or().eq("source_drat_id", 0))
                .last("limit 10");
        List<ApiRequest> list = apiRequestMapper.selectList(query);
        return list != null ? list : new ArrayList<>();
    }

    private List<FixedParam> normalizeFixedParamsSafe(List<FixedParam> fixedParams) {
        try {
            return validator.normalizeFixedParams(fixedParams);
        } catch (IllegalArgumentException e) {
            throw new BusinessException(e.getMessage());
        }
    }

    private Integer resolveTargetCount(String instruction, Integer requestedCount, Integer defaultValue) {
        if (StringUtils.isNotBlank(instruction)) {
            Matcher m = COUNT_PATTERN.matcher(instruction);
            if (m.find()) {
                String token = m.group(1);
                int n = Character.isDigit(token.charAt(0))
                        ? Integer.parseInt(token)
                        : CN_NUM.getOrDefault(token.charAt(0), 0);
                if (n > 0) return Math.min(n, MAX_COUNT);
            }
        }
        if (requestedCount != null && requestedCount > 0) {
            return Math.min(requestedCount, MAX_COUNT);
        }
        return defaultValue;
    }

    private Map<String, Object> newRoundMap(int round, String instruction) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("round", round);
        map.put("instruction", instruction);
        map.put("status", "GENERATING");
        map.put("reply", "");
        map.put("time", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()));
        return map;
    }

    private String buildSnapshotJson(ApiRequest base, List<String> caseTypes) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("baseApi", base);
        snapshot.put("baseFingerprint", ApiCaseFingerprint.interfaceFingerprint(base));
        snapshot.put("caseTypes", caseTypes != null ? caseTypes : List.of());
        return writeJson(snapshot);
    }

    private List<ApiCaseTypeCatalog.TypeItem> resolveCaseTypes(List<String> codes, boolean requireNonEmpty) {
        List<ApiCaseTypeCatalog.TypeItem> items;
        try {
            items = ApiCaseTypeCatalog.resolveSelected(codes);
        } catch (IllegalArgumentException e) {
            throw new BusinessException(e.getMessage());
        }
        if (requireNonEmpty && items.isEmpty()) {
            throw new BusinessException("请先选择要生成的用例类型");
        }
        return items;
    }

    @SuppressWarnings("unchecked")
    private ApiRequest parseBaseSnapshot(String json) {
        Map<String, Object> snapshot = parseMap(json);
        Object baseObj = snapshot.get("baseApi");
        if (baseObj == null) {
            throw new BusinessException("会话接口快照缺失");
        }
        return objectMapper.convertValue(baseObj, ApiRequest.class);
    }

    private UpdateWrapper<AiApiCaseGenRecord> baseUpdate(String recordNo, Integer projectId) {
        return new UpdateWrapper<AiApiCaseGenRecord>()
                .eq("record_no", recordNo).eq("project_id", projectId);
    }

    private String poolToJson(List<ApiCaseDraft> pool) {
        return writeJson(pool);
    }

    private List<ApiCaseDraft> parseDrafts(String json) {
        if (StringUtils.isBlank(json)) return new ArrayList<>();
        try {
            return objectMapper.readValue(json, new TypeReference<List<ApiCaseDraft>>() {});
        } catch (Exception e) {
            throw new BusinessException("会话草稿数据解析失败");
        }
    }

    private List<FixedParam> parseFixedParams(String json) {
        if (StringUtils.isBlank(json)) return new ArrayList<>();
        try {
            return objectMapper.readValue(json, new TypeReference<List<FixedParam>>() {});
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private List<Map<String, Object>> parseMaps(String json) {
        if (StringUtils.isBlank(json)) return new ArrayList<>();
        try {
            return objectMapper.readValue(json, new TypeReference<List<Map<String, Object>>>() {});
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private Map<String, Object> parseMap(String json) {
        if (StringUtils.isBlank(json)) return new LinkedHashMap<>();
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {});
        } catch (Exception e) {
            throw new BusinessException("会话快照解析失败");
        }
    }

    private String writeJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            throw new BusinessException("JSON 序列化失败");
        }
    }

    private String truncate(String s, int max) {
        if (s == null || s.length() <= max) return s;
        return s.substring(0, max) + "...";
    }

    private void runWithContext(Integer projectId, Integer teamId, Runnable task) {
        Integer prevProject = ProjectContextHolder.getProjectId();
        Integer prevTeam = TeamContextHolder.getTeamId();
        ProjectContextHolder.setProjectId(projectId);
        if (teamId != null) {
            TeamContextHolder.setTeamId(teamId);
        }
        try {
            task.run();
        } catch (Exception e) {
            log.error("AI 接口用例后台任务未捕获异常 recordProject={}", projectId, e);
        } finally {
            if (prevProject != null) ProjectContextHolder.setProjectId(prevProject);
            else ProjectContextHolder.clear();
            if (prevTeam != null) TeamContextHolder.setTeamId(prevTeam);
            else TeamContextHolder.clear();
        }
    }

    private Integer requireProjectId() {
        Integer projectId = ProjectContextHolder.getProjectId();
        if (projectId == null) {
            throw new BusinessException("缺少项目上下文（X-Project-Id）");
        }
        return projectId;
    }

    /** 流式增量处理：每解析出一条完整模型草稿就立即物化、格式校验、去重并以 data-case 单条下发 */
    private class SingleCaseStreamProcessor {
        private final String recordNo;
        private final AiApiCaseStreamState state;
        private final ApiRequest baseSnapshot;
        private final Integer envId;
        private final List<FixedParam> fixedParams;
        private final List<ApiRequest> libraryCases;
        private final Set<String> allowedCaseTypes;
        private List<ApiCaseDraft> workingPool;
        private final ApiCaseStreamItemExtractor extractor = new ApiCaseStreamItemExtractor();
        private int seq = 0;
        private final Object lock = new Object();

        SingleCaseStreamProcessor(String recordNo, AiApiCaseStreamState state, ApiRequest baseSnapshot,
                                  Integer envId, List<FixedParam> fixedParams, List<ApiRequest> libraryCases,
                                  Set<String> allowedCaseTypes, List<ApiCaseDraft> initialPool) {
            this.recordNo = recordNo;
            this.state = state;
            this.baseSnapshot = baseSnapshot;
            this.envId = envId;
            this.fixedParams = fixedParams;
            this.libraryCases = libraryCases;
            this.allowedCaseTypes = allowedCaseTypes;
            this.workingPool = poolMerger.copyPool(initialPool);
        }

        void onModelText(String fullAccumulatedText) {
            List<ApiCaseStreamItemExtractor.ExtractedItem> items;
            try {
                synchronized (lock) {
                    items = extractor.poll(fullAccumulatedText);
                }
            } catch (Exception e) {
                log.debug("增量扫描器异常（留待整轮解析兜底）：{}", e.getMessage());
                return;
            }
            for (ApiCaseStreamItemExtractor.ExtractedItem item : items) {
                synchronized (lock) {
                    try {
                        ApiCaseDraft parsed = promptService.parseSingleItem(item.rawJson(), item.arrayKey());
                        AiApiCasePromptService.RawModelOutput single = new AiApiCasePromptService.RawModelOutput();
                        if ("update".equals(item.arrayKey())) {
                            single.update.add(parsed);
                        } else {
                            single.add.add(parsed);
                        }
                        ApiCasePoolMerger.MergeOutcome mo = poolMerger.apply(single, workingPool, baseSnapshot,
                                envId, fixedParams, libraryCases, true, allowedCaseTypes);
                        if (mo.addedCount > 0) {
                            Set<String> oldIds = new HashSet<>();
                            for (ApiCaseDraft d : workingPool) oldIds.add(d.getDraftId());
                            for (ApiCaseDraft d : mo.newPool) {
                                if (!oldIds.contains(d.getDraftId())) {
                                    emitOne(d, "ADD");
                                }
                            }
                        } else if (mo.updatedCount > 0) {
                            for (ApiCaseDraft d : mo.newPool) {
                                if (parsed.getDraftId() != null && parsed.getDraftId().equals(d.getDraftId())) {
                                    emitOne(d, "UPDATE");
                                }
                            }
                        }
                        workingPool = mo.newPool;
                    } catch (Exception e) {
                        log.debug("流式单条未即时下发（交由整轮终态校验处理）：{}", e.getMessage());
                    }
                }
            }
        }

        private void emitOne(ApiCaseDraft d, String action) {
            Map<String, Object> payload = caseEventPayload(recordNo, d, action);
            payload.put("seq", ++seq);
            state.emitData("data-case", payload);
        }

        List<ApiCaseDraft> getWorkingPool() {
            synchronized (lock) {
                return poolMerger.copyPool(workingPool);
            }
        }
    }

    private static class ModelCallResult {
        StringBuilder content = new StringBuilder();
        Integer inputTokens;
        Integer outputTokens;
        String modelName;
        String finishReason;
        String error;
        boolean stopped;
    }

}
