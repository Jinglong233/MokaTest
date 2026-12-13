package com.mokatest.platform.demos.qa.ai.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.util.SaResult;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.mokatest.platform.demos.ai.config.ModelManager;
import com.mokatest.platform.demos.ai.service.AiUsageRecorder;
import com.mokatest.platform.demos.ai.stream.AiUiMessageStreamWriter;
import com.mokatest.platform.demos.config.saTokenConfig.ProjectContextHolder;
import com.mokatest.platform.demos.config.saTokenConfig.TeamContextHolder;
import com.mokatest.platform.demos.exception.BusinessException;
import com.mokatest.platform.demos.qa.ai.dto.ChatRequest;
import com.mokatest.platform.demos.qa.ai.dto.SessionCreateRequest;
import com.mokatest.platform.demos.qa.ai.service.AgentService;
import com.mokatest.platform.demos.qa.ai.stream.AgentStreamRegistry;
import com.mokatest.platform.demos.qa.ai.stream.AgentStreamState;
import com.mokatest.platform.demos.qa.domain.AgentMessage;
import com.mokatest.platform.demos.qa.domain.AgentSession;
import com.mokatest.platform.demos.qa.mapper.AgentMessageMapper;
import com.mokatest.platform.demos.qa.mapper.AgentSessionMapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.Disposable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * AI Agent 纯对话实现（Phase 1）。
 *
 * 多轮上下文直接读取 ai_chat_message 最近 20 条；
 * 流式响应遵循 Vercel UI Message Stream v1，停止与断线恢复通过 {@link AgentStreamRegistry} 协作。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentServiceImpl implements AgentService {

    private static final long CHAT_TIMEOUT_MS = 300_000L;
    private static final int HISTORY_LIMIT = 20;
    private static final String SYSTEM_PROMPT =
            "你是 MokaTest 测试平台的 AI 助手。回答要准确、简洁，优先给出可执行的建议；涉及测试场景时从测试设计角度分析。";

    private final AgentSessionMapper sessionMapper;
    private final AgentMessageMapper messageMapper;
    private final ModelManager modelManager;
    private final AiUsageRecorder usageRecorder;
    private final AgentStreamRegistry registry;
    private final ExecutorService aiExecutor;
    private final ScheduledExecutorService aiScheduler;

    @Override
    public SaResult createSession(SessionCreateRequest request) {
        Integer projectId = requireProjectId();
        AgentSession session = new AgentSession();
        session.setProjectId(projectId);
        session.setUserId(StpUtil.getLoginIdAsInt());
        session.setTitle(request == null ? null : trimToNull(request.getTitle()));
        session.setIsDeleted(0);
        session.setCreateTime(new Date());
        session.setUpdateTime(new Date());
        sessionMapper.insert(session);
        return SaResult.ok().setData(session);
    }

    @Override
    public SaResult listSessions() {
        Integer projectId = requireProjectId();
        LambdaQueryWrapper<AgentSession> qw = new LambdaQueryWrapper<>();
        qw.eq(AgentSession::getProjectId, projectId)
                .eq(AgentSession::getIsDeleted, 0)
                .orderByDesc(AgentSession::getUpdateTime)
                .orderByDesc(AgentSession::getId);
        return SaResult.ok().setData(sessionMapper.selectList(qw));
    }

    @Override
    public SaResult deleteSession(Long sessionId) {
        Integer projectId = requireProjectId();
        AgentSession session = requireSession(sessionId, projectId);
        AgentStreamState state = registry.get(session.getId());
        if (state != null) {
            finalizeStopped(state);
        }
        AgentSession patch = new AgentSession();
        patch.setId(session.getId());
        patch.setIsDeleted(1);
        patch.setDeletedAt(new Date());
        sessionMapper.updateById(patch);
        return SaResult.ok();
    }

    @Override
    public SaResult listMessages(Long sessionId) {
        Integer projectId = requireProjectId();
        AgentSession session = requireSession(sessionId, projectId);
        LambdaQueryWrapper<AgentMessage> qw = new LambdaQueryWrapper<>();
        qw.eq(AgentMessage::getSessionId, session.getId())
                .orderByAsc(AgentMessage::getId);
        return SaResult.ok().setData(messageMapper.selectList(qw));
    }

    @Override
    public SseEmitter chat(ChatRequest request, HttpServletResponse response) {
        Integer projectId = requireProjectId();
        if (request == null || request.getSessionId() == null) {
            throw new BusinessException("sessionId 不能为空");
        }
        AgentSession session = requireSession(request.getSessionId(), projectId);
        if (registry.isActive(session.getId())) {
            throw new BusinessException("该会话正在生成中，请先停止");
        }

        int userId = StpUtil.getLoginIdAsInt();
        Integer teamId = TeamContextHolder.getTeamId();
        boolean retry = Boolean.TRUE.equals(request.getRetry());

        String prompt;
        AgentMessage lastUser = null;
        if (retry) {
            lastUser = findLastUserMessage(session.getId());
            if (lastUser == null || !StringUtils.hasText(lastUser.getContent())) {
                throw new BusinessException("没有可重新生成的用户消息");
            }
            prompt = lastUser.getContent();
        } else {
            prompt = resolvePrompt(request);
            if (!StringUtils.hasText(prompt)) {
                throw new BusinessException("消息内容不能为空");
            }
        }

        // 流开始前完成模型配置校验，未配置时按普通 HTTP 错误返回
        OpenAiChatModel chatModel = modelManager.getChatModel(projectId);

        SseEmitter emitter = new SseEmitter(CHAT_TIMEOUT_MS);
        AiUiMessageStreamWriter writer = new AiUiMessageStreamWriter(emitter);
        String messageId = StringUtils.hasText(request.getMessageId())
                ? request.getMessageId()
                : "msg_" + UUID.randomUUID().toString().replace("-", "");
        String textId = "txt_" + UUID.randomUUID().toString().replace("-", "");
        String promptSummary = prompt.length() > 200 ? prompt.substring(0, 200) : prompt;

        AgentStreamState state = new AgentStreamState(session.getId(), messageId, textId,
                projectId, teamId, userId, promptSummary, writer);
        // 先占位再落库，避免并发双击两条请求都通过 isActive 校验后重复插入用户消息
        if (registry.register(state) == null) {
            throw new BusinessException("该会话正在生成中，请先停止");
        }

        List<Message> history;
        try {
            if (retry) {
                LambdaQueryWrapper<AgentMessage> del = new LambdaQueryWrapper<>();
                del.eq(AgentMessage::getSessionId, session.getId())
                        .gt(AgentMessage::getId, lastUser.getId());
                messageMapper.delete(del);
                touchSession(session.getId(), null);
            } else {
                AgentMessage userMessage = new AgentMessage();
                userMessage.setSessionId(session.getId());
                userMessage.setRole("user");
                userMessage.setContent(prompt);
                userMessage.setSkillScene(request.getSkillScene());
                userMessage.setCreateTime(new Date());
                messageMapper.insert(userMessage);
                if (!StringUtils.hasText(session.getTitle())) {
                    touchSession(session.getId(), summarizeTitle(prompt));
                } else {
                    touchSession(session.getId(), null);
                }
            }
            history = buildHistory(session.getId());
        } catch (RuntimeException e) {
            registry.remove(session.getId(), state);
            throw e;
        }

        setSseHeaders(response);
        emitter.onTimeout(() -> finalizeTimeout(state));
        emitter.onError(e -> writer.markDisconnected());
        emitter.onCompletion(() -> writer.markDisconnected());

        writer.start(messageId, Map.of("sessionId", session.getId()));
        writer.startStep();
        writer.textStart(textId);
        scheduleHeartbeat(state, writer);

        aiExecutor.execute(() -> runGeneration(state, chatModel, history));
        return emitter;
    }

    @Override
    public SaResult stop(Long sessionId) {
        Integer projectId = requireProjectId();
        AgentSession session = requireSession(sessionId, projectId);
        AgentStreamState state = registry.get(session.getId());
        if (state != null) {
            finalizeStopped(state);
        }
        return SaResult.ok();
    }

    @Override
    public SaResult streamStatus(Long sessionId) {
        Integer projectId = requireProjectId();
        AgentSession session = requireSession(sessionId, projectId);
        AgentStreamState state = registry.get(session.getId());
        boolean active = state != null && !state.isFinalized();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("active", active);
        if (active) {
            data.put("messageId", state.getMessageId());
        }
        return SaResult.ok().setData(data);
    }

    @Override
    public SseEmitter resume(Long sessionId, HttpServletResponse response) {
        Integer projectId = requireProjectId();
        if (sessionId == null) {
            throw new BusinessException("sessionId 不能为空");
        }
        AgentSession session = requireSession(sessionId, projectId);
        AgentStreamState state = registry.get(session.getId());
        if (state == null || state.isFinalized()) {
            throw new BusinessException("当前会话没有进行中的生成");
        }

        SseEmitter emitter = new SseEmitter(CHAT_TIMEOUT_MS);
        AiUiMessageStreamWriter writer = new AiUiMessageStreamWriter(emitter);
        setSseHeaders(response);
        emitter.onTimeout(() -> finalizeTimeout(state));
        emitter.onError(e -> writer.markDisconnected());
        emitter.onCompletion(() -> writer.markDisconnected());

        state.switchWriterAndReplay(writer, fullText -> {
            writer.start(state.getMessageId(), Map.of("sessionId", session.getId(), "resumed", true));
            writer.startStep();
            writer.textStart(state.getTextId());
            if (!fullText.isEmpty()) {
                writer.textDelta(state.getTextId(), fullText);
            }
        });
        scheduleHeartbeat(state, writer);
        return emitter;
    }

    // ==================== 生成生命周期 ====================

    private void runGeneration(AgentStreamState state, OpenAiChatModel chatModel, List<Message> history) {
        if (state.isFinalized()) {
            return;
        }
        long startedAt = System.currentTimeMillis();
        Disposable disposable;
        try {
            disposable = chatModel.stream(new Prompt(history)).subscribe(
                    response -> onChunk(state, response),
                    error -> {
                        log.error("AI 对话生成失败 sessionId={}", state.getSessionId(), error);
                        finalizeError(state, "生成失败，请稍后重试", error.getMessage(),
                                System.currentTimeMillis() - startedAt);
                    },
                    () -> finalizeSuccess(state, System.currentTimeMillis() - startedAt)
            );
        } catch (Exception e) {
            log.error("AI 对话流启动失败 sessionId={}", state.getSessionId(), e);
            finalizeError(state, "生成失败，请稍后重试", e.getMessage(),
                    System.currentTimeMillis() - startedAt);
            return;
        }
        state.setDisposable(disposable);
        if (state.isStopRequested() && !state.isFinalized()) {
            finalizeStopped(state);
        }
    }

    private void onChunk(AgentStreamState state, ChatResponse response) {
        if (response == null || state.isFinalized()) {
            return;
        }
        try {
            String text = response.getResult() == null || response.getResult().getOutput() == null
                    ? null
                    : response.getResult().getOutput().getText();
            if (text != null && !text.isEmpty()) {
                state.appendAndSend(text);
            }
            ChatResponseMetadata metadata = response.getMetadata();
            if (metadata != null) {
                Usage usage = metadata.getUsage();
                if (usage != null) {
                    state.setUsage(usage.getPromptTokens(), usage.getCompletionTokens(), metadata.getModel());
                } else if (metadata.getModel() != null) {
                    state.setUsage(state.getInputTokens(), state.getOutputTokens(), metadata.getModel());
                }
            }
            if (response.getResult() != null && response.getResult().getMetadata() != null
                    && response.getResult().getMetadata().getFinishReason() != null) {
                state.setFinishReason(response.getResult().getMetadata().getFinishReason());
            }
        } catch (Exception e) {
            log.warn("AI 对话分片处理失败 sessionId={}: {}", state.getSessionId(), e.getMessage());
        }
    }

    private void finalizeSuccess(AgentStreamState state, long elapsedMs) {
        if (!state.markFinalized()) {
            return;
        }
        state.cancelHeartbeat();
        registry.remove(state.getSessionId(), state);
        String content = state.snapshot();
        String finishReason = mapFinishReason(state.getFinishReason());
        AiUiMessageStreamWriter writer = state.getWriter();
        try {
            writer.textEnd(state.getTextId());
            writer.finishStep();
            writer.finish(finishReason, null);
            persistAssistantMessage(state.getSessionId(), content, null);
            usageRecorder.record(state.getProjectId(), state.getTeamId(), state.getUserId(),
                    AiUsageRecorder.SCENE_AGENT_CHAT, state.getModelName(),
                    state.getInputTokens(), state.getOutputTokens(),
                    finishReason, elapsedMs, true, null, state.getPromptSummary());
        } finally {
            writer.done();
            writer.complete();
        }
    }

    private void finalizeError(AgentStreamState state, String userMessage, String detail, long elapsedMs) {
        if (!state.markFinalized()) {
            return;
        }
        state.cancelHeartbeat();
        registry.remove(state.getSessionId(), state);
        String content = state.snapshot();
        AiUiMessageStreamWriter writer = state.getWriter();
        try {
            writer.textEnd(state.getTextId());
            writer.finishStep();
            writer.error(userMessage);
            writer.finish("error", null);
            persistAssistantMessage(state.getSessionId(), content, userMessage);
            usageRecorder.record(state.getProjectId(), state.getTeamId(), state.getUserId(),
                    AiUsageRecorder.SCENE_AGENT_CHAT, state.getModelName(),
                    state.getInputTokens(), state.getOutputTokens(),
                    "error", elapsedMs, false, detail, state.getPromptSummary());
        } finally {
            writer.done();
            writer.complete();
        }
    }

    private void finalizeStopped(AgentStreamState state) {
        if (!state.markFinalized()) {
            return;
        }
        state.cancelHeartbeat();
        registry.remove(state.getSessionId(), state);
        state.requestStop();
        String content = state.snapshot();
        AiUiMessageStreamWriter writer = state.getWriter();
        try {
            writer.textEnd(state.getTextId());
            writer.abort("user cancelled");
            persistAssistantMessage(state.getSessionId(), content, null);
            usageRecorder.record(state.getProjectId(), state.getTeamId(), state.getUserId(),
                    AiUsageRecorder.SCENE_AGENT_CHAT, state.getModelName(),
                    state.getInputTokens(), state.getOutputTokens(),
                    "abort", 0, true, null, state.getPromptSummary());
        } finally {
            writer.done();
            writer.complete();
        }
    }

    private void finalizeTimeout(AgentStreamState state) {
        if (!state.markFinalized()) {
            return;
        }
        state.cancelHeartbeat();
        registry.remove(state.getSessionId(), state);
        state.requestStop();
        String content = state.snapshot();
        AiUiMessageStreamWriter writer = state.getWriter();
        try {
            writer.textEnd(state.getTextId());
            writer.finishStep();
            writer.error("生成超时");
            writer.finish("error", null);
            persistAssistantMessage(state.getSessionId(), content, "生成超时");
            usageRecorder.record(state.getProjectId(), state.getTeamId(), state.getUserId(),
                    AiUsageRecorder.SCENE_AGENT_CHAT, state.getModelName(),
                    state.getInputTokens(), state.getOutputTokens(),
                    "timeout", 0, false, "生成超时", state.getPromptSummary());
        } finally {
            writer.done();
            writer.complete();
        }
    }

    // ==================== 会话与上下文 ====================

    private List<Message> buildHistory(Long sessionId) {
        LambdaQueryWrapper<AgentMessage> qw = new LambdaQueryWrapper<>();
        qw.eq(AgentMessage::getSessionId, sessionId)
                .in(AgentMessage::getRole, List.of("user", "assistant"))
                .orderByDesc(AgentMessage::getId)
                .last("LIMIT " + HISTORY_LIMIT);
        List<AgentMessage> rows = messageMapper.selectList(qw);
        Collections.reverse(rows);

        List<Message> messages = new ArrayList<>();
        messages.add(new SystemMessage(SYSTEM_PROMPT));
        for (AgentMessage row : rows) {
            if (!StringUtils.hasText(row.getContent())) {
                continue;
            }
            if ("user".equals(row.getRole())) {
                messages.add(new UserMessage(row.getContent()));
            } else if ("assistant".equals(row.getRole())) {
                messages.add(new AssistantMessage(row.getContent()));
            }
        }
        return messages;
    }

    private AgentMessage findLastUserMessage(Long sessionId) {
        LambdaQueryWrapper<AgentMessage> qw = new LambdaQueryWrapper<>();
        qw.eq(AgentMessage::getSessionId, sessionId)
                .eq(AgentMessage::getRole, "user")
                .orderByDesc(AgentMessage::getId)
                .last("LIMIT 1");
        return messageMapper.selectOne(qw);
    }

    private void persistAssistantMessage(Long sessionId, String content, String errorMsg) {
        if (!StringUtils.hasText(content) && errorMsg == null) {
            return;
        }
        try {
            AgentMessage assistant = new AgentMessage();
            assistant.setSessionId(sessionId);
            assistant.setRole("assistant");
            assistant.setContent(content);
            assistant.setErrorMsg(errorMsg);
            assistant.setCreateTime(new Date());
            messageMapper.insert(assistant);
            touchSession(sessionId, null);
        } catch (Exception e) {
            log.warn("AI 助手消息落库失败 sessionId={}: {}", sessionId, e.getMessage());
        }
    }

    private AgentSession requireSession(Long sessionId, Integer projectId) {
        if (sessionId == null) {
            throw new BusinessException("sessionId 不能为空");
        }
        AgentSession session = sessionMapper.selectById(sessionId);
        if (session == null || Integer.valueOf(1).equals(session.getIsDeleted())
                || !Objects.equals(session.getProjectId(), projectId)) {
            throw new BusinessException("会话不存在");
        }
        return session;
    }

    private Integer requireProjectId() {
        Integer projectId = ProjectContextHolder.getProjectId();
        if (projectId == null) {
            throw new BusinessException("缺少项目上下文");
        }
        return projectId;
    }

    private void touchSession(Long sessionId, String title) {
        AgentSession patch = new AgentSession();
        patch.setId(sessionId);
        patch.setTitle(title);
        patch.setUpdateTime(new Date());
        sessionMapper.updateById(patch);
    }

    private static String resolvePrompt(ChatRequest request) {
        if (request.getMessages() != null) {
            for (int i = request.getMessages().size() - 1; i >= 0; i--) {
                ChatRequest.UiMessage message = request.getMessages().get(i);
                if (message == null || !"user".equals(message.getRole()) || message.getParts() == null) {
                    continue;
                }
                StringBuilder sb = new StringBuilder();
                for (ChatRequest.UiPart part : message.getParts()) {
                    if (part != null && "text".equals(part.getType()) && part.getText() != null) {
                        sb.append(part.getText());
                    }
                }
                if (StringUtils.hasText(sb.toString())) {
                    return sb.toString();
                }
            }
        }
        return request.getMessage();
    }

    private static String summarizeTitle(String prompt) {
        String oneLine = prompt.replaceAll("\\s+", " ").trim();
        return oneLine.length() <= 30 ? oneLine : oneLine.substring(0, 30);
    }

    private static String mapFinishReason(String reason) {
        if (!StringUtils.hasText(reason)) {
            return "stop";
        }
        switch (reason.toLowerCase()) {
            case "stop":
                return "stop";
            case "length":
                return "length";
            case "content_filter":
                return "content-filter";
            case "tool_calls":
            case "function_call":
                return "tool-calls";
            default:
                return "other";
        }
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private void scheduleHeartbeat(AgentStreamState state, AiUiMessageStreamWriter writer) {
        state.setHeartbeat(aiScheduler.scheduleAtFixedRate(writer::ping, 15, 15, TimeUnit.SECONDS));
    }

    private static void setSseHeaders(HttpServletResponse response) {
        response.setHeader("x-vercel-ai-ui-message-stream", "v1");
        response.setHeader("Cache-Control", "no-cache, no-transform");
        response.setHeader("X-Accel-Buffering", "no");
        response.setContentType("text/event-stream;charset=UTF-8");
    }
}
