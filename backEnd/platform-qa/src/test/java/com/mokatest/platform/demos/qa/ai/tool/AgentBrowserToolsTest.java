package com.mokatest.platform.demos.qa.ai.tool;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.mokatest.platform.demos.ai.browser.AuthStateProvider;
import com.mokatest.platform.demos.ai.browser.BrowserExploreModels;
import com.mokatest.platform.demos.ai.browser.BrowserMcpExploreService;
import com.mokatest.platform.demos.ai.browser.JavaDraftReplayVerifier;
import com.mokatest.platform.demos.ai.config.ModelManager;
import com.mokatest.platform.demos.service.ProjectPermissionChecker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.when;

class AgentBrowserToolsTest {

    private ModelManager modelManager;
    private ProjectPermissionChecker permissionChecker;
    private AuthStateProvider authStateProvider;
    private AgentBrowserTools tools;

    @BeforeEach
    void setUp() {
        modelManager = mock(ModelManager.class);
        permissionChecker = mock(ProjectPermissionChecker.class);
        authStateProvider = mock(AuthStateProvider.class);
        tools = new AgentBrowserTools(modelManager, permissionChecker, authStateProvider);
    }

    private ToolCallback toolCallback() {
        for (ToolCallback cb : tools.getToolCallbacks()) {
            if (AgentBrowserTools.TOOL_NAME.equals(cb.getToolDefinition().name())) return cb;
        }
        throw new AssertionError("run_browser_exploration 工具未注册");
    }

    @Test
    void toolSchemaIncludesOptionalEnvironmentAndAuthParams() {
        ToolDefinition def = toolCallback().getToolDefinition();
        JSONObject schema = JSON.parseObject(def.inputSchema());
        JSONObject props = schema.getJSONObject("properties");
        List<String> required = schema.getJSONArray("required").toJavaList(String.class);

        assertThat(props.keySet()).contains("goal", "startUrl", "storageStatePath", "environmentId", "authSceneId");
        assertThat(def.inputSchema()).doesNotContain("toolContext");
        assertThat(required).contains("goal", "startUrl")
                .doesNotContain("storageStatePath", "environmentId", "authSceneId");
    }

    @Test
    void returnsErrorJsonWhenAuthSceneFails() {
        when(permissionChecker.hasPermissionByProjectId(eq(1), org.mockito.ArgumentMatchers.anyString())).thenReturn(true);
        when(authStateProvider.buildStorageState(eq(1), eq(99), isNull()))
                .thenThrow(new RuntimeException("登录按钮元素未找到"));

        String result = toolCallback().call(
                JSON.toJSONString(Map.of("goal", "打开客户列表", "startUrl", "https://example.com", "authSceneId", 99)),
                new ToolContext(Map.of(AgentToolContext.KEY, new AgentToolContext(1, "7"))));

        JSONObject json = JSON.parseObject(result);
        assertThat(json.getString("error"))
                .contains("执行登录认证场景获取登录态失败")
                .contains("authSceneId=99")
                .contains("登录按钮元素未找到");
    }

    @Test
    void workbenchCardStatusIsGatedByJavaEngineReplayNotMcpInnerReplay() {
        when(permissionChecker.hasPermissionByProjectId(anyInt(), any())).thenReturn(true);
        when(modelManager.getChatModel(anyInt())).thenReturn(mock(org.springframework.ai.openai.OpenAiChatModel.class));
        JavaDraftReplayVerifier javaVerifier = mock(JavaDraftReplayVerifier.class);
        tools.setJavaDraftReplayVerifier(javaVerifier);

        Map<String, Object> assertDetail = Map.of("stepType", "ASSERT", "assertType", "TEXT_EXIST", "assertText", "成功");
        List<BrowserExploreModels.DraftStep> draftSteps = List.of(
                new BrowserExploreModels.DraftStep("OPEN_PAGE", "打开页面",
                        Map.of("stepType", "OPEN_PAGE", "url", "https://example.com"), "browser_navigate", Map.of("url", "https://example.com")),
                new BrowserExploreModels.DraftStep("ASSERT", "断言文本", assertDetail, "browser_verify_text_visible", Map.of("text", "成功")));
        BrowserExploreModels.ReplayReport mcpPass = new BrowserExploreModels.ReplayReport(true,
                List.of(new BrowserExploreModels.ReplayRound(1, true, 2, 1000, null, null)), 1000);
        BrowserExploreModels.ExploreResult mcpSaidVerified = new BrowserExploreModels.ExploreResult(
                "VERIFIED", "目标", "总结", 1, 3, 5000, 10, 10, draftSteps, List.of(), mcpPass, "MCP 内层回放通过");

        try (MockedConstruction<BrowserMcpExploreService> mocked = mockConstruction(BrowserMcpExploreService.class,
                (m, ctx) -> {
                    when(m.withExecutionOptions(anyLong(), any(), any())).thenReturn(m);
                    when(m.explore(any())).thenReturn(mcpSaidVerified);
                })) {
            Map<String, Object> failedJava = Map.of("passed", false, "requiredRounds", 1, "passedRounds", 0,
                    "rounds", List.of(Map.of("round", 1, "passed", false, "completedSteps", 1,
                            "failedStepName", "断言文本", "errorMessage", "文本未出现\n\tat Playwright.java:1")));
            when(javaVerifier.verify(any(), any(), any(), any(), anyInt(), any(), eq(1), any(), any()))
                    .thenReturn(failedJava)
                    .thenReturn(Map.of("passed", true, "requiredRounds", 1, "passedRounds", 1,
                            "rounds", List.of(Map.of("round", 1, "passed", true, "completedSteps", 2))));

            String failJson = tools.runBrowserExploration("目标", "https://example.com", null, null, null,
                    new ToolContext(Map.of(AgentToolContext.KEY, new AgentToolContext(1, "user1"))));
            JSONObject failCard = JSON.parseObject(failJson);
            assertThat(failCard.getString("status")).isEqualTo("REPLAY_FAILED");
            assertThat(failCard.getString("mcpStatus")).isEqualTo("VERIFIED");
            assertThat(failCard.getJSONObject("replayReport").getBooleanValue("passed")).isFalse();
            assertThat(failCard.getString("message")).contains("平台 Java 引擎回放未通过").contains("断言文本");

            String passJson = tools.runBrowserExploration("目标", "https://example.com", null, null, null,
                    new ToolContext(Map.of(AgentToolContext.KEY, new AgentToolContext(1, "user1"))));
            JSONObject passCard = JSON.parseObject(passJson);
            assertThat(passCard.getString("status")).isEqualTo("VERIFIED");
            assertThat(passCard.getJSONObject("replayReport").getBooleanValue("passed")).isTrue();
            assertThat(passCard.getString("message")).contains("平台 Java 引擎回放验证通过");
        }
    }
}
