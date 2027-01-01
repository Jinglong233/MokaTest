package com.mokatest.platform.demos.ai.browser;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mokatest.platform.demos.ai.config.ModelManager;
import com.mokatest.platform.demos.ai.domain.AiConfig;
import com.mokatest.platform.demos.ai.browser.BrowserExploreModels.ExploreRequest;
import com.mokatest.platform.demos.ai.browser.BrowserExploreModels.ExploreResult;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(named = "moka.mcp.it.enabled", matches = "true")
class BrowserMcpExploreServiceIT {

    private static final Gson PRETTY_GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final String SECRET_PASSWORD = "SecretPwd#123";

    @Test
    void scriptedModelShouldProduceVerifiedDraftWithSecretMaskedAndGuardrails() throws Exception {
        HttpServer server = startDemoApp();
        int port = server.getAddress().getPort();
        String mcpUrl = System.getProperty("moka.mcp.url", "http://127.0.0.1:18931");
        try {
            List<AssistantMessage.ToolCall> script = List.of(
                    tc("t1", "finish_exploration", Map.of("summary", "尝试未验证提前结束")),
                    tc("t2", "click_element", Map.of("target", "#not-exist-btn", "elementName", "不存在的按钮")),
                    tc("t3", "click_element", Map.of("target", "#openCreate", "elementName", "新建客户按钮")),
                    tc("t4", "finish_exploration", Map.of("summary", "动作后未验证又尝试结束")),
                    tc("t5", "verify_text", Map.of("expectedText", "这段文字根本不存在XYZ")),
                    tc("t6", "fill_input", Map.of("target", "#custName", "value", "自动化客户01", "elementName", "客户姓名输入框")),
                    tc("t7", "fill_input", Map.of("target", "#custPwd", "value", SECRET_PASSWORD, "elementName", "登录密码输入框", "password", true, "variableName", "custPwd")),
                    tc("t8", "select_option", Map.of("target", "#level", "optionValue", "VIP", "elementName", "客户等级下拉框")),
                    tc("t9", "click_element", Map.of("target", "#submitCust", "elementName", "保存客户按钮")),
                    tc("t10", "verify_text", Map.of("expectedText", "客户创建成功")),
                    tc("t11", "verify_url", Map.of("urlFragment", "created=1")),
                    tc("t12", "finish_exploration", Map.of("summary", "已创建客户并验证成功提示与 URL 参数"))
            );
            ChatModel scripted = new ScriptedChatModel(script);
            BrowserMcpExploreService service = new BrowserMcpExploreService(scripted, mcpUrl);

            ExploreResult result = service.explore(new ExploreRequest(
                    "打开新建客户弹窗，填写客户姓名、密码和 VIP 等级，保存后验证创建成功提示与 URL 参数。",
                    "http://127.0.0.1:" + port + "/app", null, 25, 2));

            writeResult("target/scripted-explore-result.json", result);
            assertEquals("VERIFIED", result.status(), "脚本化模型流程应完成且干净回放通过，详情见 JSON");
            assertEquals(1, result.verifiedAssertions() >= 2 ? 1 : 0);
            assertTrue(result.replayReport() != null && result.replayReport().passed());

            String stepsJson = PRETTY_GSON.toJson(result.steps());
            String journalJson = PRETTY_GSON.toJson(result.journal());
            assertFalse(stepsJson.contains(SECRET_PASSWORD), "草稿步骤不能包含明文密码");
            assertFalse(journalJson.contains(SECRET_PASSWORD), "Journal 不能包含明文密码");
            assertTrue(stepsJson.contains("${custPwd}"), "草稿应以变量形式记录密码");

            long assertCount = result.steps().stream().filter(s -> "ASSERT".equals(s.stepType())).count();
            assertTrue(assertCount >= 2, "应至少包含 2 条真实通过的断言步骤");
            assertEquals(1, result.steps().stream().filter(s -> s.stepName().contains("不存在的按钮")).count() == 0 ? 1 : 0,
                    "失败点击不应写入草稿");
        } finally {
            server.stop(0);
        }
    }

    @Test
    @EnabledIfSystemProperty(named = "moka.llm.real.enabled", matches = "true")
    void realDbConfiguredModelExploresAndReplays() throws Exception {
        HttpServer server = startDemoApp();
        int port = server.getAddress().getPort();
        String mcpUrl = System.getProperty("moka.mcp.url", "http://127.0.0.1:18931");
        try {
            ChatModel model = loadDbChatModel();
            BrowserMcpExploreService service = new BrowserMcpExploreService(model, mcpUrl);
            String defaultGoal = "在当前客户管理页面点击“新建客户”按钮打开弹窗；在客户姓名输入框填写一个测试客户名（例如 自动探索客户01）；"
                    + "在登录密码输入框填写密码 TestPass123（密码字段，调用 fill_input 时 password=true）；"
                    + "在客户等级下拉框选择 VIP；点击“保存客户”按钮。"
                    + "保存后等待提示出现，依次用 verify_text 验证出现“客户创建成功”、用 verify_url 验证 URL 包含 created=1；"
                    + "全部断言通过后调用 finish_exploration。";
            String goal = System.getProperty("moka.explore.goal", defaultGoal);
            String goalFile = System.getProperty("moka.explore.goalFile");
            if (goalFile != null && !goalFile.isBlank()) {
                goal = Files.readString(Path.of(goalFile), StandardCharsets.UTF_8).trim();
            }
            String startUrl = System.getProperty("moka.explore.url", "http://127.0.0.1:" + port + "/app");
            String storageState = System.getProperty("moka.storageState");

            long start = System.currentTimeMillis();
            ExploreResult result = service.explore(new ExploreRequest(goal, startUrl, storageState, 35, 2));
            Path out = Path.of(System.getProperty("moka.explore.out", "target/real-explore-result.json"));
            Files.createDirectories(out.getParent());
            Files.writeString(out, PRETTY_GSON.toJson(result), StandardCharsets.UTF_8);
            if (goal.equals(defaultGoal)) {
                assertFalse(Files.readString(out, StandardCharsets.UTF_8).contains("TestPass123"),
                        "落盘结果文件中不应出现密码明文");
            }

            System.out.println("=== REAL LLM EXPLORE SUMMARY (elapsed=" + (System.currentTimeMillis() - start) + "ms) ===");
            System.out.println("status=" + result.status() + ", modelRounds=" + result.modelRounds()
                    + ", steps=" + result.steps().size() + ", verifiedAssertions=" + result.verifiedAssertions()
                    + ", inputTokens=" + result.inputTokens() + ", outputTokens=" + result.outputTokens());
            System.out.println("message=" + result.message());
            System.out.println("result file = " + out.toAbsolutePath());
        } finally {
            server.stop(0);
        }
    }

    private ChatModel loadDbChatModel() throws Exception {
        String dbUrl = System.getProperty("moka.db.url", "jdbc:postgresql://localhost:5432/mokatest");
        String dbUser = System.getProperty("moka.db.user", "postgres");
        String dbPass = System.getProperty("moka.db.password", "abc123");
        int projectId = Integer.getInteger("moka.ai.project-id", 1);
        String sql = "SELECT * FROM ai_config WHERE project_id=? AND config_type='CHAT' AND is_default=1 ORDER BY id LIMIT 1";
        try (Connection conn = DriverManager.getConnection(dbUrl, dbUser, dbPass);
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, projectId);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next(), "数据库未找到项目 " + projectId + " 的默认 CHAT 模型配置");
                AiConfig cfg = new AiConfig();
                cfg.setId(rs.getLong("id"));
                cfg.setProjectId(rs.getInt("project_id"));
                cfg.setConfigName(rs.getString("config_name"));
                cfg.setConfigType(rs.getString("config_type"));
                cfg.setBaseUrl(rs.getString("base_url"));
                cfg.setApiKey(rs.getString("api_key"));
                cfg.setModelName(rs.getString("model_name"));
                cfg.setThinkingMode(rs.getString("thinking_mode"));
                cfg.setIsDefault(rs.getInt("is_default"));
                System.out.println("Loaded model config: name=" + cfg.getConfigName() + ", model=" + cfg.getModelName()
                        + ", baseUrl=" + cfg.getBaseUrl());
                return new ModelManager(null).buildChatModel(cfg);
            }
        }
    }

    private static AssistantMessage.ToolCall tc(String id, String name, Map<String, Object> args) {
        return new AssistantMessage.ToolCall(id, "function", name, PRETTY_GSON.toJson(args));
    }

    private static class ScriptedChatModel implements ChatModel {
        private final List<AssistantMessage.ToolCall> script;
        private final AtomicInteger index = new AtomicInteger(0);

        ScriptedChatModel(List<AssistantMessage.ToolCall> script) {
            this.script = script;
        }

        @Override
        public ChatResponse call(Prompt prompt) {
            int i = index.getAndIncrement();
            if (i < script.size()) {
                AssistantMessage msg = AssistantMessage.builder().content("")
                        .toolCalls(List.of(script.get(i))).build();
                return new ChatResponse(List.of(new Generation(msg)));
            }
            return new ChatResponse(List.of(new Generation(new AssistantMessage("done"))));
        }
    }

    private HttpServer startDemoApp() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newFixedThreadPool(4));
        String html = """
                <!doctype html>
                <html lang="zh-CN"><head><meta charset="utf-8"><title>客户管理</title></head>
                <body>
                <h1>客户管理</h1>
                <input id="kw" placeholder="搜索客户姓名" aria-label="搜索客户姓名"/>
                <button id="searchBtn">搜索</button>
                <button id="openCreate">新建客户</button>
                <table border="1"><thead><tr><th>姓名</th><th>等级</th><th>状态</th></tr></thead><tbody id="rows"></tbody></table>
                <div id="modal" hidden style="border:2px solid #333;padding:16px;position:absolute;top:80px;left:80px;background:#fff">
                  <h3>新建客户表单</h3>
                  <label for="custName">客户姓名</label><input id="custName" placeholder="客户姓名"/>
                  <label for="custPwd">登录密码</label><input id="custPwd" type="password" placeholder="登录密码"/>
                  <label for="level">客户等级</label>
                  <select id="level"><option value="NORMAL">普通</option><option value="VIP">VIP</option></select>
                  <button id="submitCust">保存客户</button>
                </div>
                <script>
                document.getElementById('openCreate').onclick = function(){
                  document.getElementById('modal').hidden = false;
                };
                document.getElementById('submitCust').onclick = function(){
                  var name = document.getElementById('custName').value;
                  var pwd = document.getElementById('custPwd').value;
                  var lvl = document.getElementById('level').value;
                  if (!name || !pwd) { alert('姓名和密码必填'); return; }
                  setTimeout(function(){
                    var tr = document.createElement('tr');
                    tr.innerHTML = '<td>' + name + '</td><td>' + lvl + '</td><td>已生效</td>';
                    document.getElementById('rows').appendChild(tr);
                    var t = document.createElement('div'); t.id = 'toast'; t.textContent = '客户创建成功';
                    document.body.appendChild(t);
                    document.getElementById('modal').hidden = true;
                    history.replaceState(null, '', '/app?created=1');
                  }, 450);
                };
                </script>
                </body></html>
                """;
        server.createContext("/app", exchange -> {
            byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        return server;
    }

    private void writeResult(String path, Object value) throws IOException {
        Path p = Path.of(path);
        Files.writeString(p, PRETTY_GSON.toJson(value), StandardCharsets.UTF_8);
    }
}
