package com.mokatest.platform.demos.ai.browser.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mokatest.platform.demos.ai.browser.BrowserLivePreviewStore;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 直连 MCP Chromium 独立 CDP TCP 端口（WebSocket）的多 tab 实时画面采集器（screencast 推流版）。
 * 与 MCP 的 Playwright pipe 控制通道完全分离，绝不触碰 Java 进程内 Playwright Connection；
 * 上下文按会话 tab URL 唯一匹配后锁定，只采集该上下文内的标签页。
 */
public class McpCdpLivePreview implements AutoCloseable {

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofMillis(1500)).build();

    private final PlaywrightMcpSession session;
    private final String liveToken;
    private final AtomicInteger ids = new AtomicInteger(1);
    private final Map<Integer, CompletableFuture<JsonObject>> pending = new ConcurrentHashMap<>();
    private final Object writeLock = new Object();
    private volatile CompletableFuture<?> lastWrite = CompletableFuture.completedFuture(null);
    private final WebSocket ws;

    private final ScheduledExecutorService timer;
    private volatile String contextId;
    private volatile String activeTabId;
    private volatile List<String> orderedTargetIds = List.of();
    private final Map<String, String> targetSessions = new ConcurrentHashMap<>();
    private final Map<String, String> sessionToTarget = new ConcurrentHashMap<>();
    private final Map<String, String> lastImages = new ConcurrentHashMap<>();
    private final Map<String, JsonObject> targetMeta = new ConcurrentHashMap<>();
    private volatile boolean closed;

    private McpCdpLivePreview(PlaywrightMcpSession session, String liveToken, String wsUrl) throws Exception {
        this.session = session;
        this.liveToken = liveToken;
        this.ws = HTTP.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(3)).buildAsync(URI.create(wsUrl), new Listener()).get(4, TimeUnit.SECONDS);
        this.timer = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "browser-live-mcp-cdp-meta");
            t.setDaemon(true);
            return t;
        });
        timer.scheduleWithFixedDelay(this::syncMetadataSafe, 200L, 1200L, TimeUnit.MILLISECONDS);
    }

    public static McpCdpLivePreview tryStart(PlaywrightMcpSession session, String liveToken, int cdpPort) {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + cdpPort + "/json/version"))
                    .timeout(Duration.ofMillis(1500)).GET().build();
            HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) return null;
            JsonObject obj = JsonParser.parseString(res.body()).getAsJsonObject();
            if (!obj.has("webSocketDebuggerUrl")) return null;
            String wsUrl = obj.get("webSocketDebuggerUrl").getAsString();
            return new McpCdpLivePreview(session, liveToken, wsUrl);
        } catch (Throwable t) {
            return null;
        }
    }

    private void syncMetadataSafe() {
        if (closed) return;
        try {
            if (contextId == null && !tryResolveContext()) return;
            syncTargetsAndActive();
        } catch (Throwable ignored) {
        }
    }

    private boolean tryResolveContext() {
        List<McpTab> sessionTabs = listSessionTabs();
        if (sessionTabs.isEmpty()) return false;
        List<String> urls = sessionTabs.stream().map(McpTab::url).toList();
        String currentUrl = sessionTabs.stream().filter(McpTab::current).map(McpTab::url).findFirst().orElse(urls.get(0));
        JsonObject targetsRes = call("Target.getTargets", new JsonObject(), null, 1000).join();
        JsonArray infos = targetsRes.getAsJsonArray("targetInfos");
        Map<String, List<String>> byContext = new LinkedHashMap<>();
        for (JsonElement el : infos) {
            JsonObject t = el.getAsJsonObject();
            if (!"page".equals(t.get("type").getAsString()) || !t.has("browserContextId")) continue;
            String cid = t.get("browserContextId").getAsString();
            String url = t.has("url") ? t.get("url").getAsString() : "";
            byContext.computeIfAbsent(cid, k -> new ArrayList<>()).add(url);
        }
        Map<String, Integer> scores = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> e : byContext.entrySet()) {
            int score = 0;
            for (String u : urls) if (e.getValue().contains(u)) score++;
            if (e.getValue().contains(currentUrl)) score += 2;
            if (score > 0) scores.put(e.getKey(), score);
        }
        List<Map.Entry<String, Integer>> ranked = scores.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).toList();
        if (ranked.isEmpty()) return false;
        if (ranked.size() > 1 && ranked.get(0).getValue().equals(ranked.get(1).getValue())) return false;
        contextId = ranked.get(0).getKey();
        return true;
    }

    private void syncTargetsAndActive() {
        JsonObject res = call("Target.getTargets", new JsonObject(), null, 1200).join();
        JsonArray infos = res.getAsJsonArray("targetInfos");
        List<String> ids = new ArrayList<>();
        Map<String, JsonObject> nextMeta = new LinkedHashMap<>();
        for (JsonElement el : infos) {
            JsonObject t = el.getAsJsonObject();
            if (!"page".equals(t.get("type").getAsString())) continue;
            if (!t.has("browserContextId") || !contextId.equals(t.get("browserContextId").getAsString())) continue;
            String id = t.get("targetId").getAsString();
            ids.add(id);
            nextMeta.put(id, t);
        }
        orderedTargetIds = ids;
        targetMeta.keySet().retainAll(ids);
        targetMeta.putAll(nextMeta);
        targetSessions.keySet().retainAll(ids);
        sessionToTarget.entrySet().removeIf(e -> !ids.contains(e.getValue()));
        lastImages.keySet().retainAll(ids);

        for (String targetId : ids) {
            if (!targetSessions.containsKey(targetId)) ensureAttached(targetId);
        }
        List<McpTab> tabs = listSessionTabs();
        String currentUrl = tabs.stream().filter(McpTab::current).map(McpTab::url).findFirst().orElse(null);
        if (currentUrl != null) activeTabId = findTargetByUrl(currentUrl);
        if (activeTabId == null && !ids.isEmpty()) activeTabId = ids.get(0);
        publishTabs();
    }

    private String findTargetByUrl(String url) {
        for (Map.Entry<String, JsonObject> e : targetMeta.entrySet()) {
            JsonObject info = e.getValue();
            if (info.has("url") && url.equals(info.get("url").getAsString())) return e.getKey();
        }
        return activeTabId;
    }

    private void ensureAttached(String targetId) {
        JsonObject p = new JsonObject();
        p.addProperty("targetId", targetId);
        p.addProperty("flatten", true);
        call("Target.attachToTarget", p, null, 1000).thenAccept(r -> {
            try {
                String sid = r.get("sessionId").getAsString();
                targetSessions.put(targetId, sid);
                sessionToTarget.put(sid, targetId);
                setupTargetSession(sid).thenRun(() -> seedInitialFrame(sid)).exceptionally(e -> null);
            } catch (Throwable ignored) {
            }
        }).exceptionally(e -> null);
    }

    private CompletableFuture<Void> setupTargetSession(String sid) {
        JsonObject bind = new JsonObject();
        bind.addProperty("name", BrowserLivePreviewStore.CLICK_BINDING_NAME);
        JsonObject doc = new JsonObject();
        doc.addProperty("source", BrowserLivePreviewStore.CLICK_HOOK_JS);
        JsonObject ev = new JsonObject();
        ev.addProperty("expression", BrowserLivePreviewStore.CLICK_HOOK_JS);
        JsonObject sc = new JsonObject();
        sc.addProperty("format", "jpeg");
        sc.addProperty("quality", 60);
        sc.addProperty("maxWidth", 1280);
        sc.addProperty("maxHeight", 900);
        sc.addProperty("everyNthFrame", 1);
        return call("Page.enable", new JsonObject(), sid, 1500)
                .thenCompose(r -> call("Runtime.enable", new JsonObject(), sid, 1500))
                .thenCompose(r -> call("Runtime.addBinding", bind, sid, 1500))
                .thenCompose(r -> call("Page.addScriptToEvaluateOnNewDocument", doc, sid, 1500))
                .thenCompose(r -> call("Runtime.evaluate", ev, sid, 1500))
                .thenCompose(r -> call("Page.startScreencast", sc, sid, 1500))
                .thenApply(r -> (Void) null)
                .exceptionally(ex -> null);
    }

    /** 新标签挂流后先抓一张首帧打底（后台标签 screencast 可能节流不推帧），后续实时帧由推流驱动。 */
    private void seedInitialFrame(String sid) {
        String targetId = sessionToTarget.get(sid);
        if (targetId == null || lastImages.containsKey(targetId)) return;
        JsonObject p = new JsonObject();
        p.addProperty("format", "jpeg");
        p.addProperty("quality", 60);
        p.addProperty("fromSurface", true);
        call("Page.captureScreenshot", p, sid, 1500)
                .thenAccept(r -> {
                    if (r != null && r.has("data")) {
                        lastImages.put(targetId, "data:image/jpeg;base64," + r.get("data").getAsString());
                        publishTabs();
                    }
                }).exceptionally(e -> null);
    }

    private void publishTabs() {
        if (closed) return;
        List<String> ids = orderedTargetIds;
        if (ids.isEmpty()) return;
        List<Map<String, Object>> tabs = new ArrayList<>();
        for (String targetId : ids) {
            JsonObject info = targetMeta.get(targetId);
            if (info == null) continue;
            String url = info.has("url") ? info.get("url").getAsString() : "";
            String title = info.has("title") && !info.get("title").getAsString().isBlank()
                    ? info.get("title").getAsString() : (url.isEmpty() ? "标签页" : url);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("tabId", targetId);
            item.put("title", title);
            item.put("url", url);
            item.put("active", targetId.equals(activeTabId));
            item.put("image", lastImages.get(targetId));
            tabs.add(item);
        }
        String active = activeTabId != null ? activeTabId : String.valueOf(ids.get(0));
        BrowserLivePreviewStore.updateTabs(liveToken, "EXPLORING", active, tabs);
    }

    private List<McpTab> listSessionTabs() {
        List<McpTab> out = new ArrayList<>();
        try {
            PlaywrightMcpSession.McpReply reply = session.callTool("browser_tabs", Map.of("action", "list"));
            if (!reply.error() && reply.text() != null) {
                for (String raw : reply.text().split("\\R")) {
                    String line = raw.trim();
                    if (!line.startsWith("- ")) continue;
                    int mid = line.lastIndexOf("](");
                    int end = mid >= 0 ? line.indexOf(')', mid + 2) : -1;
                    if (mid < 0 || end < 0) continue;
                    String url = line.substring(mid + 2, end).trim();
                    out.add(new McpTab(url, line.contains("(current)")));
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private record McpTab(String url, boolean current) {
    }

    private CompletableFuture<JsonObject> call(String method, JsonObject params, String sessionId, long timeoutMs) {
        if (closed) return CompletableFuture.failedFuture(new IllegalStateException("closed"));
        int id = ids.getAndIncrement();
        CompletableFuture<JsonObject> future = new CompletableFuture<>();
        pending.put(id, future);
        JsonObject msg = new JsonObject();
        msg.addProperty("id", id);
        msg.addProperty("method", method);
        if (params != null) msg.add("params", params);
        if (sessionId != null) msg.addProperty("sessionId", sessionId);
        String text = msg.toString();
        synchronized (writeLock) {
            lastWrite = lastWrite.exceptionally(t -> null).thenCompose(v -> ws.sendText(text, true));
        }
        return future.orTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                .whenComplete((r, ex) -> { if (ex != null) pending.remove(id); });
    }

    @Override
    public void close() {
        closed = true;
        timer.shutdownNow();
        for (CompletableFuture<JsonObject> f : pending.values()) {
            f.completeExceptionally(new IllegalStateException("closed"));
        }
        pending.clear();
        try {
            ws.sendClose(WebSocket.NORMAL_CLOSURE, "done");
        } catch (Exception ignored) {
        }
    }

    private class Listener implements WebSocket.Listener {
        private final StringBuilder buf = new StringBuilder();

        @Override
        public void onOpen(WebSocket webSocket) {
            webSocket.request(1);
        }

        @Override
        public CompletableFuture<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            buf.append(data);
            if (last) {
                String text = buf.toString();
                buf.setLength(0);
                try {
                    JsonObject obj = JsonParser.parseString(text).getAsJsonObject();
                    if (obj.has("id")) {
                        int id = obj.get("id").getAsInt();
                        CompletableFuture<JsonObject> f = pending.remove(id);
                        if (f != null) {
                            if (obj.has("error")) f.completeExceptionally(new IllegalStateException(obj.get("error").toString()));
                            else f.complete(obj.getAsJsonObject("result"));
                        }
                    } else if (obj.has("method")) {
                        String method = obj.get("method").getAsString();
                        JsonObject params = obj.getAsJsonObject("params");
                        String sid = obj.has("sessionId") ? obj.get("sessionId").getAsString() : null;
                        if ("Runtime.bindingCalled".equals(method) && params != null) {
                            String tabId = sid != null ? sessionToTarget.get(sid) : null;
                            BrowserLivePreviewStore.onClickBinding(liveToken, tabId,
                                    params.get("name").getAsString(), params.get("payload").getAsString());
                        } else if ("Page.screencastFrame".equals(method) && params != null) {
                            String tabId = sid != null ? sessionToTarget.get(sid) : null;
                            if (tabId != null && params.has("data")) {
                                lastImages.put(tabId, "data:image/jpeg;base64," + params.get("data").getAsString());
                                publishTabs();
                            }
                            // 立即 ack（不阻塞回调线程，不经过 Java Playwright Connection）
                            if (sid != null && params != null && params.has("sessionId")) {
                                JsonObject ack = new JsonObject();
                                ack.addProperty("sessionId", params.get("sessionId").getAsInt());
                                call("Page.screencastFrameAck", ack, sid, 3000).exceptionally(e -> null);
                            }
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            webSocket.request(1);
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            failAll(error);
        }

        @Override
        public CompletableFuture<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            failAll(new IllegalStateException("ws closed: " + statusCode));
            return CompletableFuture.completedFuture(null);
        }

        private void failAll(Throwable t) {
            closed = true;
            for (CompletableFuture<JsonObject> f : pending.values()) f.completeExceptionally(t);
            pending.clear();
        }
    }
}
