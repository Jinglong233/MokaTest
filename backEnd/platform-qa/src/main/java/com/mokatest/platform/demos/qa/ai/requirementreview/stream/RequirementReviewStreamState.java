package com.mokatest.platform.demos.qa.ai.requirementreview.stream;

import com.alibaba.fastjson.JSON;
import org.springframework.http.codec.ServerSentEvent;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 单次需求评审运行的流式状态：持有 SSE 输出与停止信号。
 * 事件缓冲用于断线后重放，最终问题列表和评审状态以数据库为准。
 */
public class RequirementReviewStreamState {

    private final String reviewNo;
    private final Integer projectId;
    private final Integer teamId;
    private final Integer userId;
    private final Sinks.Many<ServerSentEvent<String>> sink = Sinks.many().replay().all();
    private final Sinks.Empty<Void> stopSignal = Sinks.empty();
    private final AtomicBoolean finalized = new AtomicBoolean(false);
    private volatile boolean stopRequested;

    public RequirementReviewStreamState(String reviewNo, Integer projectId, Integer teamId, Integer userId) {
        this.reviewNo = reviewNo;
        this.projectId = projectId;
        this.teamId = teamId;
        this.userId = userId;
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

    public String getReviewNo() {
        return reviewNo;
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

    public Map<String, Object> recordEvent() {
        return Map.of("reviewNo", reviewNo);
    }
}
