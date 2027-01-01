package com.mokatest.platform.demos.ai.browser.mcp;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 本机 Playwright MCP HTTP 服务按需拉起器：端口已在监听时直接复用（不重复启动）；
 * 未监听且配置地址为本机回环地址时，用 ProcessBuilder 直接拉起常驻 node MCP 进程并等待就绪。
 */
public final class McpServerLauncher {

    private static final Logger log = LoggerFactory.getLogger(McpServerLauncher.class);
    private static final Object START_LOCK = new Object();
    private static final String MCP_VERSION = "0.0.88";

    private McpServerLauncher() {
    }

    public static boolean isRunning(String baseUrl) {
        try {
            URI uri = URI.create(baseUrl);
            String host = uri.getHost();
            int port = uri.getPort() > 0 ? uri.getPort() : ("https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80);
            return host != null && isPortListening(host, port);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 确保 MCP 服务在监听：已运行直接返回 null；本次新拉起返回其 Process（调用方测试可用于清理）。
     */
    public static Process ensureRunning(String baseUrl, String endpoint) {
        if (isRunning(baseUrl)) {
            if (!isPortListening("127.0.0.1", cdpPort())) {
                log.warn("[McpLauncher] 复用已在运行的 MCP，但 CDP TCP 端口 {} 未监听，探索直播将回退为 MCP 单页截图（重启 MCP 可开启多 tab TCP 实时画面）", cdpPort());
            }
            return null;
        }

        URI uri = URI.create(baseUrl);
        String host = uri.getHost();
        if (host == null) return null;
        int port = uri.getPort() > 0 ? uri.getPort() : ("https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80);

        if (!isLoopback(host) || !autoStartEnabled()) {
            return null;
        }

        synchronized (START_LOCK) {
            if (isPortListening(host, port)) return null;
            return spawnAndWait(baseUrl, port);
        }
    }

    private static Process spawnAndWait(String baseUrl, int port) {
        try {
            Path runtimeDir = runtimeDir();
            Files.createDirectories(runtimeDir.resolve("out"));
            Path cliJs = runtimeDir.resolve("node_modules/@playwright/mcp/cli.js");

            if (!Files.isRegularFile(cliJs)) {
                log.info("[McpLauncher] 未找到 MCP CLI，自动安装 @playwright/mcp@{} 到 {}", MCP_VERSION, runtimeDir);
                installMcpPackage(runtimeDir);
            }
            if (!Files.isRegularFile(cliJs)) {
                throw new IllegalStateException("未找到 Playwright MCP CLI 文件：" + cliJs);
            }

            Path configFile = runtimeDir.resolve("mcp-autostart-config.json");
            writeConfig(configFile);
            Path logFile = runtimeDir.resolve("mcp-autostart-server.log");
            Path outDir = runtimeDir.resolve("out");

            List<String> args = new ArrayList<>();
            args.add(cliJs.toAbsolutePath().toString());
            args.add("--isolated");
            args.add("--no-sandbox");
            args.add("--caps=testing");
            if (!headedEnabled()) {
                args.add("--headless");
            }
            Path chrome = resolveChromeExecutable();
            if (chrome != null) {
                args.add("--executable-path");
                args.add(chrome.toAbsolutePath().toString());
            }
            args.add("--config");
            args.add(configFile.toAbsolutePath().toString());
            args.add("--output-dir");
            args.add(outDir.toAbsolutePath().toString());
            args.add("--port");
            args.add(String.valueOf(port));
            args.add("--host");
            args.add("127.0.0.1");

            String nodeBin = setting("ai.browser.mcp-node", "AI_BROWSER_MCP_NODE", "node");
            Process proc = startNodeProcess(nodeBin, args, runtimeDir, logFile);
            log.info("[McpLauncher] 已自动拉起 Playwright MCP 进程 pid={}，等待端口 {} 就绪", proc.pid(), port);

            long deadline = System.currentTimeMillis() + 45_000L;
            while (System.currentTimeMillis() < deadline) {
                if (isPortListening("127.0.0.1", port)) {
                    log.info("[McpLauncher] Playwright MCP 已就绪: {}", baseUrl);
                    return proc;
                }
                if (!proc.isAlive()) {
                    throw new IllegalStateException("Playwright MCP 进程启动后提前退出（exit=" + proc.exitValue()
                            + "），日志尾部：\n" + tailOfLog(logFile));
                }
                sleep(500);
            }
            proc.destroy();
            throw new IllegalStateException("自动启动 Playwright MCP 超时（45s），请查看日志 " + logFile + "：\n" + tailOfLog(logFile));
        } catch (IOException e) {
            throw new IllegalStateException("自动启动 Playwright MCP 失败（请确认本机已安装 Node.js）：" + e.getMessage(), e);
        }
    }

    private static Process startNodeProcess(String nodeBin, List<String> args, Path runtimeDir, Path logFile) throws IOException {
        List<String> full = new ArrayList<>();
        full.add(nodeBin);
        full.addAll(args);
        ProcessBuilder pb = new ProcessBuilder(full);
        pb.directory(runtimeDir.toFile());
        pb.redirectErrorStream(true);
        pb.redirectOutput(ProcessBuilder.Redirect.appendTo(logFile.toFile()));
        try {
            return pb.start();
        } catch (IOException firstError) {
            if (isWindows() && "node".equals(nodeBin)) {
                try {
                    List<String> alt = new ArrayList<>(full);
                    alt.set(0, "node.exe");
                    ProcessBuilder pb2 = new ProcessBuilder(alt);
                    pb2.directory(runtimeDir.toFile());
                    pb2.redirectErrorStream(true);
                    pb2.redirectOutput(ProcessBuilder.Redirect.appendTo(logFile.toFile()));
                    return pb2.start();
                } catch (IOException ignored) {
                }
                Path fallback = Paths.get("D:\\nodejs\\node.exe");
                if (Files.isRegularFile(fallback)) {
                    List<String> alt = new ArrayList<>(full);
                    alt.set(0, fallback.toString());
                    ProcessBuilder pb3 = new ProcessBuilder(alt);
                    pb3.directory(runtimeDir.toFile());
                    pb3.redirectErrorStream(true);
                    pb3.redirectOutput(ProcessBuilder.Redirect.appendTo(logFile.toFile()));
                    return pb3.start();
                }
            }
            throw firstError;
        }
    }

    private static void installMcpPackage(Path runtimeDir) throws IOException {
        Path pkgJson = runtimeDir.resolve("package.json");
        if (!Files.isRegularFile(pkgJson)) {
            Files.writeString(pkgJson, "{\"name\":\"mokatest-mcp-runtime\",\"private\":true,\"version\":\"1.0.0\"}\n",
                    StandardCharsets.UTF_8);
        }
        Path installLog = runtimeDir.resolve("mcp-install.log");
        List<String> cmd = new ArrayList<>();
        if (isWindows()) {
            cmd.add("cmd.exe");
            cmd.add("/c");
        }
        cmd.add(isWindows() ? "npm.cmd" : "npm");
        cmd.addAll(List.of("install", "--save-exact", "--no-audit", "--no-fund", "@playwright/mcp@" + MCP_VERSION));
        ProcessBuilder pb = new ProcessBuilder(cmd).directory(runtimeDir.toFile())
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.appendTo(installLog.toFile()));
        pb.environment().put("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1");
        try {
            Process p = pb.start();
            boolean done = p.waitFor(180, TimeUnit.SECONDS);
            if (!done || p.exitValue() != 0) {
                throw new IllegalStateException("自动安装 @playwright/mcp 失败，请查看 " + installLog);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("安装 @playwright/mcp 被中断", e);
        }
    }

    /** MCP Chromium 独立 CDP TCP 端口（供 Java 直连 WebSocket 拉取多 tab 实时画面，不影响 Playwright 自己的 pipe 通道）。 */
    public static int cdpPort() {
        return parseIntSetting("ai.browser.mcp-cdp-port", "AI_BROWSER_MCP_CDP_PORT", 18932);
    }

    private static void writeConfig(Path configFile) throws IOException {
        int slowMo = parseIntSetting("ai.browser.mcp-slow-mo", "AI_BROWSER_MCP_SLOW_MO", 200);
        int cdpPort = cdpPort();
        String json = """
                {
                  "browser": {
                    "isolated": true,
                    "launchOptions": { "slowMo": %d, "args": ["--remote-debugging-port=%d", "--disable-dev-shm-usage"] }
                  },
                  "sharedBrowserContext": false,
                  "webmcp": false,
                  "codegen": "typescript",
                  "snapshot": { "mode": "full", "boxes": false },
                  "timeouts": { "action": 10000, "navigation": 30000, "settle": 400, "idle": 300000 },
                  "redactUrlParams": ["access_token", "id_token", "token", "code"]
                }
                """.formatted(slowMo, cdpPort);
        Files.writeString(configFile, json, StandardCharsets.UTF_8);
    }

    private static Path resolveChromeExecutable() {
        String custom = setting("ai.browser.chrome-executable", "CHROME_BIN", null);
        if (custom != null && !custom.isBlank() && Files.isRegularFile(Paths.get(custom))) {
            return Paths.get(custom);
        }
        List<Path> bases = new ArrayList<>();
        String localAppData = System.getenv("LOCALAPPDATA");
        if (localAppData != null && !localAppData.isBlank()) bases.add(Paths.get(localAppData, "ms-playwright"));
        bases.add(Paths.get("/ms-playwright"));
        String home = System.getProperty("user.home");
        if (home != null) bases.add(Paths.get(home, ".cache", "ms-playwright"));

        List<Path> candidates = new ArrayList<>();
        for (Path base : bases) {
            if (!Files.isDirectory(base)) continue;
            try (DirectoryStream<Path> dirs = Files.newDirectoryStream(base, "chromium-*")) {
                for (Path d : dirs) {
                    candidates.add(d.resolve("chrome-win/chrome.exe"));
                    candidates.add(d.resolve("chrome-win64/chrome.exe"));
                    candidates.add(d.resolve("chrome-linux/chrome"));
                    candidates.add(d.resolve("chrome-linux64/chrome"));
                }
            } catch (IOException ignored) {
            }
        }
        Path found = candidates.stream().sorted(Comparator.reverseOrder())
                .filter(Files::isRegularFile).findFirst().orElse(null);
        if (found != null) return found;
        for (Path base : bases) {
            if (!Files.isDirectory(base)) continue;
            try (DirectoryStream<Path> dirs = Files.newDirectoryStream(base, "chromium_headless_shell-*")) {
                for (Path d : dirs) {
                    Path p = d.resolve("chrome-linux/headless_shell");
                    if (Files.isRegularFile(p)) candidates.add(p);
                }
            } catch (IOException ignored) {
            }
        }
        return candidates.stream().sorted(Comparator.reverseOrder())
                .filter(Files::isRegularFile).findFirst().orElse(null);
    }

    private static Path runtimeDir() {
        String override = setting("ai.browser.mcp-runtime-dir", "MCP_RUNTIME_DIR", null);
        if (override != null && !override.isBlank()) return Paths.get(override);
        return Paths.get(System.getProperty("java.io.tmpdir"), "mokatest-mcp-" + MCP_VERSION).toAbsolutePath().normalize();
    }

    private static boolean autoStartEnabled() {
        return Boolean.parseBoolean(setting("ai.browser.mcp-auto-start", "AI_BROWSER_MCP_AUTO_START", "true"));
    }

    private static boolean headedEnabled() {
        String configured = setting("ai.browser.mcp-headed", "AI_BROWSER_MCP_HEADED", null);
        if (configured != null && !configured.isBlank()) return Boolean.parseBoolean(configured);
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        String display = System.getenv("DISPLAY");
        if (os.contains("linux") && (display == null || display.isBlank())) return false;
        return true;
    }

    private static int parseIntSetting(String propKey, String envKey, int def) {
        try {
            return Integer.parseInt(setting(propKey, envKey, String.valueOf(def)));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static String setting(String propKey, String envKey, String def) {
        String v = System.getProperty(propKey);
        if (v == null || v.isBlank()) v = System.getenv(envKey);
        return v == null || v.isBlank() ? def : v;
    }

    private static boolean isLoopback(String host) {
        String h = host.toLowerCase().replace("[", "").replace("]", "");
        return "127.0.0.1".equals(h) || "localhost".equals(h) || "::1".equals(h);
    }

    private static boolean isPortListening(String host, int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), 600);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static String tailOfLog(Path logFile) {
        try {
            if (!Files.isRegularFile(logFile)) return "(无日志文件)";
            List<String> lines = Files.readAllLines(logFile, StandardCharsets.UTF_8);
            int from = Math.max(0, lines.size() - 15);
            return String.join("\n", lines.subList(from, lines.size()));
        } catch (Exception e) {
            return "(读取日志失败: " + e.getMessage() + ")";
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }
}
