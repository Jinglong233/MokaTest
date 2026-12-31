package com.mokatest.platform.demos.ai.browser.mcp;

import com.mokatest.platform.demos.ai.browser.BrowserLivePreviewStore;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** 真实 @playwright/mcp + Chromium 验证独立 CDP TCP 多 tab 采集与跨会话上下文隔离（默认跳过）。 */
@EnabledIfSystemProperty(named = "moka.cdp.it.enabled", matches = "true")
class McpCdpLivePreviewIT {

    @Test
    void streamsAllTabsOfOwnContextOnlyOverDirectTcpCdp() throws Exception {
        int cdpPort;
        int mcpPort;
        try (ServerSocket s1 = new ServerSocket(0); ServerSocket s2 = new ServerSocket(0)) {
            cdpPort = s1.getLocalPort();
            mcpPort = s2.getLocalPort();
        }
        HttpServer http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        http.createContext("/btn", ex -> {
            byte[] b = ("<!doctype html><html><body><button style='position:fixed;left:100px;top:80px;width:140px;height:50px'>点我</button></body></html>").getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            ex.sendResponseHeaders(200, b.length);
            ex.getResponseBody().write(b);
            ex.close();
        });
        http.createContext("/", ex -> {
            String p = ex.getRequestURI().getPath();
            String html = "<!doctype html><html><head><meta charset='utf-8'><title>Title-" + p.substring(1) + "</title></head>"
                    + "<body style='font-size:40px'>Page " + p + "</body></html>";
            byte[] b = html.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            ex.sendResponseHeaders(200, b.length);
            ex.getResponseBody().write(b);
            ex.close();
        });
        http.start();

        String baseUrl = "http://127.0.0.1:" + mcpPort;
        String pageHost = "http://127.0.0.1:" + http.getAddress().getPort();
        Process spawned = null;
        String prevProp = System.getProperty("ai.browser.mcp-cdp-port");
        McpCdpLivePreview cdp1 = null;
        McpCdpLivePreview cdp2 = null;
        PlaywrightMcpSession s1 = null;
        PlaywrightMcpSession s2 = null;
        try {
            System.setProperty("ai.browser.mcp-cdp-port", String.valueOf(cdpPort));
            System.setProperty("ai.browser.mcp-headed", "false");
            spawned = McpServerLauncher.ensureRunning(baseUrl, "/mcp");
            assertNotNull(spawned, "应新拉起一个独立 MCP 进程");

            s1 = PlaywrightMcpSession.open(PlaywrightMcpSession.Config.of(baseUrl));
            s1.callTool("browser_navigate", Map.of("url", pageHost + "/a"));
            s1.callTool("browser_tabs", Map.of("action", "new", "url", pageHost + "/b"));

            s2 = PlaywrightMcpSession.open(PlaywrightMcpSession.Config.of(baseUrl));
            s2.callTool("browser_navigate", Map.of("url", pageHost + "/other"));

            String token1 = "it-cdp-t1-" + System.nanoTime();
            String token2 = "it-cdp-t2-" + System.nanoTime();
            BrowserLivePreviewStore.start(token1, "1");
            BrowserLivePreviewStore.start(token2, "1");
            cdp1 = McpCdpLivePreview.tryStart(s1, token1, cdpPort);
            cdp2 = McpCdpLivePreview.tryStart(s2, token2, cdpPort);
            assertNotNull(cdp1, "CDP TCP 通道应可连接");
            assertNotNull(cdp2);

            List<Map<String, Object>> t1 = List.of();
            List<Map<String, Object>> t2 = List.of();
            long deadline = System.currentTimeMillis() + 15_000L;
            while (System.currentTimeMillis() < deadline) {
                Map<String, Object> snap1 = BrowserLivePreviewStore.snapshot(token1);
                Map<String, Object> snap2 = BrowserLivePreviewStore.snapshot(token2);
                t1 = (List<Map<String, Object>>) snap1.get("tabs");
                t2 = (List<Map<String, Object>>) snap2.get("tabs");
                boolean full1 = t1.size() == 2 && t1.stream().allMatch(t -> t.get("image") != null);
                boolean ok2 = t2.size() == 1 && t2.get(0).get("image") != null;
                if (full1 && ok2) break;
                Thread.sleep(500);
            }
            assertEquals(2, t1.size(), "会话 1 应看到自己上下文的 2 个 tab：" + t1);
            assertTrue(t1.stream().allMatch(t -> t.get("image") != null), "多 tab 应都拿到实时截图（含非当前 tab）");
            List<String> urls1 = t1.stream().map(t -> String.valueOf(t.get("url"))).toList();
            assertTrue(urls1.stream().anyMatch(u -> u.endsWith("/a")) && urls1.stream().anyMatch(u -> u.endsWith("/b")), "url 列表: " + urls1);
            assertTrue(urls1.stream().noneMatch(u -> u.endsWith("/other")), "不得混入会话 2 的标签：" + urls1);

            // 验证 screencast 推流：切换页面前后 frameVersion 会因新帧推送而前进
            long fvBefore = (Long) BrowserLivePreviewStore.snapshot(token1).get("frameVersion");
            s1.callTool("browser_navigate", Map.of("url", pageHost + "/btn"));

            assertEquals(1, t2.size(), "会话 2 只应看到自己上下文的 1 个 tab：" + t2);
            assertTrue(String.valueOf(t2.get(0).get("url")).endsWith("/other"), "会话 2 不得混入会话 1 的页面：" + t2);

            Thread.sleep(1500);
            long fvAfter = (Long) BrowserLivePreviewStore.snapshot(token1).get("frameVersion");
            assertTrue(fvAfter > fvBefore, "screencast 推流应在新画面后更新 frameVersion: before=" + fvBefore + ", after=" + fvAfter);

            // 用 MCP 真实点击触发 pointerdown，验证独立 CDP 绑定上报点击坐标
            Thread.sleep(1500);
            s1.callTool("browser_click", Map.of("target", "getByRole('button')", "element", "点我按钮"));
            long pDeadline = System.currentTimeMillis() + 5000L;
            List<Map<String, Object>> pointers = List.of();
            while (System.currentTimeMillis() < pDeadline) {
                Map<String, Object> snap = BrowserLivePreviewStore.snapshot(token1);
                pointers = (List<Map<String, Object>>) snap.get("pointers");
                if (!pointers.isEmpty()) break;
                Thread.sleep(200);
            }
            assertFalse(pointers.isEmpty(), "真实 MCP 点击后应上报 pointerdown 比例坐标事件");
            Map<String, Object> p0 = pointers.get(pointers.size() - 1);
            double px = ((Number) p0.get("x")).doubleValue();
            double py = ((Number) p0.get("y")).doubleValue();
            assertTrue(px > 0 && px < 1 && py > 0 && py < 1, "坐标必须在 0~1 比例范围内: " + p0);
        } finally {
            if (cdp1 != null) cdp1.close();
            if (cdp2 != null) cdp2.close();
            if (s1 != null) s1.close();
            if (s2 != null) s2.close();
            http.stop(0);
            if (prevProp == null) System.clearProperty("ai.browser.mcp-cdp-port");
            else System.setProperty("ai.browser.mcp-cdp-port", prevProp);
            if (spawned != null) {
                spawned.descendants().forEach(ProcessHandle::destroy);
                spawned.destroy();
                spawned.waitFor(8, TimeUnit.SECONDS);
                spawned.descendants().forEach(ProcessHandle::destroyForcibly);
            }
        }
    }
}
