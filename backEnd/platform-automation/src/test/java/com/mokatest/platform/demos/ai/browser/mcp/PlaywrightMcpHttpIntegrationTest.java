package com.mokatest.platform.demos.ai.browser.mcp;

import com.google.gson.Gson;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(named = "moka.mcp.it.enabled", matches = "true")
class PlaywrightMcpHttpIntegrationTest {

    private static final Pattern REF_PATTERN = Pattern.compile("ref=([a-zA-Z0-9]+)");

    @Test
    void sharedHttpMcpShouldIsolateSessionsVerifyAndReplayCleanly() throws Exception {
        HttpServer http = startTestSite();
        int httpPort = http.getAddress().getPort();
        String mcpBaseUrl = System.getProperty("moka.mcp.url", "http://127.0.0.1:18931");
        Gson gson = new Gson();
        List<Map<String, Object>> irSteps = null;
        String projectName = "";
        try {
            try (PlaywrightMcpSession sessionB = PlaywrightMcpSession.open(PlaywrightMcpSession.Config.of(mcpBaseUrl))) {
                assertTrue(sessionB.toolNames().contains("browser_generate_locator"), sessionB.toolNames().toString());
                assertTrue(sessionB.toolNames().contains("browser_verify_text_visible"), sessionB.toolNames().toString());

                try (PlaywrightMcpSession sessionA = PlaywrightMcpSession.open(PlaywrightMcpSession.Config.of(mcpBaseUrl))) {
                    assertOk(sessionB.callTool("browser_navigate", Map.of("url", "http://127.0.0.1:" + httpPort + "/other")), "B navigate");
                    assertOk(sessionA.callTool("browser_navigate", Map.of("url", "http://127.0.0.1:" + httpPort + "/form")), "A navigate");

                    String snapA = assertOk(sessionA.callTool("browser_snapshot", Map.of()), "A snapshot").text();
                    String snapB = assertOk(sessionB.callTool("browser_snapshot", Map.of()), "B snapshot").text();
                    assertTrue(snapA.contains("项目名称"), snapA);
                    assertTrue(snapB.contains("隔离会话页面B"), snapB);

                    String inputRef = findRefNear(snapA, "textbox");
                    String buttonRef = findRefAfter(snapA, "创建项目");
                    assertNotNull(inputRef, snapA);
                    assertNotNull(buttonRef, snapA);

                    String inputLocator = extractGeneratedLocator(assertOk(sessionA.callTool("browser_generate_locator",
                            Map.of("target", inputRef, "element", "项目名称输入框")), "gen input locator").text());
                    String buttonLocator = extractGeneratedLocator(assertOk(sessionA.callTool("browser_generate_locator",
                            Map.of("target", buttonRef, "element", "创建项目按钮")), "gen button locator").text());
                    assertEquals("getByRole('textbox', { name: '项目名称' })", inputLocator);
                    assertEquals("getByRole('button', { name: '创建项目' })", buttonLocator);
                    System.out.println("[MCP-IT] generated input locator = " + inputLocator);
                    System.out.println("[MCP-IT] generated button locator = " + buttonLocator);

                    projectName = "Moka项目" + System.currentTimeMillis() % 100000;
                    assertOk(sessionA.callTool("browser_type", Map.of(
                            "target", inputRef, "element", "项目名称输入框", "text", projectName)), "type input");
                    assertOk(sessionA.callTool("browser_click", Map.of(
                            "target", buttonRef, "element", "创建项目按钮")), "click create");

                    assertOk(sessionA.callTool("browser_verify_text_visible", Map.of("text", "创建成功")), "verify toast");
                    assertOk(sessionA.callTool("browser_verify_value", Map.of(
                            "type", "textbox", "element", "项目名称输入框", "target", inputRef, "value", projectName)), "verify value");

                    String afterSnap = assertOk(sessionA.callTool("browser_snapshot", Map.of()), "after snapshot").text();
                    assertTrue(afterSnap.contains("/projects?created=1"), afterSnap);

                    String snapBAfterA = assertOk(sessionB.callTool("browser_snapshot", Map.of()), "B still alive").text();
                    assertTrue(snapBAfterA.contains("隔离会话页面B"), snapBAfterA);
                    assertFalse(snapBAfterA.contains(projectName), "会话 B 不应看到会话 A 的数据");

                    irSteps = new ArrayList<>();
                    irSteps.add(step("OPEN_PAGE", "http://127.0.0.1:" + httpPort + "/form", null));
                    irSteps.add(step("INPUT", inputLocator, projectName));
                    irSteps.add(step("CLICK", buttonLocator, null));
                    irSteps.add(step("VERIFY_TEXT", null, "创建成功"));
                    irSteps.add(step("VERIFY_URL", null, "/projects?created=1"));
                    System.out.println("[MCP-IT] draft IR = " + gson.toJson(irSteps));

                    sessionA.close();
                    assertTrue(assertOk(sessionB.callTool("browser_snapshot", Map.of()), "B alive after A close").text()
                            .contains("隔离会话页面B"));
                }
            }

            runCleanReplay(mcpBaseUrl, httpPort, irSteps, projectName);
            System.out.println("[MCP-IT] clean replay PASSED");
        } finally {
            http.stop(0);
        }
    }

    private void runCleanReplay(String mcpBaseUrl, int httpPort, List<Map<String, Object>> steps, String expectedValue) {
        assertEquals(expectedValue, steps.get(1).get("value"));

        for (int round = 1; round <= 2; round++) {
            try (PlaywrightMcpSession fresh = PlaywrightMcpSession.open(PlaywrightMcpSession.Config.of(mcpBaseUrl))) {
                String freshSnap = assertOk(fresh.callTool("browser_snapshot", Map.of()), "fresh initial snapshot").text();
                assertFalse(freshSnap.contains(expectedValue), "全新会话初始状态不应带有上一轮数据");

                for (Map<String, Object> step : steps) {
                    String type = String.valueOf(step.get("type"));
                    String target = (String) step.get("target");
                    String value = (String) step.get("value");
                    switch (type) {
                        case "OPEN_PAGE" -> assertOk(fresh.callTool("browser_navigate", Map.of("url", target)), "replay goto");
                        case "INPUT" -> {
                            PlaywrightMcpSession.McpReply reply = fresh.callTool("browser_type", Map.of(
                                    "target", target, "element", "项目名称输入框", "text", value));
                            if (reply.error()) {
                                String css = fallbackSelector(target, true);
                                reply = fresh.callTool("browser_type", Map.of(
                                        "target", css, "element", "项目名称输入框", "text", value));
                                System.out.println("[MCP-IT] input target fallback to " + css);
                            }
                            assertOk(reply, "replay input");
                        }
                        case "CLICK" -> {
                            PlaywrightMcpSession.McpReply reply = fresh.callTool("browser_click", Map.of(
                                    "target", target, "element", "创建项目按钮"));
                            if (reply.error()) {
                                String css = fallbackSelector(target, false);
                                reply = fresh.callTool("browser_click", Map.of(
                                        "target", css, "element", "创建项目按钮"));
                                System.out.println("[MCP-IT] click target fallback to " + css);
                            }
                            assertOk(reply, "replay click");
                        }
                        case "VERIFY_TEXT" -> assertOk(fresh.callTool("browser_verify_text_visible", Map.of("text", value)), "replay verify text");
                        case "VERIFY_URL" -> {
                            String snap = assertOk(fresh.callTool("browser_snapshot", Map.of()), "replay snapshot").text();
                            assertTrue(snap.contains(value), "URL 断言失败: " + snap);
                        }
                        default -> fail("未知 IR 步骤类型: " + type);
                    }
                }
            }
        }
    }

    private String fallbackSelector(String locator, boolean isInput) {
        Matcher roleMatcher = Pattern.compile("getByRole\\('([^']+)'.*name:\\s*'([^']+)'").matcher(locator);
        if (roleMatcher.find()) {
            return "role=" + roleMatcher.group(1) + "[name=\"" + roleMatcher.group(2) + "\"]";
        }
        if (locator.contains("getByPlaceholder(")) {
            Matcher m = Pattern.compile("getByPlaceholder\\('([^']+)'").matcher(locator);
            if (m.find()) {
                return "input[placeholder=\"" + m.group(1) + "\"]";
            }
        }
        return isInput ? "input[placeholder='请输入项目名称']" : "#btn";
    }

    private Map<String, Object> step(String type, String target, String value) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("type", type);
        m.put("target", target);
        m.put("value", value);
        return m;
    }

    private String extractGeneratedLocator(String replyText) {
        String cleaned = replyText.replace("```", "\n");
        for (String line : cleaned.split("\n")) {
            String s = line.trim();
            if (s.startsWith("getByRole(") || s.startsWith("getByPlaceholder(")
                    || s.startsWith("locator(") || s.startsWith("getByLabel(")) {
                int semi = s.indexOf(';');
                return semi > 0 ? s.substring(0, semi) : s;
            }
        }
        return cleaned.trim();
    }

    private String findRefNear(String snapshot, String role) {
        for (String line : snapshot.split("\n")) {
            if (line.contains("- " + role) || line.contains("- " + role + " ")) {
                Matcher m = REF_PATTERN.matcher(line);
                if (m.find()) return m.group(1);
            }
        }
        return null;
    }

    private String findRefAfter(String snapshot, String text) {
        for (String line : snapshot.split("\n")) {
            if (line.contains(text)) {
                Matcher m = REF_PATTERN.matcher(line);
                if (m.find()) return m.group(1);
            }
        }
        return null;
    }

    private PlaywrightMcpSession.McpReply assertOk(PlaywrightMcpSession.McpReply reply, String action) {
        assertNotNull(reply, action + " reply is null");
        assertFalse(reply.error(), action + " failed: " + reply.text());
        return reply;
    }

    private HttpServer startTestSite() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newFixedThreadPool(4));
        String formHtml = """
                <!doctype html><html><head><meta charset="utf-8"><title>项目表单</title></head>
                <body><h1>项目表单</h1>
                <label for="name">项目名称</label><input id="name" placeholder="请输入项目名称"/>
                <button id="btn" onclick="createProject()">创建项目</button>
                <script>
                function createProject(){
                  const v = document.getElementById('name').value;
                  setTimeout(function(){
                    const d = document.createElement('div'); d.id = 'toast'; d.textContent = '创建成功';
                    document.body.appendChild(d);
                    document.title = '创建完成';
                    history.replaceState(null, '', '/projects?created=1');
                  }, 350);
                }
                </script></body></html>
                """;
        String otherHtml = "<!doctype html><html><head><title>页面B</title></head><body><h1>隔离会话页面B</h1></body></html>";
        server.createContext("/form", exchange -> writeHtml(exchange, formHtml));
        server.createContext("/other", exchange -> writeHtml(exchange, otherHtml));
        server.start();
        return server;
    }

    private void writeHtml(com.sun.net.httpserver.HttpExchange exchange, String html) throws IOException {
        byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
        exchange.sendResponseHeaders(200, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
