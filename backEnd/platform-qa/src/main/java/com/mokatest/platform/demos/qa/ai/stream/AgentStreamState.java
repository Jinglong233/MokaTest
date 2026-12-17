package com.mokatest.platform.demos.qa.ai.stream;

import com.mokatest.platform.demos.ai.stream.AiUiMessageStreamWriter;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 单次对话生成的运行时状态：累积文本供断线恢复、持有当前 SSE 写入器与停止信号。
 */
public class AgentStreamState {

    private final String sessionId;
    private final String messageId;
    private final String textId;
    private final String reasoningId;
    private final Integer projectId;
    private final Integer teamId;
    private final Integer userId;
    private final String promptSummary;

    private final StringBuilder buffer = new StringBuilder();
    private final StringBuilder reasoningBuffer = new StringBuilder();
    private boolean reasoningStarted = false;
    private final List<Map<String, Object>> toolSteps = new ArrayList<>();
    private final List<Map<String, Object>> citations = new ArrayList<>();
    private final java.util.Set<String> citedSources = new java.util.LinkedHashSet<>();
    private final AtomicBoolean finalized = new AtomicBoolean(false);
    private final Sinks.Empty<Void> stopSignal = Sinks.empty();

    private volatile AiUiMessageStreamWriter writer;
    private volatile ScheduledFuture<?> heartbeat;
    private volatile ScheduledFuture<?> timeout;
    private volatile boolean stopRequested = false;
    private volatile Integer inputTokens;
    private volatile Integer outputTokens;
    private volatile String modelName;
    private volatile String finishReason;

    public AgentStreamState(String sessionId, String messageId, String textId, String reasoningId,
                            Integer projectId, Integer teamId, Integer userId,
                            String promptSummary, AiUiMessageStreamWriter writer) {
        this.sessionId = sessionId;
        this.messageId = messageId;
        this.textId = textId;
        this.reasoningId = reasoningId;
        this.projectId = projectId;
        this.teamId = teamId;
        this.userId = userId;
        this.promptSummary = promptSummary;
        this.writer = writer;
    }

    public synchronized String snapshot() {
        return buffer.toString();
    }

    /** 增量落缓冲并发送，缓冲与写入器在同一把锁内，避免恢复切换时丢帧/重帧 */
    public synchronized void appendAndSend(String text) {
        buffer.append(text);
        writer.textDelta(textId, text);
    }

    public synchronized String snapshotReasoning() {
        return reasoningBuffer.toString();
    }

    /** 推理增量落缓冲并发送；首次发送时开启 reasoning-start 帧 */
    public synchronized void appendReasoningAndSend(String delta) {
        if (!reasoningStarted) {
            reasoningStarted = true;
            writer.reasoningStart(reasoningId);
        }
        reasoningBuffer.append(delta);
        writer.reasoningDelta(reasoningId, delta);
    }

    /** 结束推理块；未产生过推理时不发帧 */
    public synchronized void endReasoning() {
        if (reasoningStarted) {
            writer.reasoningEnd(reasoningId);
        }
    }

    /** 发送知识库引用帧；同一文档只发一次，并记录来源供历史回放 */
    public synchronized void sourceDocument(String sourceId, String title, String docType) {
        String key = sourceId != null ? sourceId : title;
        if (title != null && key != null && citedSources.add(key)) {
            Map<String, Object> citation = new LinkedHashMap<>();
            citation.put("sourceId", sourceId);
            citation.put("title", title);
            if (docType != null) {
                citation.put("docType", docType);
            }
            citations.add(citation);
            writer.sourceDocument(sourceId, title, docType);
        }
    }

    public synchronized List<Map<String, Object>> snapshotCitations() {
        return List.copyOf(citations);
    }

    /** 发送工具调用开始帧 */
    public synchronized void toolInputStart(String toolCallId, String toolName) {
        writer.toolInputStart(toolCallId, toolName);
    }

    /** 发送工具入参帧 */
    public synchronized void toolInputAvailable(String toolCallId, String toolName, Object input) {
        writer.toolInputAvailable(toolCallId, toolName, input);
    }

    /**
     * 记录已完成的工具步骤并发送结果帧：步骤与帧在同一把锁内，
     * 保证落库顺序与实时输出一致。
     */
    public synchronized void completeTool(String toolCallId, String toolName, Object input,
                                          String result, boolean error, long durationMs) {
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("duration", durationMs);
        if (error) {
            output.put("error", true);
        }
        output.put("result", result);
        writer.toolOutputAvailable(toolCallId, output);

        Map<String, Object> step = new LinkedHashMap<>();
        step.put("toolCallId", toolCallId);
        step.put("toolName", toolName);
        step.put("input", input);
        step.put("result", result);
        step.put("error", error);
        toolSteps.add(step);
    }

    public synchronized List<Map<String, Object>> snapshotToolSteps() {
        return List.copyOf(toolSteps);
    }

    /**
     * 恢复连接：在与增量相同的锁内切换写入器并回放全量快照，
     * 保证回放帧先于后续增量到达新连接。
     */
    public synchronized void switchWriterAndReplay(AiUiMessageStreamWriter newWriter,
                                                   java.util.function.Consumer<String> replay) {
        String full = buffer.toString();
        AiUiMessageStreamWriter old = this.writer;
        this.writer = newWriter;
        if (old != null) {
            old.markDisconnected();
        }
        replay.accept(full);
    }

    /** 注册心跳；恢复连接时替换旧心跳 */
    public void setHeartbeat(ScheduledFuture<?> heartbeat) {
        ScheduledFuture<?> old = this.heartbeat;
        this.heartbeat = heartbeat;
        if (old != null) {
            old.cancel(false);
        }
    }

    /** 注册生成超时任务；重复设置取消旧任务 */
    public void setTimeout(ScheduledFuture<?> timeout) {
        ScheduledFuture<?> old = this.timeout;
        this.timeout = timeout;
        if (old != null) {
            old.cancel(false);
        }
    }

    public void cancelTimers() {
        cancelHeartbeat();
        ScheduledFuture<?> timeoutFuture = this.timeout;
        this.timeout = null;
        if (timeoutFuture != null) {
            timeoutFuture.cancel(false);
        }
    }

    public void cancelHeartbeat() {
        ScheduledFuture<?> hb = this.heartbeat;
        this.heartbeat = null;
        if (hb != null) {
            hb.cancel(false);
        }
    }

    /** 停止信号：订阅时用 takeUntilOther 挂上，发出后模型流被取消并以下游 onComplete 结束 */
    public Mono<Void> stopSignal() {
        return stopSignal.asMono();
    }

    /** 请求停止：置停止标志并发出停止信号；重复调用无副作用 */
    public void requestStop() {
        stopRequested = true;
        stopSignal.tryEmitEmpty();
    }

    /** 首个终态处理者返回 true，其余返回 false（保证只落一条终态） */
    public boolean markFinalized() {
        return finalized.compareAndSet(false, true);
    }

    public boolean isFinalized() {
        return finalized.get();
    }

    public boolean isStopRequested() {
        return stopRequested;
    }

    public synchronized void addUsage(Integer inputTokens, Integer outputTokens, String modelName) {
        if (inputTokens != null) {
            this.inputTokens = (this.inputTokens == null ? 0 : this.inputTokens) + inputTokens;
        }
        if (outputTokens != null) {
            this.outputTokens = (this.outputTokens == null ? 0 : this.outputTokens) + outputTokens;
        }
        if (modelName != null) {
            this.modelName = modelName;
        }
    }

    public String getSessionId() {
        return sessionId;
    }

    public String getMessageId() {
        return messageId;
    }

    public String getTextId() {
        return textId;
    }

    public String getReasoningId() {
        return reasoningId;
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

    public String getPromptSummary() {
        return promptSummary;
    }

    public AiUiMessageStreamWriter getWriter() {
        return writer;
    }

    public Integer getInputTokens() {
        return inputTokens;
    }

    public Integer getOutputTokens() {
        return outputTokens;
    }

    public String getModelName() {
        return modelName;
    }

    public String getFinishReason() {
        return finishReason;
    }

    public void setFinishReason(String finishReason) {
        this.finishReason = finishReason;
    }
}
