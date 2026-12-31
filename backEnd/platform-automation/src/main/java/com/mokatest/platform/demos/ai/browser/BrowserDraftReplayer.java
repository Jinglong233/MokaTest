package com.mokatest.platform.demos.ai.browser;

import com.mokatest.platform.demos.ai.browser.mcp.PlaywrightMcpSession;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.mokatest.platform.demos.ai.browser.BrowserExploreModels.*;

public class BrowserDraftReplayer {

    private static final Pattern VAR_PATTERN = Pattern.compile("\\$\\{([a-zA-Z0-9_]+)}");

    private final String mcpBaseUrl;
    private final java.util.function.Function<PlaywrightMcpSession.Config, PlaywrightMcpSession> sessionOpener;

    public BrowserDraftReplayer(String mcpBaseUrl) {
        this(mcpBaseUrl, PlaywrightMcpSession::open);
    }

    public BrowserDraftReplayer(String mcpBaseUrl,
                                java.util.function.Function<PlaywrightMcpSession.Config, PlaywrightMcpSession> sessionOpener) {
        this.mcpBaseUrl = mcpBaseUrl;
        this.sessionOpener = sessionOpener;
    }

    public ReplayReport replay(ExploreRequest request, List<DraftStep> steps, Map<String, String> runtimeSecrets) {
        long totalStart = System.currentTimeMillis();
        List<ReplayRound> rounds = new java.util.ArrayList<>();
        int totalRounds = Math.max(1, request.replayRounds());

        for (int r = 1; r <= totalRounds; r++) {
            long start = System.currentTimeMillis();
            int completed = 0;
            String failedStep = null;
            String error = null;

            try (PlaywrightMcpSession session = sessionOpener.apply(PlaywrightMcpSession.Config.of(mcpBaseUrl))) {
                if (request.storageStatePath() != null && !request.storageStatePath().isBlank()) {
                    PlaywrightMcpSession.McpReply auth = session.callTool("browser_set_storage_state",
                            mapOf("filename", request.storageStatePath()));
                    if (auth.error()) throw new IllegalStateException("回放注入认证态失败: " + abbreviate(auth.text(), 200));
                }

                for (DraftStep step : steps) {
                    if ("custom:iframe_switch".equals(step.mcpTool())) {
                        // MCP 内层回放中元素 target 使用完整 iframe 链式表达式（locatorOrSelectorAsSelector 支持跨 frame），
                        // IFRAME 步骤仅用于 Java 引擎 frame 上下文切换，这里直接视为完成。
                        completed++;
                        continue;
                    }
                    failedStep = step.stepName();
                    Map<String, Object> args = resolveVars(step.mcpArguments(), runtimeSecrets);
                    if ("custom:open_page_new_tab".equals(step.mcpTool())) {
                        PlaywrightMcpSession.McpReply tabReply = session.callTool("browser_tabs", mapOf("action", "new", "url", args.get("url")));
                        if (tabReply.error()) {
                            throw new IllegalStateException("新标签页打开失败: " + abbreviate(tabReply.text(), 200));
                        }
                    } else if ("custom:switch_tab".equals(step.mcpTool())) {
                        PlaywrightMcpSession.McpReply tabReply = session.callTool("browser_tabs",
                                mapOf("action", "select", "index", args.get("index")));
                        if (tabReply.error()) {
                            throw new IllegalStateException("切换标签页失败: " + abbreviate(tabReply.text(), 200));
                        }
                    } else if ("custom:wait_time".equals(step.mcpTool())) {
                        PlaywrightMcpSession.McpReply waitReply = session.callTool("browser_wait_for", mapOf("time", args.get("time")));
                        if (waitReply.error()) {
                            throw new IllegalStateException("等待步骤失败: " + abbreviate(waitReply.text(), 200));
                        }
                    } else if ("custom:verify_url".equals(step.mcpTool())) {
                        PlaywrightMcpSession.McpReply snap = session.callTool("browser_snapshot", mapOf());
                        String fragment = String.valueOf(args.get("fragment"));
                        String currentUrl = BrowserExploreTools.extractPageUrl(snap.text());
                        if (snap.error() || !currentUrl.contains(fragment)) {
                            throw new IllegalStateException("URL 断言失败，当前 URL=" + currentUrl + "，预期包含=" + fragment);
                        }
                    } else {
                        PlaywrightMcpSession.McpReply reply = session.callTool(step.mcpTool(), args);
                        boolean ok = step.mcpTool().startsWith("browser_verify_")
                                ? BrowserExploreTools.verifyPassed(!reply.error(), reply.text())
                                : !reply.error();
                        if (!ok) {
                            throw new IllegalStateException(abbreviate(redact(reply.text(), runtimeSecrets), 400));
                        }
                    }
                    completed++;
                }
                failedStep = null;
                error = null;
            } catch (Exception e) {
                error = redact(String.valueOf(e.getMessage()), runtimeSecrets);
            }
            long elapsed = System.currentTimeMillis() - start;
            rounds.add(new ReplayRound(r, error == null, completed, elapsed, failedStep, error));
        }
        boolean allPassed = rounds.stream().allMatch(ReplayRound::passed);
        return new ReplayReport(allPassed, List.copyOf(rounds), System.currentTimeMillis() - totalStart);
    }

    private static Map<String, Object> resolveVars(Map<String, Object> source, Map<String, String> secrets) {
        Map<String, Object> out = mapOf();
        for (Map.Entry<String, Object> e : source.entrySet()) {
            Object v = e.getValue();
            if (v instanceof String s) {
                Matcher m = VAR_PATTERN.matcher(s);
                StringBuffer sb = new StringBuffer();
                while (m.find()) {
                    String key = m.group(1);
                    String replacement = secrets.containsKey(key) ? secrets.get(key) : m.group();
                    m.appendReplacement(sb, Matcher.quoteReplacement(replacement));
                }
                m.appendTail(sb);
                out.put(e.getKey(), sb.toString());
            } else if (v instanceof List<?> list) {
                out.put(e.getKey(), list.stream().map(x -> x instanceof String s
                        ? resolveVars(mapOf("v", s), secrets).get("v") : x).toList());
            } else {
                out.put(e.getKey(), v);
            }
        }
        return out;
    }

    private static String redact(String text, Map<String, String> secrets) {
        String out = text == null ? "" : text;
        for (String s : secrets.values()) {
            if (s != null && !s.isEmpty()) out = out.replace(s, "***");
        }
        return out;
    }
}
