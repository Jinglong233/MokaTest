package com.mokatest.platform.demos.ai.browser;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mokatest.platform.demos.result.DebugStepResult;
import com.mokatest.platform.demos.result.StepResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * AI 草稿回放实时进度缓冲：按前端生成的 liveToken 隔离，保存顶层步骤的实时状态与原生调试结果结构，
 * 供前端短轮询拉取后喂给 NestedComponent（与 UI 场景调试相同的 stepDebugList 结构）。
 */
public final class DraftLiveProgressStore {

    private static final long TTL_MS = 30 * 60 * 1000L;
    private static final Gson GSON = new Gson();
    private static final Map<String, LiveState> STORE = new ConcurrentHashMap<>();

    private DraftLiveProgressStore() {
    }

    private static final class LiveState {
        volatile String status = "RUNNING";
        volatile Integer runningStepId;
        final List<Object> results = new CopyOnWriteArrayList<>();
        volatile long updatedAt = System.currentTimeMillis();
    }

    public static void start(String token) {
        if (token == null || token.isBlank()) return;
        cleanupExpired();
        STORE.put(token, new LiveState());
    }

    public static void onStepStarted(String token, Integer stepId) {
        if (token == null || token.isBlank()) return;
        try {
            LiveState s = STORE.get(token);
            if (s != null) {
                s.runningStepId = stepId;
                s.updatedAt = System.currentTimeMillis();
            }
        } catch (Exception ignored) {
        }
    }

    public static void onStepFinished(String token, StepResult stepResult) {
        if (token == null || token.isBlank() || stepResult == null || stepResult.getStep() == null) return;
        try {
            // 容器子步骤不单独占顶层行，顶层行由父步骤自身的 StepResult 回传
            Integer parentId = stepResult.getStep().getParentId();
            if (parentId != null && parentId != 0) return;
            LiveState s = STORE.get(token);
            if (s != null) {
                Map<String, Object> item = GSON.fromJson(
                        GSON.toJson(DebugStepResult.build(stepResult)),
                        new TypeToken<Map<String, Object>>() {}.getType());
                s.results.add(item);
                s.runningStepId = null;
                s.updatedAt = System.currentTimeMillis();
            }
        } catch (Exception ignored) {
        }
    }

    public static void finish(String token, boolean passed) {
        if (token == null || token.isBlank()) return;
        try {
            LiveState s = STORE.get(token);
            if (s != null) {
                s.status = passed ? "PASSED" : "FAILED";
                s.runningStepId = null;
                s.updatedAt = System.currentTimeMillis();
            }
        } catch (Exception ignored) {
        }
    }

    public static Map<String, Object> snapshot(String token) {
        Map<String, Object> out = new java.util.LinkedHashMap<>();
        LiveState s = token == null ? null : STORE.get(token);
        if (s == null) {
            out.put("status", "IDLE");
            out.put("runningStepId", null);
            out.put("results", List.of());
            return out;
        }
        out.put("status", s.status);
        out.put("runningStepId", s.runningStepId);
        out.put("results", new ArrayList<>(s.results));
        return out;
    }

    private static void cleanupExpired() {
        long now = System.currentTimeMillis();
        STORE.entrySet().removeIf(e -> now - e.getValue().updatedAt > TTL_MS);
    }
}
