package com.mokatest.platform.demos.qa.ai.tool;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.mokatest.platform.demos.ai.browser.AuthStateProvider;
import com.mokatest.platform.demos.ai.config.ModelManager;
import com.mokatest.platform.demos.service.ProjectPermissionChecker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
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
}
