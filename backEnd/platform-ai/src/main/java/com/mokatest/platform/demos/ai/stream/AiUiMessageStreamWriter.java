package com.mokatest.platform.demos.ai.stream;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.codec.ServerSentEvent;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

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

    private final Sinks.Many<ServerSentEvent<String>> sink =
            Sinks.many().unicast().onBackpressureBuffer();
    private final AtomicBoolean doneSent = new AtomicBoolean(false);
    private volatile boolean dead = false;

    /** 对外输出的 SSE 流；订阅方取消时由调用方标记断线 */
    public Flux<ServerSentEvent<String>> stream() {
        return sink.asFlux();
    }

    /** 消息开始（恢复时复用原 messageId） */
    public synchronized void start(String messageId, Map<String, Object> messageMetadata) {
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
    public synchronized void startStep() {
        writePart(Map.of("type", "start-step"));
    }

    public synchronized void textStart(String id) {
        writePart(map("type", "text-start", "id", id));
    }

    public synchronized void textDelta(String id, String delta) {
        writePart(map("type", "text-delta", "id", id, "delta", delta));
    }

    public synchronized void reasoningStart(String id) {
        writePart(map("type", "reasoning-start", "id", id));
    }

    public synchronized void reasoningDelta(String id, String delta) {
        writePart(map("type", "reasoning-delta", "id", id, "delta", delta));
    }

    public synchronized void reasoningEnd(String id) {
        writePart(map("type", "reasoning-end", "id", id));
    }

    /** 知识库引用来源 */
    public synchronized void sourceDocument(String sourceId, String title, String docType) {
        Map<String, Object> part = new LinkedHashMap<>();
        part.put("type", "source-document");
        part.put("sourceId", sourceId);
        part.put("title", title);
        if (docType != null) {
            part.put("docType", docType);
        }
        writePart(part);
    }

    public synchronized void toolInputStart(String toolCallId, String toolName) {
        Map<String, Object> part = new LinkedHashMap<>();
        part.put("type", "tool-input-start");
        part.put("toolCallId", toolCallId);
        part.put("toolName", toolName);
        writePart(part);
    }

    public synchronized void toolInputAvailable(String toolCallId, String toolName, Object input) {
        Map<String, Object> part = new LinkedHashMap<>();
        part.put("type", "tool-input-available");
        part.put("toolCallId", toolCallId);
        part.put("toolName", toolName);
        part.put("input", input);
        writePart(part);
    }

    public synchronized void toolOutputAvailable(String toolCallId, Object output) {
        Map<String, Object> part = new LinkedHashMap<>();
        part.put("type", "tool-output-available");
        part.put("toolCallId", toolCallId);
        part.put("output", output);
        writePart(part);
    }

    public synchronized void textEnd(String id) {
        writePart(map("type", "text-end", "id", id));
    }

    public synchronized void finishStep() {
        writePart(Map.of("type", "finish-step"));
    }

    /** 平台业务部分，type 为 data-* 之一，载荷整体放入 data 字段 */
    public synchronized void data(String type, Object payload) {
        Map<String, Object> part = new LinkedHashMap<>();
        part.put("type", type);
        part.put("data", payload);
        writePart(part);
    }

    public synchronized void finish(String finishReason, Map<String, Object> messageMetadata) {
        Map<String, Object> part = new LinkedHashMap<>();
        part.put("type", "finish");
        part.put("finishReason", finishReason == null ? "other" : finishReason);
        if (messageMetadata != null && !messageMetadata.isEmpty()) {
            part.put("messageMetadata", messageMetadata);
        }
        writePart(part);
    }

    public synchronized void abort(String reason) {
        writePart(map("type", "abort", "reason", reason));
    }

    public synchronized void error(String errorText) {
        writePart(map("type", "error", "errorText", errorText));
    }

    /** 流终止哨兵，幂等 */
    public synchronized void done() {
        if (!doneSent.compareAndSet(false, true) || dead) {
            return;
        }
        emitData("[DONE]");
    }

    /** 心跳注释行 */
    public synchronized void ping() {
        if (dead || doneSent.get()) {
            return;
        }
        emit(ServerSentEvent.<String>builder().comment("ping").build());
    }

    /** 客户端已断开或发送失败：后续增量静默丢弃，生成线程继续累积以便恢复 */
    public synchronized void markDisconnected() {
        if (dead) {
            return;
        }
        dead = true;
        sink.tryEmitComplete();
    }

    /** 结束底层响应；done() 之后调用 */
    public synchronized void complete() {
        sink.tryEmitComplete();
    }

    private synchronized void writePart(Map<String, Object> part) {
        if (dead || doneSent.get()) {
            return;
        }
        try {
            emitData(MAPPER.writeValueAsString(part));
        } catch (Exception e) {
            dead = true;
        }
    }

    private void emitData(String data) {
        if (dead) {
            return;
        }
        emit(ServerSentEvent.<String>builder(data).build());
    }

    private void emit(ServerSentEvent<String> event) {
        if (dead) {
            return;
        }
        Sinks.EmitResult result = sink.tryEmitNext(event);
        if (result.isFailure()) {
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
