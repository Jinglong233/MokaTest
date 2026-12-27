package com.mokatest.platform.demos.ai.browser;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mokatest.platform.demos.api.domain.Environment;
import com.mokatest.platform.demos.api.domain.requestModel.ApiSceneConfig;
import com.mokatest.platform.demos.api.service.SceneEnvironmentSupport;
import com.mokatest.platform.demos.debug.PlaywrightDraftReplaySession;
import com.mokatest.platform.demos.domain.ui.SceneSetting;
import com.mokatest.platform.demos.domain.ui.TestStep;
import com.mokatest.platform.demos.domain.ui.dto.record.RecordStepDraftVO;
import com.mokatest.platform.demos.exception.BusinessException;
import com.mokatest.platform.demos.step.stepbuild.StepBuilderFactory;
import com.mokatest.platform.demos.step.Node.StepTreeNode;
import com.mokatest.platform.demos.storage.FileStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.mokatest.platform.demos.ai.browser.BrowserExploreModels.mapOf;

/**
 * 使用平台自身 StepBuilderFactory + Java Playwright 引擎对内存草稿做干净回放验证。
 */
@Component
@RequiredArgsConstructor
public class JavaDraftReplayVerifier {

    private static final Gson GSON = new Gson();

    private final StepBuilderFactory stepBuilderFactory;
    private final SceneEnvironmentSupport sceneEnvironmentSupport;
    private final FileStorageService fileStorageService;

    public Map<String, Object> verify(List<RecordStepDraftVO> draftSteps,
                                      Map<String, String> runtimeSecrets,
                                      Integer environmentId,
                                      String storageStateJson,
                                      Integer projectId,
                                      String taskId,
                                      int rounds) {
        return verify(draftSteps, runtimeSecrets, environmentId, storageStateJson, projectId, taskId, rounds, null, null);
    }

    public Map<String, Object> verify(List<RecordStepDraftVO> draftSteps,
                                      Map<String, String> runtimeSecrets,
                                      Integer environmentId,
                                      String storageStateJson,
                                      Integer projectId,
                                      String taskId,
                                      int rounds,
                                      String liveToken,
                                      List<Integer> stepLocalIds) {
        long totalStart = System.currentTimeMillis();
        List<Map<String, Object>> roundResults = new ArrayList<>();
        int required = Math.max(1, rounds);
        int passedCount = 0;
        boolean allPassed = true;
        boolean hasLive = liveToken != null && !liveToken.isBlank();
        if (hasLive) DraftLiveProgressStore.start(liveToken);

        try {
        SceneSetting sceneSetting = new SceneSetting();
        sceneSetting.getSceneBrowserConfig().setWindowSize("1440x900");
        if (environmentId != null) {
            ApiSceneConfig apiConfig = new ApiSceneConfig();
            apiConfig.setEnvironmentId(environmentId);
            sceneSetting.setApiSceneConfig(apiConfig);
        }
        Environment env = sceneEnvironmentSupport.resolveSceneEnvironment(sceneSetting);
        Map<String, Object> baseVars = new HashMap<>();
        sceneEnvironmentSupport.injectEnvironmentVariables(baseVars, env, String.valueOf(projectId));

        for (int r = 1; r <= required; r++) {
            if (hasLive) DraftLiveProgressStore.start(liveToken);
            List<StepTreeNode> nodes = buildNodes(draftSteps, runtimeSecrets, projectId, stepLocalIds);
            PlaywrightDraftReplaySession session = new PlaywrightDraftReplaySession(
                    sceneSetting, storageStateJson, baseVars, nodes, fileStorageService,
                    "browser-ai/" + projectId + "/" + taskId + "/replay-" + System.currentTimeMillis() + "-r" + r + "/trace.zip")
                    .withLiveToken(liveToken);
            session.executeTest();

            Map<String, Object> item = mapOf(
                    "round", r,
                    "passed", session.isPassed(),
                    "completedSteps", session.getCompletedSteps(),
                    "durationMs", session.getDurationMs(),
                    "failedStepName", session.getFailedStepName(),
                    "errorMessage", session.getFailureMessage() == null ? "" : session.getFailureMessage(),
                    "traceFileId", session.getTraceFileId());
            roundResults.add(item);
            if (session.isPassed()) {
                passedCount++;
            } else {
                allPassed = false;
                break;
            }
        }

        boolean finalPassed = allPassed && passedCount == required;
        if (hasLive) DraftLiveProgressStore.finish(liveToken, finalPassed);
        return mapOf(
                "passed", finalPassed,
                "requiredRounds", required,
                "passedRounds", passedCount,
                "rounds", roundResults,
                "totalDurationMs", System.currentTimeMillis() - totalStart);
        } catch (RuntimeException e) {
            if (hasLive) DraftLiveProgressStore.finish(liveToken, false);
            throw e;
        }
    }

    private List<StepTreeNode> buildNodes(List<RecordStepDraftVO> draftSteps,
                                          Map<String, String> runtimeSecrets, Integer projectId,
                                          List<Integer> stepLocalIds) {
        List<StepTreeNode> nodes = new ArrayList<>();
        for (int i = 0; i < draftSteps.size(); i++) {
            RecordStepDraftVO src = draftSteps.get(i);
            Map<String, Object> detailCopy = src.getStepDetail() == null
                    ? new HashMap<>()
                    : GSON.fromJson(GSON.toJson(src.getStepDetail()), new TypeToken<Map<String, Object>>() {}.getType());
            StepDetailSanitizer.normalizeElementFields(detailCopy);
            resolveSecretsInMap(detailCopy, runtimeSecrets);
            detailCopy.putIfAbsent("stepType", src.getStepType());
            detailCopy.putIfAbsent("setting", BrowserExploreModels.defaultSetting());

            TestStep ts = new TestStep();
            Integer localId = stepLocalIds != null && i < stepLocalIds.size() ? stepLocalIds.get(i) : null;
            ts.setId(localId != null ? localId : -(i + 1));
            ts.setParentId(0);
            ts.setScenarioId("0");
            ts.setOrderIndex(i + 1);
            ts.setStepType(src.getStepType());
            ts.setStepName(src.getStepName());
            ts.setIsDisable(0);
            ts.setProjectId(String.valueOf(projectId));
            ts.setStepDetail(GSON.toJson(detailCopy));

            StepTreeNode node = new StepTreeNode(ts);
            try {
                node.setExecutableStep(stepBuilderFactory.build(src.getStepType(), ts));
            } catch (Exception e) {
                String msg = e.getMessage();
                if (msg != null && msg.contains("Expected BEGIN_OBJECT") && msg.contains("path $.element")) {
                    throw new BusinessException(
                            "第 " + (i + 1) + " 步「" + src.getStepName() + "」的元素定位参数格式错误（element 需为对象而非文本），请重新编辑该步骤的元素定位");
                }
                throw new BusinessException(
                        "第 " + (i + 1) + " 步「" + src.getStepName() + "」步骤参数解析失败：" + msg);
            }
            nodes.add(node);
        }
        return nodes;
    }

    @SuppressWarnings("unchecked")
    private void resolveSecretsInMap(Map<String, Object> map, Map<String, String> secrets) {
        if (map == null || secrets == null || secrets.isEmpty()) return;
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            Object v = entry.getValue();
            if (v instanceof String s) {
                String resolved = s;
                for (Map.Entry<String, String> sec : secrets.entrySet()) {
                    if (sec.getValue() != null) {
                        resolved = resolved.replace("${" + sec.getKey() + "}", sec.getValue());
                    }
                }
                entry.setValue(resolved);
            } else if (v instanceof Map<?, ?>) {
                resolveSecretsInMap((Map<String, Object>) v, secrets);
            } else if (v instanceof List<?> list) {
                for (Object item : list) {
                    if (item instanceof Map<?, ?>) resolveSecretsInMap((Map<String, Object>) item, secrets);
                }
            }
        }
    }
}
