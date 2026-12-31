package com.mokatest.platform.demos.ai.browser;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 浏览器实时直播内存缓冲：按 token 保存最新多标签帧、播放指针事件与归属校验。
 * 探索（独立 CDP TCP）与回放（Java CDPSession）共用；画面与点击只供前端拉取展示，绝不写入模型工具结果或数据库。
 */
public final class BrowserLivePreviewStore {

    public static final String CLICK_BINDING_NAME = "__mokaClickReport";
    public static final String CLICK_HOOK_JS =
            "(() => { if (window.__mokaClickBound) return 'already'; window.__mokaClickBound = true;"
                    + "window.addEventListener('pointerdown', function(e) { try { if (typeof window.__mokaClickReport === 'function') {"
                    + "window.__mokaClickReport(JSON.stringify({x: e.clientX / (window.innerWidth || 1), y: e.clientY / (window.innerHeight || 1)}));"
                    + "} } catch (err) {} }, true); return 'ok'; })()";

    private static final long TTL_MS = 30 * 60 * 1000L;
    private static final Map<String, Entry> STORE = new ConcurrentHashMap<>();

    private BrowserLivePreviewStore() {
    }

    private static final class Entry {
        String loginId;
        long version;
        long pointerSeq;
        String status = "EXPLORING";
        String image;
        String activeTabId;
        List<Map<String, Object>> tabs = List.of();
        final List<Map<String, Object>> pointers = new ArrayList<>();
        long updatedAt = System.currentTimeMillis();

        Entry(String loginId) {
            this.loginId = loginId;
        }
    }

    public static void start(String token, String loginId) {
        if (token == null || token.isBlank()) return;
        long now = System.currentTimeMillis();
        STORE.entrySet().removeIf(e -> now - e.getValue().updatedAt > TTL_MS);
        STORE.put(token, new Entry(loginId));
    }

    /** 多标签页快照：tab 含 tabId/title/url/active/image(dataURL或null)，原子替换最新帧集合。 */
    public static void updateTabs(String token, String stage, String activeTabId, List<Map<String, Object>> tabs) {
        if (token == null || token.isBlank()) return;
        Entry e = STORE.computeIfAbsent(token, k -> new Entry(null));
        synchronized (e) {
            if (isFinal(e.status)) return;
            e.status = stage;
            e.tabs = tabs == null ? List.of() : new ArrayList<>(tabs);
            e.activeTabId = activeTabId;
            String mainImg = null;
            for (Map<String, Object> t : e.tabs) {
                Object img = t.get("image");
                if (img == null) continue;
                if (activeTabId != null && activeTabId.equals(t.get("tabId"))) {
                    mainImg = img.toString();
                    break;
                }
                if (mainImg == null) mainImg = img.toString();
            }
            if (mainImg != null) e.image = mainImg;
            e.version++;
            e.updatedAt = System.currentTimeMillis();
        }
    }

    public static void setStage(String token, String stage) {
        if (token == null || token.isBlank()) return;
        Entry e = STORE.computeIfAbsent(token, k -> new Entry(null));
        synchronized (e) {
            if (isFinal(e.status)) return;
            e.status = stage;
            e.updatedAt = System.currentTimeMillis();
        }
    }

    /** 阶段结束状态：已是终态时保持不变（保留最后一帧与最后阶段语义）。 */
    public static void finish(String token, boolean ok) {
        if (token == null || token.isBlank()) return;
        Entry e = STORE.get(token);
        if (e == null) return;
        synchronized (e) {
            if (isFinal(e.status)) return;
            e.status = ok ? "FINISHED" : "FAILED";
            e.updatedAt = System.currentTimeMillis();
        }
    }

    /** 共享的 CDP Runtime.bindingCalled 入口：过滤绑定名并解析比例坐标。 */
    public static void onClickBinding(String token, String tabId, String bindingName, String payload) {
        if (!CLICK_BINDING_NAME.equals(bindingName) || payload == null) return;
        try {
            JsonObject body = JsonParser.parseString(payload).getAsJsonObject();
            double x = body.get("x").getAsDouble();
            double y = body.get("y").getAsDouble();
            if (Double.isNaN(x) || Double.isNaN(y) || x < 0 || x > 1 || y < 0 || y > 1) return;
            Entry e = STORE.computeIfAbsent(token, k -> new Entry(null));
            synchronized (e) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("seq", ++e.pointerSeq);
                item.put("tabId", tabId);
                item.put("x", x);
                item.put("y", y);
                e.pointers.add(item);
                if (e.pointers.size() > 40) e.pointers.remove(0);
                e.updatedAt = System.currentTimeMillis();
            }
        } catch (Exception ignored) {
        }
    }

    /** 首次拉取者认领无主条目（如草稿面板 rl_ 回放自动创建的条目），已绑定归属则校验一致性。 */
    public static boolean ownedByOrClaim(String token, String loginId) {
        Entry e = token == null ? null : STORE.get(token);
        if (e == null || loginId == null) return false;
        synchronized (e) {
            if (e.loginId == null) e.loginId = loginId;
            return e.loginId.equals(loginId);
        }
    }

    /** 流接口轻量读取：tabId 指定时严格只返回该 tab 画面（防切标签串画），为空则跟随控制 tab。 */
    public static String streamImage(String token, String tabId) {
        Entry e = token == null ? null : STORE.get(token);
        if (e == null) return null;
        synchronized (e) {
            e.updatedAt = System.currentTimeMillis();
            boolean specified = tabId != null && !tabId.isBlank();
            String want = specified ? tabId : e.activeTabId;
            Map<String, Object> firstWithImg = null;
            for (Map<String, Object> t : e.tabs) {
                Object img = t.get("image");
                if (img == null) continue;
                if (firstWithImg == null) firstWithImg = t;
                if (want != null && want.equals(t.get("tabId"))) return img.toString();
            }
            if (specified) return null;
            return firstWithImg != null ? String.valueOf(firstWithImg.get("image")) : e.image;
        }
    }

    public static Map<String, Object> snapshot(String token) {
        return snapshot(token, 0L);
    }

    public static Map<String, Object> snapshot(String token, long sinceSeq) {
        Entry e = token == null ? null : STORE.get(token);
        Map<String, Object> out = new LinkedHashMap<>();
        if (e == null) {
            out.put("status", "IDLE");
            out.put("image", null);
            out.put("activeTabId", null);
            out.put("tabs", List.of());
            out.put("frameVersion", 0L);
            out.put("lastPointerSeq", 0L);
            out.put("pointers", List.of());
            return out;
        }
        synchronized (e) {
            e.updatedAt = System.currentTimeMillis();
            out.put("status", e.status);
            out.put("image", e.image);
            out.put("activeTabId", e.activeTabId);
            out.put("tabs", new ArrayList<>(e.tabs));
            out.put("frameVersion", e.version);
            out.put("lastPointerSeq", e.pointerSeq);
            out.put("pointers", e.pointers.stream().filter(p -> ((Long) p.get("seq")) > sinceSeq).toList());
        }
        return out;
    }

    private static boolean isFinal(String status) {
        return "FINISHED".equals(status) || "FAILED".equals(status);
    }
}
