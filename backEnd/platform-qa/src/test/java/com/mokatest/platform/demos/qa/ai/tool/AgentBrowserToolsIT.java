package com.mokatest.platform.demos.qa.ai.tool;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.mokatest.platform.demos.ai.browser.AuthStateProvider;
import com.mokatest.platform.demos.ai.config.ModelManager;
import com.mokatest.platform.demos.ai.domain.AiConfig;
import com.mokatest.platform.demos.service.ProjectPermissionChecker;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@EnabledIfSystemProperty(named = "moka.browser.bridge.it.enabled", matches = "true")
class AgentBrowserToolsIT {

    @Test
    void workbenchBridgeEmitsLiveInnerStepsAndReturnsCardJson() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newFixedThreadPool(2));
        String html = """
                <!doctype html><html lang="zh-CN"><head><meta charset="utf-8"><title>工单提交演示</title></head>
                <body><h1>工单提交</h1>
                <label for="who">申请人</label><input id="who" placeholder="请输入申请人"/>
                <button id="submitBtn">提交工单</button>
                <script>
                document.getElementById('submitBtn').onclick = function(){
                  var v = document.getElementById('who').value;
                  if (!v) return;
                  setTimeout(function(){
                    var d = document.createElement('div'); d.textContent = '工单提交成功：' + v;
                    document.body.appendChild(d);
                    history.replaceState(null, '', '/?submitted=1');
                  }, 300);
                };
                </script></body></html>
                """;
        server.createContext("/", exchange -> {
            byte[] b = html.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(200, b.length);
            exchange.getResponseBody().write(b);
            exchange.close();
        });
        server.start();
        int port = server.getAddress().getPort();

        try {
            ProjectPermissionChecker checker = mock(ProjectPermissionChecker.class);
            when(checker.hasPermissionByProjectId(anyInt(), anyString())).thenReturn(true);
            AgentBrowserTools tools = new AgentBrowserTools(mock(ModelManager.class), checker, mock(AuthStateProvider.class));
            tools.setMcpBaseUrl(System.getProperty("moka.mcp.url", "http://127.0.0.1:18931"));
            ModelManager builder = new ModelManager(null);
            ChatModel model = builder.buildChatModel(loadDbModelConfig(1));
            tools.setModelResolver(pid -> model);

            ToolCallback cb = null;
            for (ToolCallback c : tools.getToolCallbacks()) {
                if (AgentBrowserTools.TOOL_NAME.equals(c.getToolDefinition().name())) cb = c;
            }
            assertNotNull(cb, "run_browser_exploration 工具已注册");

            List<String> startedNames = new CopyOnWriteArrayList<>();
            List<String> finishedSummaries = new CopyOnWriteArrayList<>();
            AgentBrowserTools.WorkbenchProgressBridge bridge = new AgentBrowserTools.WorkbenchProgressBridge() {
                @Override
                public void onInnerStart(String callId, String toolName, Map<String, Object> input) {
                    startedNames.add(callId + ":" + toolName);
                }
                @Override
                public void onInnerFinish(String callId, String toolName, Map<String, Object> input,
                                          boolean error, String summary, long durationMs) {
                    finishedSummaries.add(toolName + " -> " + summary);
                }
                @Override
                public boolean isCancelled() { return false; }
            };

            Map<String, Object> toolCtx = Map.of(
                    AgentToolContext.KEY, new AgentToolContext(1, "7"),
                    AgentBrowserTools.WORKBENCH_BRIDGE_KEY, bridge);
            String result = cb.call(JSON.toJSONString(Map.of(
                    "goal", "在申请人输入框填写“张三”，点击“提交工单”按钮，然后用 verify_text 验证页面出现“工单提交成功”文字，再调用 finish_exploration。",
                    "startUrl", "http://127.0.0.1:" + port + "/"
            )), new ToolContext(toolCtx));

            JSONObject json = JSON.parseObject(result);
            assertFalse(json.containsKey("error"), "工具不应返回 error: " + result);
            assertTrue(json.getString("key").startsWith("browser_"), json.getString("key"));
            assertEquals("VERIFIED", json.getString("status"), "真实模型桥接结果应为 VERIFIED: " + result);
            assertTrue(json.getJSONArray("steps").size() >= 4);
            for (int i = 0; i < json.getJSONArray("steps").size(); i++) {
                JSONObject st = json.getJSONArray("steps").getJSONObject(i);
                assertFalse(st.isEmpty(), "第 " + i + " 步不能是空对象 {}（fastjson 序列化 record 会导致此问题）");
                assertNotNull(st.getString("stepType"), "stepType 不能为空: " + st);
                assertNotNull(st.getString("stepName"), "stepName 不能为空");
                assertNotNull(st.getJSONObject("stepDetail"), "stepDetail 不能为空");
            }
            assertNotNull(json.getJSONObject("replayReport"), "replayReport 不能为 null");
            assertEquals(2, json.getJSONObject("replayReport").getJSONArray("rounds").size(), "replayReport.rounds 应有 2 轮结果");
            assertFalse(startedNames.isEmpty(), "桥接应收到内层实时开始事件");
            assertEquals(startedNames.size(), finishedSummaries.size(), "每个内层开始都应有对应完成回调");
            assertTrue(startedNames.stream().anyMatch(n -> n.contains("ui_click_element") || n.contains("ui_verify_text")),
                    "内层事件应包含点击或断言步骤: " + startedNames);

            System.out.println("[BRIDGE-IT] VERIFIED steps=" + json.getJSONArray("steps").size()
                    + " innerEvents=" + startedNames.size() + " resultChars=" + result.length());
            for (String line : finishedSummaries) System.out.println("  [inner] " + line);
        } finally {
            server.stop(0);
        }
    }

    private AiConfig loadDbModelConfig(int projectId) throws Exception {
        String dbUrl = System.getProperty("moka.db.url", "jdbc:postgresql://localhost:5432/mokatest");
        String user = System.getProperty("moka.db.user", "postgres");
        String pass = System.getProperty("moka.db.password", "abc123");
        String sql = "SELECT * FROM ai_config WHERE project_id=? AND config_type='CHAT' AND is_default=1 ORDER BY id LIMIT 1";
        try (Connection conn = DriverManager.getConnection(dbUrl, user, pass);
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, projectId);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next(), "数据库无默认 CHAT 模型配置");
                AiConfig c = new AiConfig();
                c.setId(rs.getLong("id"));
                c.setProjectId(rs.getInt("project_id"));
                c.setConfigType(rs.getString("config_type"));
                c.setBaseUrl(rs.getString("base_url"));
                c.setApiKey(rs.getString("api_key"));
                c.setModelName(rs.getString("model_name"));
                c.setThinkingMode(rs.getString("thinking_mode"));
                return c;
            }
        }
    }
}
