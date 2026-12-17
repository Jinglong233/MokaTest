package com.mokatest.platform.demos.qa.ai.casegen.stream;

import com.alibaba.fastjson.JSON;
import org.springframework.http.codec.ServerSentEvent;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 单次用例生成运行的流式状态：持有 SSE 输出、停止信号和当前测试点信息。
 * 事件缓冲用于断线后重放，最终草稿和任务状态以数据库为准。
 */
public class AiCaseGenStreamState {

    public static final String KIND_POINTS = "POINTS";
    public static final String KIND_CASES = "CASES";

    private final String recordNo;
    private final String kind;
    private final String targetTpId;
    private final Integer projectId;
    private final Integer teamId;
    private final Integer userId;
    private final Sinks.Many<ServerSentEvent<String>> sink = Sinks.many().replay().all();
    private final Sinks.Empty<Void> stopSignal = Sinks.empty();
    private final AtomicBoolean finalized = new AtomicBoolean(false);
    private volatile boolean stopRequested;
    private volatile String currentTpId;

    public AiCaseGenStreamState(String recordNo, String kind, String targetTpId,
                                Integer projectId, Integer teamId, Integer userId) {
        this.recordNo = recordNo;
        this.kind = kind;
        this.targetTpId = targetTpId;
        this.projectId = projectId;
        this.teamId = teamId;
        this.userId = userId;
        this.currentTpId = targetTpId;
    }

    public void emit(String event, String data) {
        sink.tryEmitNext(ServerSentEvent.builder(data == null ? "" : data).event(event).build());
    }

    public void emitJson(String event, Object data) {
        emit(event, data == null ? "{}" : JSON.toJSONString(data));
    }

    public void emitDelta(String text) {
        if (text != null && !text.isEmpty()) {
            emit("delta", JSON.toJSONString(text));
        }
    }

    public Flux<ServerSentEvent<String>> flux() {
        return sink.asFlux();
    }

    public Mono<Void> stopSignal() {
        return stopSignal.asMono();
    }

    public void requestStop() {
        stopRequested = true;
        stopSignal.tryEmitEmpty();
    }

    public boolean isStopRequested() {
        return stopRequested;
    }

    public boolean markFinalized() {
        return finalized.compareAndSet(false, true);
    }

    public boolean isFinalized() {
        return finalized.get();
    }

    public void complete() {
        sink.tryEmitComplete();
    }

    public String getRecordNo() {
        return recordNo;
    }

    public String getKind() {
        return kind;
    }

    public String getTargetTpId() {
        return targetTpId;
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

    public String getCurrentTpId() {
        return currentTpId;
    }

    public void setCurrentTpId(String currentTpId) {
        this.currentTpId = currentTpId;
    }

    public Map<String, Object> recordEvent() {
        return Map.of("recordNo", recordNo);
    }
}
