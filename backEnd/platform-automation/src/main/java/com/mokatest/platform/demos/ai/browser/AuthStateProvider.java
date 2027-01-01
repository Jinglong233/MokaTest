package com.mokatest.platform.demos.ai.browser;

import com.google.gson.Gson;
import com.mokatest.platform.demos.api.domain.Environment;
import com.mokatest.platform.demos.api.mapper.EnvironmentMapper;
import com.mokatest.platform.demos.api.service.SceneEnvironmentSupport;
import com.mokatest.platform.demos.debug.PlaywrightPlanSession;
import com.mokatest.platform.demos.domain.ui.Scene;
import com.mokatest.platform.demos.domain.ui.SceneSetting;
import com.mokatest.platform.demos.domain.ui.uiEnum.DebuggerState;
import com.mokatest.platform.demos.exception.BusinessException;
import com.mokatest.platform.demos.mapper.SceneMapper;
import com.mokatest.platform.demos.step.Node.StepBuilder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 复用平台现有认证场景生成 storageState，供 AI 浏览器探索和 Java 回放加载登录态。
 */
@Component
@RequiredArgsConstructor
public class AuthStateProvider {

    private static final Gson GSON = new Gson();

    private final SceneMapper sceneMapper;
    private final StepBuilder stepBuilder;
    private final SceneEnvironmentSupport sceneEnvironmentSupport;
    private final EnvironmentMapper environmentMapper;

    public String buildStorageState(Integer projectId, Integer authSceneId, Integer overrideEnvironmentId) {
        if (projectId == null || authSceneId == null) {
            return null;
        }
        Scene scene = sceneMapper.selectById(authSceneId);
        if (scene == null || !String.valueOf(projectId).equals(scene.getProjectId())
                || (scene.getIsDeleted() != null && scene.getIsDeleted() == 1)
                || "FOLDER".equals(String.valueOf(scene.getSceneType()))) {
            throw new BusinessException("认证场景不存在或不属于当前项目");
        }

        SceneSetting sceneSetting = scene.getSceneSetting() == null || scene.getSceneSetting().isBlank()
                ? new SceneSetting()
                : GSON.fromJson(scene.getSceneSetting(), SceneSetting.class);
        SceneSetting defaults = new SceneSetting();
        if (sceneSetting == null) sceneSetting = defaults;
        if (sceneSetting.getSceneBrowserConfig() == null) sceneSetting.setSceneBrowserConfig(defaults.getSceneBrowserConfig());
        if (sceneSetting.getSetting() == null) sceneSetting.setSetting(defaults.getSetting());

        Environment env = overrideEnvironmentId != null
                ? environmentMapper.selectById(overrideEnvironmentId)
                : sceneEnvironmentSupport.resolveSceneEnvironment(sceneSetting);

        PlaywrightPlanSession session = new PlaywrightPlanSession();
        session.setScenarioId(authSceneId);
        session.setSceneName(scene.getName());
        session.setSceneSetting(sceneSetting);
        session.setSceneEnvironment(env);
        session.setAuthStep(stepBuilder.buildScenarioSteps(authSceneId));
        sceneEnvironmentSupport.injectEnvironmentVariables(session.getVariables(), env, String.valueOf(projectId));

        session.startAuthExecute();
        String storageState = session.getAuthContext();
        if (session.getState() == DebuggerState.FAILED || storageState == null || storageState.isBlank()) {
            throw new BusinessException("认证场景执行失败，未获取到登录态，请先确认该认证场景本身可正常执行");
        }
        return storageState;
    }
}
