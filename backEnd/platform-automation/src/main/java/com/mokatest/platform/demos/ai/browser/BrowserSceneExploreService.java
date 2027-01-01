package com.mokatest.platform.demos.ai.browser;

import cn.dev33.satoken.stp.StpUtil;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mokatest.platform.demos.ai.browser.BrowserExploreModels.DraftStep;
import com.mokatest.platform.demos.ai.browser.BrowserExploreModels.ExploreRequest;
import com.mokatest.platform.demos.ai.browser.BrowserExploreModels.ExploreResult;
import com.mokatest.platform.demos.ai.browser.mcp.McpServerLauncher;
import com.mokatest.platform.demos.ai.config.ModelManager;
import com.mokatest.platform.demos.api.domain.requestModel.ApiSceneConfig;
import com.mokatest.platform.demos.config.saTokenConfig.ProjectContextHolder;
import com.mokatest.platform.demos.domain.ui.Scene;
import com.mokatest.platform.demos.domain.ui.SceneSetting;
import com.mokatest.platform.demos.domain.ui.dto.record.RecordSaveDTO;
import com.mokatest.platform.demos.domain.ui.dto.record.RecordStepDraftVO;
import com.mokatest.platform.demos.exception.BusinessException;
import com.mokatest.platform.demos.mapper.SceneMapper;
import com.mokatest.platform.demos.service.ProjectPermissionChecker;
import com.mokatest.platform.demos.service.RecordService;
import jakarta.annotation.PreDestroy;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * UI 场景页「AI 浏览器生成」任务服务（内存任务态 + 平台原生 Java 引擎回放验收 + 复用 RecordService 入库）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BrowserSceneExploreService {

    private static final Gson GSON = new Gson();
    private static final long TASK_TTL_MS = 30 * 60 * 1000L;
    private static final int MAX_IN_FLIGHT_TASKS = 6;

    private final ModelManager modelManager;
    private final ProjectPermissionChecker projectPermissionChecker;
    private final AuthStateProvider authStateProvider;
    private final JavaDraftReplayVerifier javaDraftReplayVerifier;
    private final RecordService recordService;
    private final SceneMapper sceneMapper;

    @Value("${ai.browser.mcp-base-url:http://127.0.0.1:18931}")
    private String mcpBaseUrl;

    private final Map<String, TaskState> tasks = new ConcurrentHashMap<>();
    private final ExecutorService executor = Executors.newFixedThreadPool(3, r -> {
        Thread t = new Thread(r, "browser-scene-explore-worker");
        t.setDaemon(true);
        return t;
    });

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }

    public Map<String, Object> startTask(StartRequest request) {
        Integer projectId = requireProjectId();
        String loginId = StpUtil.getLoginIdAsString();
        if (!projectPermissionChecker.hasPermissionByProjectId(projectId, loginId)) {
            throw new BusinessException("当前用户无该项目访问权限");
        }
        if (request == null || request.getGoal() == null || request.getGoal().isBlank()) {
            throw new BusinessException("请填写测试目标");
        }
        String startUrl = request.getStartUrl() == null ? "" : request.getStartUrl().trim();
        if (!startUrl.startsWith("http://") && !startUrl.startsWith("https://")) {
            throw new BusinessException("起始 URL 必须是 http/https 地址");
        }
        cleanupExpired();
        long inFlight = tasks.values().stream()
                .filter(t -> "RUNNING".equals(t.status) || "QUEUED".equals(t.status))
                .count();
        if (inFlight >= MAX_IN_FLIGHT_TASKS) {
            throw new BusinessException("当前浏览器探索任务较多（最多同时排队 " + MAX_IN_FLIGHT_TASKS + " 个），请稍后重试");
        }

        TaskState s = new TaskState();
        s.taskId = "bst_" + UUID.randomUUID().toString().replace("-", "");
        s.projectId = projectId;
        s.userId = StpUtil.getLoginIdAsInt();
        s.goal = request.getGoal().trim();
        s.startUrl = startUrl;
        s.environmentId = request.getEnvironmentId();
        s.authSceneId = request.getAuthSceneId();
        s.parentId = request.getParentId();
        s.createdAt = System.currentTimeMillis();
        s.updatedAt = s.createdAt;
        s.status = "QUEUED";
        s.stage = "排队等待浏览器探索资源";
        tasks.put(s.taskId, s);
        BrowserLivePreviewStore.start(s.taskId, loginId);

        executor.execute(() -> runTask(s));
        return BrowserExploreModels.mapOf("taskId", s.taskId, "status", s.status);
    }

    private void runTask(TaskState s) {
        try {
            s.status = "RUNNING";
            s.stage = s.authSceneId != null ? "正在执行认证场景获取登录态..." : "正在启动浏览器探索会话";
            s.updatedAt = System.currentTimeMillis();

            String storageState = null;
            if (s.authSceneId != null) {
                storageState = authStateProvider.buildStorageState(s.projectId, s.authSceneId, s.environmentId);
                s.storageStateJson = storageState;
            }

            if (!McpServerLauncher.isRunning(mcpBaseUrl)) {
                s.stage = "正在自动拉起本地 Playwright MCP 服务（首次启动需数秒）...";
                s.updatedAt = System.currentTimeMillis();
            }
            McpServerLauncher.ensureRunning(mcpBaseUrl, "/mcp");

            ChatModel model = modelManager.getChatModel(s.projectId);
            BrowserMcpExploreService exploreService = new BrowserMcpExploreService(model, mcpBaseUrl)
                    .withExecutionOptions(180_000L, () -> s.cancelRequested, null)
                    .withStorageStateJson(storageState);
            exploreService.withLivePreviewToken(s.taskId);

            s.stage = "AI 正在浏览器中探索并验证业务结果";
            ExploreResult result = exploreService.explore(new ExploreRequest(s.goal, s.startUrl, null, 28, 1));
            s.steps = toDraftVoList(result.steps());
            s.modelRounds = result.modelRounds();
            s.durationMs = result.durationMs();
            s.inputTokens = result.inputTokens();
            s.outputTokens = result.outputTokens();
            s.mcpStatus = result.status();
            s.mcpMessage = result.message();

            if (s.cancelRequested || "CANCELLED".equals(result.status())) {
                s.status = "CANCELLED";
                s.stage = "已取消本次探索";
                return;
            }

            s.stage = "正在用平台 Java 引擎做干净回放验收（1 轮）";
            Map<String, Object> javaReport = javaDraftReplayVerifier.verify(
                    s.steps, Map.of(), s.environmentId, s.storageStateJson, s.projectId,
                    s.taskId, 1, s.taskId, null);
            s.javaReplayReport = javaReport;
            s.verifiedAssertions = countAsserts(s.steps);
            s.verifiedFingerprint = fingerprint(s.steps);
            s.version = System.currentTimeMillis();

            boolean javaPassed = Boolean.TRUE.equals(javaReport.get("passed")) && s.verifiedAssertions > 0;
            if ("VERIFIED".equals(result.status()) && javaPassed) {
                s.status = "VERIFIED";
                s.stage = "探索与平台原生引擎回放均通过，可确认保存为场景";
            } else if ("VERIFIED".equals(result.status())) {
                s.status = "REPLAY_FAILED";
                s.stage = "探索现场完成，但平台 Java 引擎回放未通过（可删除问题步骤后点重新验证）";
            } else {
                s.status = "EXPLORATION_INCOMPLETE";
                s.stage = "AI 探索未在预算内完成全部目标验证（预览为已执行成功的部分步骤）";
            }
            s.updatedAt = System.currentTimeMillis();
        } catch (Exception e) {
            log.warn("场景页浏览器探索任务失败 taskId={}: {}", s.taskId, e.getMessage(), e);
            s.status = s.cancelRequested ? "CANCELLED" : "FAILED";
            s.stage = s.cancelRequested ? "已取消" : "执行失败";
            s.errorMessage = abbreviate(String.valueOf(e.getMessage()), 300);
            s.updatedAt = System.currentTimeMillis();
        } finally {
            BrowserLivePreviewStore.finish(s.taskId, true);
        }
    }

    public Map<String, Object> getTaskView(String taskId) {
        TaskState s = requireOwnedTask(taskId);
        cleanupExpired();
        return toView(s);
    }

    public Map<String, Object> cancelTask(String taskId) {
        TaskState s = requireOwnedTask(taskId);
        s.cancelRequested = true;
        if ("QUEUED".equals(s.status) || "RUNNING".equals(s.status)) {
            s.status = "CANCELLED";
            s.stage = "已请求取消，正在关闭浏览器会话";
        }
        return toView(s);
    }

    public Map<String, Object> replayTask(String taskId, List<RecordStepDraftVO> steps) {
        return replayTask(taskId, steps, null, null);
    }

    public Map<String, Object> replayTask(String taskId, List<RecordStepDraftVO> steps, String liveToken, List<Integer> stepLocalIds) {
        return replayTask(taskId, steps, liveToken, stepLocalIds, null);
    }

    public Map<String, Object> replayTask(String taskId, List<RecordStepDraftVO> steps, String liveToken,
                                          List<Integer> stepLocalIds, SceneSetting sceneSetting) {
        TaskState s = requireOwnedTask(taskId);
        acquireTaskOperation(s);
        try {
            return doReplayTask(s, steps, liveToken, stepLocalIds, sceneSetting);
        } finally {
            s.operationInProgress.set(false);
        }
    }

    private Map<String, Object> doReplayTask(TaskState s, List<RecordStepDraftVO> steps, String liveToken,
                                             List<Integer> stepLocalIds, SceneSetting sceneSetting) {
        if ("RUNNING".equals(s.status) || "QUEUED".equals(s.status)) {
            throw new BusinessException("探索仍在进行中，请等待结束后再回放验证");
        }
        if (steps == null || steps.isEmpty()) {
            throw new BusinessException("草稿步骤不能为空");
        }
        List<RecordStepDraftVO> normalized = normalizeSteps(steps);
        s.stage = "正在按所选场景配置用平台 Java 引擎回放验证";
        SceneSetting effectiveSetting = sceneSetting != null ? sceneSetting : s.sceneSetting;
        Map<String, Object> report = effectiveSetting != null
                ? javaDraftReplayVerifier.verify(normalized, Map.of(), s.environmentId, s.storageStateJson, s.projectId,
                        s.taskId, 1, liveToken, stepLocalIds, effectiveSetting)
                : javaDraftReplayVerifier.verify(normalized, Map.of(), s.environmentId, s.storageStateJson, s.projectId,
                        s.taskId, 1, liveToken, stepLocalIds);
        if (sceneSetting != null) {
            s.sceneSetting = sceneSetting;
            if (sceneSetting.getApiSceneConfig() != null && sceneSetting.getApiSceneConfig().getEnvironmentId() != null) {
                s.environmentId = sceneSetting.getApiSceneConfig().getEnvironmentId();
            }
        }
        s.javaReplayReport = report;
        s.steps = normalized;
        s.verifiedAssertions = countAsserts(s.steps);
        s.verifiedFingerprint = fingerprint(s.steps);
        s.version = System.currentTimeMillis();
        s.errorMessage = null;
        boolean pass = Boolean.TRUE.equals(report.get("passed")) && s.verifiedAssertions > 0;
        s.status = pass ? "VERIFIED" : "REPLAY_FAILED";
        s.stage = pass ? "修改后的草稿已通过平台原生回放验证" : "修改后的草稿回放未通过";
        s.updatedAt = System.currentTimeMillis();
        return toView(s);
    }

    public Map<String, Object> saveTask(String taskId, SaveRequest request) {
        TaskState s = requireOwnedTask(taskId);
        acquireTaskOperation(s);
        try {
            return doSaveTask(s, request);
        } finally {
            s.operationInProgress.set(false);
        }
    }

    private Map<String, Object> doSaveTask(TaskState s, SaveRequest request) {
        if ("RUNNING".equals(s.status) || "QUEUED".equals(s.status)) {
            throw new BusinessException("探索仍在进行中，请等待完成后再保存");
        }
        String name = request != null && request.getName() != null ? request.getName().trim() : "";
        if ((request == null || request.getSceneId() == null) && name.isEmpty()) {
            throw new BusinessException("新建场景时场景名称不能为空");
        }

        List<RecordStepDraftVO> submitted = (request != null && request.getSteps() != null && !request.getSteps().isEmpty())
                ? normalizeSteps(request.getSteps()) : s.steps;
        if (submitted.isEmpty()) {
            throw new BusinessException("保存步骤不能为空");
        }

        SceneSetting effectiveSceneSetting = request != null && request.getSceneSetting() != null
                ? request.getSceneSetting() : s.sceneSetting;
        String fp = fingerprint(submitted);
        boolean alreadyVerified = fp.equals(s.verifiedFingerprint)
                && s.javaReplayReport != null && Boolean.TRUE.equals(s.javaReplayReport.get("passed"));
        boolean skipVerify = request != null && Boolean.TRUE.equals(request.getSkipVerify());
        if (!skipVerify && !alreadyVerified) {
            s.stage = "保存前正在用平台 Java 引擎重新验证草稿...";
            Map<String, Object> report = effectiveSceneSetting != null
                    ? javaDraftReplayVerifier.verify(submitted, Map.of(), s.environmentId, s.storageStateJson,
                            s.projectId, s.taskId, 1, null, null, effectiveSceneSetting)
                    : javaDraftReplayVerifier.verify(submitted, Map.of(), s.environmentId, s.storageStateJson,
                            s.projectId, s.taskId, 1);
            s.javaReplayReport = report;
            s.steps = submitted;
            s.verifiedAssertions = countAsserts(submitted);
            s.verifiedFingerprint = fp;
            s.version = System.currentTimeMillis();
            s.updatedAt = System.currentTimeMillis();
            if (!Boolean.TRUE.equals(report.get("passed")) || s.verifiedAssertions == 0) {
                throw new BusinessException("保存前平台引擎回放未通过，已取消保存：" + summarizeFailure(report)
                        + "（可在卡片中删除问题步骤或调整后重试）");
            }
        }

        if (s.savedSceneId != null && fp.equals(s.savedFingerprint)) {
            return BrowserExploreModels.mapOf("sceneId", s.savedSceneId, "idempotent", true);
        }

        Integer sceneId = persistStepsToScene(s.projectId, s.environmentId, submitted,
                name.isEmpty() ? null : name, request != null ? request.getDescription() : null,
                request != null ? request.getParentId() : null, request != null ? request.getSceneId() : null,
                request != null ? request.getSyncElementsToLibrary() : null,
                request != null ? request.getElementParentId() : null,
                "aib_" + s.taskId + "_" + Integer.toHexString(fp.hashCode()), effectiveSceneSetting);

        s.savedSceneId = sceneId;
        s.savedFingerprint = fp;
        s.stage = "已保存场景（ID: " + sceneId + "）";
        s.updatedAt = System.currentTimeMillis();
        return BrowserExploreModels.mapOf("sceneId", sceneId, "idempotent", false);
    }

    /**
     * 无状态草稿验证（不依赖内存 taskId）：供 AI 工作台历史探索卡片等场景直接验证步骤草稿。
     */
    public Map<String, Object> validateDraft(ValidateDraftRequest request) {
        Integer projectId = requireProjectId();
        if (request == null || request.getSteps() == null || request.getSteps().isEmpty()) {
            throw new BusinessException("草稿步骤不能为空");
        }
        List<RecordStepDraftVO> normalized = normalizeSteps(request.getSteps());
        String storageState = resolveStorageStateJson(projectId, request.getAuthSceneId(),
                request.getEnvironmentId(), request.getStorageStatePath());
        String verifyTag = "draft-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        Map<String, Object> report = javaDraftReplayVerifier.verify(
                normalized, Map.of(), request.getEnvironmentId(), storageState, projectId, verifyTag, 1,
                request.getLiveToken(), request.getStepLocalIds(), request.getSceneSetting());
        int asserts = countAsserts(normalized);
        boolean pass = Boolean.TRUE.equals(report.get("passed")) && asserts > 0;
        return BrowserExploreModels.mapOf(
                "passed", pass,
                "status", pass ? "VERIFIED" : "REPLAY_FAILED",
                "verifiedAssertions", asserts,
                "steps", normalized,
                "javaReplayReport", report,
                "replayReport", report,
                "errorMessage", pass ? "" : summarizeFailure(report));
    }

    /**
     * 无状态草稿保存（不依赖内存 taskId）：默认保存前用 Java 引擎跑 1 轮回放门禁，skipVerify=true 可跳过。
     * 使用前端传入的 batchId 走 RecordService 幂等防重。
     */
    public Map<String, Object> saveDraft(SaveDraftDirectRequest request) {
        Integer projectId = requireProjectId();
        if (request == null || request.getSteps() == null || request.getSteps().isEmpty()) {
            throw new BusinessException("保存步骤不能为空");
        }
        String name = request.getName() != null ? request.getName().trim() : "";
        if (request.getSceneId() == null && name.isEmpty()) {
            throw new BusinessException("新建场景时场景名称不能为空");
        }
        List<RecordStepDraftVO> submitted = normalizeSteps(request.getSteps());
        boolean skipVerify = Boolean.TRUE.equals(request.getSkipVerify());
        if (!skipVerify) {
            String storageState = resolveStorageStateJson(projectId, request.getAuthSceneId(),
                    request.getEnvironmentId(), request.getStorageStatePath());
            String verifyTag = "draftsave-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
            Map<String, Object> report = request.getSceneSetting() != null
                    ? javaDraftReplayVerifier.verify(submitted, Map.of(), request.getEnvironmentId(), storageState,
                            projectId, verifyTag, 1, null, null, request.getSceneSetting())
                    : javaDraftReplayVerifier.verify(submitted, Map.of(), request.getEnvironmentId(), storageState,
                            projectId, verifyTag, 1);
            if (!Boolean.TRUE.equals(report.get("passed")) || countAsserts(submitted) == 0) {
                throw new BusinessException("保存前平台引擎回放未通过，已取消保存：" + summarizeFailure(report)
                        + "（可在保存弹窗勾选「强制保存」跳过验证）");
            }
        }

        String rawBatch = request.getBatchId() == null ? "" : request.getBatchId().replaceAll("[^a-zA-Z0-9_-]", "");
        if (rawBatch.length() > 40) rawBatch = rawBatch.substring(0, 40);
        if (rawBatch.isEmpty()) rawBatch = UUID.randomUUID().toString().replace("-", "");
        Integer envId = request.getSceneSetting() != null && request.getSceneSetting().getApiSceneConfig() != null
                && request.getSceneSetting().getApiSceneConfig().getEnvironmentId() != null
                ? request.getSceneSetting().getApiSceneConfig().getEnvironmentId() : request.getEnvironmentId();
        Integer sceneId = persistStepsToScene(projectId, envId, submitted,
                name.isEmpty() ? null : name, request.getDescription(), request.getParentId(),
                request.getSceneId(), request.getSyncElementsToLibrary(), request.getElementParentId(), "aibd_" + rawBatch,
                request.getSceneSetting());
        return BrowserExploreModels.mapOf("sceneId", sceneId);
    }

    private String resolveStorageStateJson(Integer projectId, Integer authSceneId, Integer environmentId, String storageStatePath) {
        if (storageStatePath != null && !storageStatePath.isBlank()) {
            try {
                java.nio.file.Path p = java.nio.file.Paths.get(storageStatePath.trim());
                if (java.nio.file.Files.isRegularFile(p)) {
                    String content = java.nio.file.Files.readString(p, java.nio.charset.StandardCharsets.UTF_8);
                    if (!content.isBlank()) return content;
                }
            } catch (Exception e) {
                log.warn("读取浏览器探索 storageState 文件失败 path={}: {}", storageStatePath, e.getMessage());
            }
        }
        if (authSceneId != null) {
            return authStateProvider.buildStorageState(projectId, authSceneId, environmentId);
        }
        return null;
    }

    private Integer persistStepsToScene(Integer projectId, Integer environmentId, List<RecordStepDraftVO> submitted,
                                        String name, String description, Integer parentId, Integer sceneId,
                                        Boolean syncElementsToLibrary, Integer elementParentId, String batchId,
                                        SceneSetting sceneSetting) {
        List<RecordStepDraftVO> persistSteps = new ArrayList<>();
        for (RecordStepDraftVO item : submitted) {
            RecordStepDraftVO copy = new RecordStepDraftVO();
            copy.setStepType(item.getStepType());
            copy.setStepName(item.getStepName());
            Map<String, Object> detail = GSON.fromJson(GSON.toJson(item.getStepDetail()),
                    new TypeToken<Map<String, Object>>() {}.getType());
            copy.setStepDetail(detail);
            persistSteps.add(copy);
        }

        RecordSaveDTO dto = new RecordSaveDTO();
        dto.setProjectId(String.valueOf(projectId));
        dto.setName(name);
        dto.setParentId(parentId != null ? parentId : 0);
        dto.setDescription(description);
        dto.setSceneId(sceneId);
        dto.setSteps(persistSteps);
        dto.setBatchId(batchId);
        dto.setSyncElementsToLibrary(syncElementsToLibrary == null ? Boolean.TRUE : syncElementsToLibrary);
        dto.setElementParentId(elementParentId);

        Integer savedSceneId = recordService.save(dto);

        if ((environmentId != null || sceneSetting != null) && savedSceneId != null) {
            try {
                Scene savedScene = sceneMapper.selectById(savedSceneId);
                if (savedScene != null && String.valueOf(projectId).equals(savedScene.getProjectId())) {
                    SceneSetting ss = savedScene.getSceneSetting() == null || savedScene.getSceneSetting().isBlank()
                            ? new SceneSetting()
                            : GSON.fromJson(savedScene.getSceneSetting(), SceneSetting.class);
                    if (ss.getApiSceneConfig() == null) ss.setApiSceneConfig(new ApiSceneConfig());
                    if (sceneSetting != null) {
                        if (sceneSetting.getSceneBrowserConfig() != null) {
                            ss.setSceneBrowserConfig(GSON.fromJson(GSON.toJson(sceneSetting.getSceneBrowserConfig()),
                                    com.mokatest.platform.demos.domain.ui.SceneBrowserConfig.class));
                        }
                        if (sceneSetting.getSetting() != null) {
                            ss.setSetting(GSON.fromJson(GSON.toJson(sceneSetting.getSetting()),
                                    com.mokatest.platform.demos.domain.ui.Setting.class));
                        }
                        if (sceneSetting.getApiSceneConfig() != null
                                && sceneSetting.getApiSceneConfig().getEnvironmentId() != null) {
                            ss.getApiSceneConfig().setEnvironmentId(sceneSetting.getApiSceneConfig().getEnvironmentId());
                        }
                    }
                    if (environmentId != null && (sceneSetting == null || sceneSetting.getApiSceneConfig() == null
                            || sceneSetting.getApiSceneConfig().getEnvironmentId() == null)) {
                        ss.getApiSceneConfig().setEnvironmentId(environmentId);
                    }
                    savedScene.setSceneSetting(GSON.toJson(ss));
                    sceneMapper.updateById(savedScene);
                }
            } catch (Exception e) {
                log.warn("场景保存后回写场景配置失败 sceneId={}: {}", savedSceneId, e.getMessage());
            }
        }
        return savedSceneId;
    }

    private void acquireTaskOperation(TaskState s) {
        if (!s.operationInProgress.compareAndSet(false, true)) {
            throw new BusinessException("当前任务正在回放或保存中，请勿重复提交");
        }
        if ("RUNNING".equals(s.status) || "QUEUED".equals(s.status)) {
            s.operationInProgress.set(false);
            throw new BusinessException("探索仍在进行中，请稍后再试");
        }
    }

    private TaskState requireOwnedTask(String taskId) {
        TaskState s = tasks.get(taskId);
        Integer ctxProjectId = ProjectContextHolder.getProjectId();
        if (s == null || ctxProjectId == null || !ctxProjectId.equals(s.projectId)) {
            throw new BusinessException("探索任务不存在或已过期，请重新发起");
        }
        return s;
    }

    private Integer requireProjectId() {
        Integer projectId = ProjectContextHolder.getProjectId();
        if (projectId == null) throw new BusinessException("缺少项目上下文（X-Project-Id）");
        return projectId;
    }

    private void cleanupExpired() {
        long now = System.currentTimeMillis();
        for (Map.Entry<String, TaskState> e : tasks.entrySet()) {
            TaskState s = e.getValue();
            if ("RUNNING".equals(s.status) || "QUEUED".equals(s.status)) continue;
            if (now - s.updatedAt > TASK_TTL_MS) tasks.remove(e.getKey(), s);
        }
    }

    private List<RecordStepDraftVO> toDraftVoList(List<DraftStep> draftSteps) {
        List<RecordStepDraftVO> out = new ArrayList<>();
        for (DraftStep d : draftSteps) {
            RecordStepDraftVO vo = new RecordStepDraftVO();
            vo.setStepType(d.stepType());
            vo.setStepName(d.stepName());
            vo.setStepDetail(d.stepDetail());
            out.add(vo);
        }
        return out;
    }

    private List<RecordStepDraftVO> normalizeSteps(List<RecordStepDraftVO> source) {
        List<RecordStepDraftVO> out = new ArrayList<>();
        for (RecordStepDraftVO item : source) {
            if (item == null || item.getStepType() == null || item.getStepType().isBlank()) continue;
            RecordStepDraftVO copy = new RecordStepDraftVO();
            copy.setStepType(item.getStepType());
            copy.setStepName(item.getStepName() != null ? item.getStepName() : item.getStepType());
            Map<String, Object> detail = item.getStepDetail() == null
                    ? new java.util.LinkedHashMap<>()
                    : GSON.fromJson(GSON.toJson(item.getStepDetail()),
                            new TypeToken<Map<String, Object>>() {}.getType());
            StepDetailSanitizer.normalizeElementFields(detail);
            detail.putIfAbsent("setting", BrowserExploreModels.defaultSetting());
            detail.putIfAbsent("stepType", item.getStepType());
            copy.setStepDetail(detail);
            out.add(copy);
        }
        return out;
    }

    private String fingerprint(List<RecordStepDraftVO> steps) {
        return GSON.toJson(normalizeSteps(steps));
    }

    private int countAsserts(List<RecordStepDraftVO> steps) {
        int n = 0;
        for (RecordStepDraftVO s : steps) if ("ASSERT".equals(s.getStepType())) n++;
        return n;
    }

    @SuppressWarnings("unchecked")
    private String summarizeFailure(Map<String, Object> report) {
        List<Map<String, Object>> rounds = (List<Map<String, Object>>) report.get("rounds");
        if (rounds != null && !rounds.isEmpty()) {
            Map<String, Object> last = rounds.get(rounds.size() - 1);
            Object step = last.get("failedStepName");
            Object msg = last.get("errorMessage");
            return (step != null ? "[" + step + "] " : "") + (msg != null ? msg : "");
        }
        return "未知失败原因";
    }

    private Map<String, Object> toView(TaskState s) {
        synchronized (s) {
            return BrowserExploreModels.mapOf(
                    "taskId", s.taskId,
                    "status", s.status,
                    "stage", s.stage,
                    "goal", s.goal,
                    "startUrl", s.startUrl,
                    "environmentId", s.environmentId,
                    "authSceneId", s.authSceneId,
                    "modelRounds", s.modelRounds,
                    "durationMs", s.durationMs,
                    "inputTokens", s.inputTokens,
                    "outputTokens", s.outputTokens,
                    "verifiedAssertions", s.verifiedAssertions,
                    "mcpStatus", s.mcpStatus,
                    "mcpMessage", s.mcpMessage,
                    "steps", s.steps,
                    "javaReplayReport", s.javaReplayReport,
                    "replayReport", s.javaReplayReport,
                    "errorMessage", s.errorMessage,
                    "savedSceneId", s.savedSceneId,
                    "version", s.version);
        }
    }

    private static String abbreviate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }

    private static class TaskState {
        volatile String taskId;
        volatile Integer projectId;
        volatile int userId;
        volatile String goal;
        volatile String startUrl;
        volatile Integer environmentId;
        volatile Integer authSceneId;
        volatile Integer parentId;
        volatile long createdAt;
        volatile long updatedAt;
        volatile String status;
        volatile String stage;
        volatile String errorMessage;
        volatile int modelRounds;
        volatile long durationMs;
        volatile long inputTokens;
        volatile long outputTokens;
        volatile int verifiedAssertions;
        volatile String mcpStatus;
        volatile String mcpMessage;
        volatile List<RecordStepDraftVO> steps = new ArrayList<>();
        volatile Map<String, Object> javaReplayReport;
        volatile SceneSetting sceneSetting;

        volatile String storageStateJson;
        volatile String verifiedFingerprint = "";
        volatile String savedFingerprint = "";
        volatile Integer savedSceneId;
        volatile long version = 1L;
        final java.util.concurrent.atomic.AtomicBoolean operationInProgress = new java.util.concurrent.atomic.AtomicBoolean(false);
        volatile boolean cancelRequested;
    }

    @Data
    public static class StartRequest {
        private String goal;
        private String startUrl;
        private Integer environmentId;
        private Integer authSceneId;
        private Integer parentId;
    }

    @Data
    public static class ReplayRequest {
        private List<RecordStepDraftVO> steps;
        private String liveToken;
        private List<Integer> stepLocalIds;
        private SceneSetting sceneSetting;
    }

    @Data
    public static class SaveRequest {
        private String name;
        private String description;
        private Integer parentId;
        private Integer sceneId;
        private Boolean syncElementsToLibrary;
        private Integer elementParentId;
        private List<RecordStepDraftVO> steps;
        private Boolean skipVerify;
        private SceneSetting sceneSetting;
    }

    @Data
    public static class ValidateDraftRequest {
        private List<RecordStepDraftVO> steps;
        private Integer environmentId;
        private Integer authSceneId;
        private String storageStatePath;
        private String liveToken;
        private List<Integer> stepLocalIds;
        private SceneSetting sceneSetting;
    }

    @Data
    public static class SaveDraftDirectRequest {
        private String name;
        private String description;
        private Integer parentId;
        private Integer sceneId;
        private Boolean syncElementsToLibrary;
        private Integer elementParentId;
        private List<RecordStepDraftVO> steps;
        private Boolean skipVerify;
        private String batchId;
        private Integer environmentId;
        private Integer authSceneId;
        private String storageStatePath;
        private SceneSetting sceneSetting;
    }
}
