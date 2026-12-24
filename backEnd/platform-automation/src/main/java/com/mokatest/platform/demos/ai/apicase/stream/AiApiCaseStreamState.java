package com.mokatest.platform.demos.ai.apicase.stream;

import com.mokatest.platform.demos.ai.stream.AiUiMessageStreamWriter;
import org.springframework.http.codec.ServerSentEvent;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 单次接口用例生成流状态。
 * 严格使用 Vercel UI Message Stream v1（仅 data-* JSON 帧 + [DONE]），不下发 text-delta 文本碎片。
 * 每条完整用例通过 emitData("data-case", payload) 单独成帧下发，并缓存用于断线重连按序回放。
 */
public class AiApiCaseStreamState {

    private record BufferedEvent(String type, Object payload) {
    }

    private final String recordNo;
    private final Integer projectId;
    private final Integer teamId;
    private final Integer userId;
    private final int round;
    private final Object lock = new Object();
    private final StringBuilder rawText = new StringBuilder();
    private final List<BufferedEvent> bufferedEvents = new ArrayList<>();
    private final List<AiUiMessageStreamWriter> listeners = new ArrayList<>();
    private final Sinks.Empty<Void> stopSignal = Sinks.empty();
    private final Sinks.Empty<Void> doneSignal = Sinks.empty();
    private final AtomicBoolean finalized = new AtomicBoolean(false);
    private volatile boolean stopRequested;

    private String terminalKind;
    private Object terminalPayload;

    public AiApiCaseStreamState(String recordNo, Integer projectId, Integer teamId, Integer userId, int round) {
        this.recordNo = recordNo;
        this.projectId = projectId;
        this.teamId = teamId;
        this.userId = userId;
        this.round = round;
    }

    /** 内部累计模型原文（仅用于落库 lastRawText，不推送给前端） */
    public void appendInternalRaw(String text) {
        if (text == null || text.isEmpty()) return;
        synchronized (lock) {
            rawText.append(text);
        }
    }

    /** 下发一条独立的结构化 Vercel data-* 事件并缓存（如 data-case 单条用例） */
    public void emitData(String type, Object payload) {
        if (type == null || finalized.get()) return;
        synchronized (lock) {
            if (finalized.get()) return;
            bufferedEvents.add(new BufferedEvent(type, payload));
            for (AiUiMessageStreamWriter writer : listeners) {
                writer.data(type, payload);
            }
        }
    }

    public void finishResult(Object payload) {
        synchronized (lock) {
            if (!finalized.compareAndSet(false, true)) return;
            terminalKind = "result";
            terminalPayload = payload;
            for (AiUiMessageStreamWriter writer : listeners) {
                writer.data("data-result", payload);
                writer.finish("stop", null);
                writer.done();
                writer.complete();
            }
            listeners.clear();
            doneSignal.tryEmitEmpty();
        }
    }

    public void finishError(String message) {
        String msg = message == null || message.isBlank() ? "生成失败，请稍后重试" : message;
        synchronized (lock) {
            if (!finalized.compareAndSet(false, true)) return;
            terminalKind = "error";
            terminalPayload = msg;
            for (AiUiMessageStreamWriter writer : listeners) {
                writer.error(msg);
                writer.finish("error", null);
                writer.done();
                writer.complete();
            }
            listeners.clear();
            doneSignal.tryEmitEmpty();
        }
    }

    public void finishStopped() {
        synchronized (lock) {
            if (!finalized.compareAndSet(false, true)) return;
            terminalKind = "abort";
            terminalPayload = "已停止生成";
            for (AiUiMessageStreamWriter writer : listeners) {
                writer.abort("已停止生成");
                writer.finish("other", null);
                writer.done();
                writer.complete();
            }
            listeners.clear();
            doneSignal.tryEmitEmpty();
        }
    }

    public Flux<ServerSentEvent<String>> flux(boolean attach) {
        AiUiMessageStreamWriter writer = new AiUiMessageStreamWriter();
        synchronized (lock) {
            writer.start("msg_" + UUID.randomUUID().toString().replace("-", ""),
                    attach ? Map.of("resumed", true) : null);
            writer.data("data-record", Map.of("recordNo", recordNo));
            // 按原顺序回放已发出的单条用例/进度事件（新连接独占一个 writer，不存在多订阅抢流）
            for (BufferedEvent ev : bufferedEvents) {
                writer.data(ev.type, ev.payload);
            }
            if (finalized.get()) {
                emitTerminal(writer);
                writer.complete();
            } else {
                listeners.add(writer);
            }
        }
        Flux<ServerSentEvent<String>> body = writer.stream()
                .doFinally(signal -> {
                    synchronized (lock) {
                        listeners.remove(writer);
                    }
                });
        Flux<ServerSentEvent<String>> ping = Flux.interval(Duration.ofSeconds(15))
                .map(i -> ServerSentEvent.<String>builder().comment("ping").build())
                .takeUntilOther(doneSignal.asMono());
        return Flux.merge(body, ping);
    }

    private void emitTerminal(AiUiMessageStreamWriter writer) {
        if ("result".equals(terminalKind)) {
            writer.data("data-result", terminalPayload);
            writer.finish("stop", null);
        } else if ("abort".equals(terminalKind)) {
            writer.abort(String.valueOf(terminalPayload));
            writer.finish("other", null);
        } else {
            writer.error(String.valueOf(terminalPayload));
            writer.finish("error", null);
        }
        writer.done();
    }

    public void requestStop() {
        stopRequested = true;
        stopSignal.tryEmitEmpty();
    }

    public boolean isStopRequested() {
        return stopRequested;
    }

    public Mono<Void> stopSignal() {
        return stopSignal.asMono();
    }

    public boolean isFinalized() {
        return finalized.get();
    }

    public String rawTextSnapshot() {
        synchronized (lock) {
            return rawText.toString();
        }
    }

    public String getRecordNo() {
        return recordNo;
    }

    public Integer getProjectId() {
        return projectId;
    }

    public Integer getTeamId() {
        return teamId;
    }

    public Integer getUserId() {
        return userId;
    }

    public int getRound() {
        return round;
    }
}
