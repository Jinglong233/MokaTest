package com.mokatest.platform.demos.ai.browser;

import com.mokatest.platform.demos.domain.ui.SceneSetting;
import com.mokatest.platform.demos.domain.ui.uiEnum.BrowserRunningType;
import com.mokatest.platform.demos.domain.ui.uiEnum.BrowserType;
import com.mokatest.platform.demos.domain.ui.uiEnum.StepErrorHandleStrategy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JavaDraftReplayConfigTest {

    @Test
    void selectedSceneSettingOverridesBrowserTimeoutStrategyAndEnvironment() {
        SceneSetting override = new SceneSetting();
        override.getSceneBrowserConfig().setBrowserType(BrowserType.FIREFOX);
        override.getSceneBrowserConfig().setRunningType(BrowserRunningType.NORMAL);
        override.getSceneBrowserConfig().setWindowSize("1280x720");
        override.getSetting().setTimeout(30);
        override.getSetting().setPreExecuteWaitingTime(2);
        override.getSetting().setWaitingTimeAfterExecution(1);
        override.getSetting().setErrorHandlingStrategy(StepErrorHandleStrategy.IGNORE);
        override.setApiSceneConfig(new com.mokatest.platform.demos.api.domain.requestModel.ApiSceneConfig());
        override.getApiSceneConfig().setEnvironmentId(77);

        SceneSetting resolved = JavaDraftReplayVerifier.buildReplaySceneSetting(override, 12, new SceneSetting());
        assertEquals("FIREFOX", String.valueOf(resolved.getSceneBrowserConfig().getBrowserType()));
        assertEquals("NORMAL", String.valueOf(resolved.getSceneBrowserConfig().getRunningType()));
        assertEquals("1280x720", resolved.getSceneBrowserConfig().getWindowSize(), "用户自定义窗口尺寸不被默认 1440x900 覆盖");
        assertEquals(Integer.valueOf(30), resolved.getSetting().getTimeout());
        assertEquals(Integer.valueOf(2), resolved.getSetting().getPreExecuteWaitingTime());
        assertEquals(StepErrorHandleStrategy.IGNORE, resolved.getSetting().getErrorHandlingStrategy());
        assertEquals(Integer.valueOf(77), resolved.getApiSceneConfig().getEnvironmentId(),
                "场景配置里选的环境优先于入参 environmentId");

        assertNotSame(override.getSceneBrowserConfig(), resolved.getSceneBrowserConfig(), "深拷贝不修改调用方对象");
    }

    @Test
    void nullOverrideFallsBackToDefaultReplayConfigAndParamEnvironment() {
        SceneSetting resolved = JavaDraftReplayVerifier.buildReplaySceneSetting(null, 9, new SceneSetting());
        assertEquals("1440x900", resolved.getSceneBrowserConfig().getWindowSize(), "未选配置时保持原有 1440x900 回放默认值");
        assertEquals(Integer.valueOf(9), resolved.getApiSceneConfig().getEnvironmentId());
        assertEquals("HEADLESS", String.valueOf(resolved.getSceneBrowserConfig().getRunningType()));
    }
}
