package com.mokatest.platform.demos.ai.stream;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Vercel AI SDK UI Message Stream v1 统一写入器。
 *
 * 所有 AI 流式端点只能通过它写 SSE：只发 data 帧，不发命名事件；
 * 帧格式为 {@code data: <JSON>}，终态为 {@code data: [DONE]}，心跳为 {@code : ping}。
 * 实例非线程安全语义由 synchronized 保证。
 */
public class AiUiMessageStreamWriter {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final SseEmitter emitter;
    private final AtomicBoolean doneSent = new AtomicBoolean(false);
    private volatile boolean dead = false;

    public AiUiMessageStreamWriter(SseEmitter emitter) {
        this.emitter = emitter;
    }

    /** 消息开始（恢复时复用原 messageId） */
    public void start(String messageId, Map<String, Object> messageMetadata) {
        Map<String, Object> part = new LinkedHashMap<>();
        part.put("type", "start");
        if (messageId != null) {
            part.put("messageId", messageId);
        }
        if (messageMetadata != null && !messageMetadata.isEmpty()) {
            part.put("messageMetadata", messageMetadata);
        }
        writePart(part);
    }

    /** 一轮模型调用开始 */
    public void startStep() {
        writePart(Map.of("type", "start-step"));
    }

    public void textStart(String id) {
        writePart(map("type", "text-start", "id", id));
    }

    public void textDelta(String id, String delta) {
        writePart(map("type", "text-delta", "id", id, "delta", delta));
    }

    public void textEnd(String id) {
        writePart(map("type", "text-end", "id", id));
    }

    public void finishStep() {
        writePart(Map.of("type", "finish-step"));
    }

    /** 平台业务部分，type 为 data-* 之一，载荷整体放入 data 字段 */
    public void data(String type, Object payload) {
        Map<String, Object> part = new LinkedHashMap<>();
        part.put("type", type);
        part.put("data", payload);
        writePart(part);
    }

    public void finish(String finishReason, Map<String, Object> messageMetadata) {
        Map<String, Object> part = new LinkedHashMap<>();
        part.put("type", "finish");
        part.put("finishReason", finishReason == null ? "other" : finishReason);
        if (messageMetadata != null && !messageMetadata.isEmpty()) {
            part.put("messageMetadata", messageMetadata);
        }
        writePart(part);
    }

    public void abort(String reason) {
        writePart(map("type", "abort", "reason", reason));
    }

    public void error(String errorText) {
        writePart(map("type", "error", "errorText", errorText));
    }

    /** 流终止哨兵，幂等 */
    public void done() {
        if (!doneSent.compareAndSet(false, true) || dead) {
            return;
        }
        try {
            emitter.send(SseEmitter.event().data("[DONE]"));
        } catch (Exception e) {
            dead = true;
        }
    }

    /** 心跳注释行 */
    public void ping() {
        if (dead || doneSent.get()) {
            return;
        }
        try {
            emitter.send(SseEmitter.event().comment("ping"));
        } catch (Exception e) {
            dead = true;
        }
    }

    /** 客户端已断开或发送失败：后续增量静默丢弃，生成线程继续累积以便恢复 */
    public synchronized void markDisconnected() {
        dead = true;
    }

    /** 结束底层响应；done() 之后调用 */
    public void complete() {
        try {
            emitter.complete();
        } catch (Exception ignored) {
            // 已完成或连接已断开
        }
    }

    private synchronized void writePart(Map<String, Object> part) {
        if (dead || doneSent.get()) {
            return;
        }
        try {
            emitter.send(SseEmitter.event().data(MAPPER.writeValueAsString(part)));
        } catch (Exception e) {
            dead = true;
        }
    }

    private static Map<String, Object> map(String k1, Object v1, String k2, Object v2) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(k1, v1);
        m.put(k2, v2);
        return m;
    }

    private static Map<String, Object> map(String k1, Object v1, String k2, Object v2, String k3, Object v3) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(k1, v1);
        m.put(k2, v2);
        m.put(k3, v3);
        return m;
    }
}
