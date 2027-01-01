package com.mokatest.platform.demos.ai.browser.mcp;

import org.junit.jupiter.api.Test;

import java.net.ServerSocket;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class McpServerLauncherTest {

    @Test
    void autoStartsLocalMcpWhenPortClosedAndReusesWhenRunning() throws Exception {
        int port;
        try (ServerSocket ss = new ServerSocket(0)) {
            port = ss.getLocalPort();
        }
        String url = "http://127.0.0.1:" + port;
        assertFalse(McpServerLauncher.isRunning(url), "测试端口初始应未监听");

        Process spawned = null;
        try {
            spawned = McpServerLauncher.ensureRunning(url, "/mcp");
            assertNotNull(spawned, "端口未监听且为本机地址时应触发自动拉起");
            assertTrue(McpServerLauncher.isRunning(url), "自动拉起后 MCP 端口应已监听");

            Process reused = McpServerLauncher.ensureRunning(url, "/mcp");
            assertNull(reused, "端口已在监听时应复用，不重复拉起新进程");
        } finally {
            if (spawned != null) {
                spawned.descendants().forEach(ProcessHandle::destroy);
                spawned.destroy();
                spawned.waitFor(5, TimeUnit.SECONDS);
                spawned.descendants().forEach(ProcessHandle::destroyForcibly);
            }
        }

        long deadline = System.currentTimeMillis() + 10_000L;
        while (McpServerLauncher.isRunning(url) && System.currentTimeMillis() < deadline) {
            Thread.sleep(300);
        }
        assertFalse(McpServerLauncher.isRunning(url), "清理后测试 MCP 端口应关闭");
    }

    @Test
    void neverAutoStartsRemoteNonLoopbackAddress() {
        Process proc = McpServerLauncher.ensureRunning("http://10.255.255.1:19999", "/mcp");
        assertNull(proc, "非本机回环地址绝不自动在本地拉起进程");
    }
}
