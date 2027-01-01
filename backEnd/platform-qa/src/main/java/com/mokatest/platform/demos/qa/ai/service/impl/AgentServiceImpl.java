package com.mokatest.platform.demos.qa.ai.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.util.SaResult;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.mokatest.platform.demos.ai.service.AiChatClientProvider;
import com.mokatest.platform.demos.ai.service.AiUsageRecorder;
import com.mokatest.platform.demos.ai.stream.AiUiMessageStreamWriter;
import com.mokatest.platform.demos.config.saTokenConfig.ProjectContextHolder;
import com.mokatest.platform.demos.config.saTokenConfig.TeamContextHolder;
import com.mokatest.platform.demos.exception.BusinessException;
import com.mokatest.platform.demos.qa.ai.dto.AgentCardRequest;
import com.mokatest.platform.demos.qa.ai.dto.AgentCitationView;
import com.mokatest.platform.demos.qa.ai.dto.AgentMessageView;
import com.mokatest.platform.demos.qa.ai.dto.AgentSessionView;
import com.mokatest.platform.demos.qa.ai.dto.AgentToolStepView;
import com.mokatest.platform.demos.qa.ai.dto.ChatRequest;
import com.mokatest.platform.demos.qa.ai.dto.SessionCreateRequest;
import com.mokatest.platform.demos.qa.ai.service.AgentService;
import com.mokatest.platform.demos.qa.ai.stream.AgentStreamRegistry;
import com.mokatest.platform.demos.qa.ai.stream.AgentStreamState;
import com.mokatest.platform.demos.qa.ai.tool.AgentBrowserTools;
import com.mokatest.platform.demos.qa.ai.tool.AgentQueryTools;
import com.mokatest.platform.demos.qa.ai.tool.AgentToolContext;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientAttributes;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.EventType;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionAttributes;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionRepository;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * AI Agent 纯对话实现（Phase 1）。
 *
 * 会话与消息持久化走 Spring AI 官方 Session（AI_SESSION / AI_SESSION_EVENT），
 * 多轮上下文取投影后最近 20 条消息；
 * 流式响应遵循 Vercel UI Message Stream v1，停止与断线恢复通过 {@link AgentStreamRegistry} 协作。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentServiceImpl implements AgentService {

    private static final long CHAT_TIMEOUT_MS = 300_000L;
    private static final int HISTORY_LIMIT = 20;
    private static final int MAX_HISTORY_PAYLOAD_CHARS = 4000;
    private static final int MAX_TOOL_ROUNDS = 8;
    private static final String SYSTEM_PROMPT = loadSystemPrompt();
    private static final String HISTORY_CONTEXT_HEADER =
            "【本轮工具调用与卡片数据（仅作历史上下文参考，不要原样复述）】";

    private static final String META_PROJECT_ID = "projectId";
    private static final String META_USER_ID = "userId";
    private static final String META_TITLE = "title";
    private static final String META_SKILL_SCENE = "skillScene";
    private static final String META_TOOLS_ENABLED = "toolsEnabled";
    private static final String META_UPDATED_AT = "updatedAt";
    private static final String META_DELETED = "deleted";
    private static final String META_RETRY = "retry";
    private static final String META_UI_HIDDEN = "uiHidden";
    private static final String META_FINISH_REASON = "finishReason";
    private static final String META_ERROR_MSG = "errorMsg";
    private static final String META_TOOL_STEPS = "toolSteps";
    private static final String META_THINKING = "thinking";
    private static final String META_CITATIONS = "citations";
    private static final String REASONING_METADATA_KEY = "reasoningContent";

    private static final EventType CARD_EVENT = EventType.of("CARD");
    private static final Set<String> ALLOWED_CARD_TYPES =
            Set.of("casegen-workflow", "review-entry", "api-candidates", "case-draft", "browser-explore",
                    "browser-explore-request");
    private static final Set<String> KNOWLEDGE_PRE_RETRIEVAL_TOOLS = Set.of(
            "start_case_generation", "start_requirement_review", "start_api_case_generation");

    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final SessionService sessionService;
    private final SessionRepository sessionRepository;
    private final AiChatClientProvider chatClientProvider;
    private final AiUsageRecorder usageRecorder;
    private final AgentStreamRegistry registry;
    private final ExecutorService aiExecutor;
    private final ScheduledExecutorService aiScheduler;
    private final AgentQueryTools queryTools;

    @Autowired(required = false)
    private AgentBrowserTools agentBrowserTools;

    @Override
    public SaResult createSession(SessionCreateRequest request) {
        Integer projectId = requireProjectId();
        int userId = StpUtil.getLoginIdAsInt();
        String title = request == null ? null : trimToNull(request.getTitle());

        Map<String, Object> metadata = new HashMap<>();
        metadata.put(META_PROJECT_ID, projectId);
        metadata.put(META_USER_ID, userId);
        metadata.put(SessionAttributes.PRINCIPAL_NAME, String.valueOf(userId));
        metadata.put(META_UPDATED_AT, Instant.now().toString());
        if (title != null) {
            metadata.put(META_TITLE, title);
        }
        Session session = sessionService.create(
                org.springframework.ai.session.CreateSessionRequest.builder().metadata(metadata).build());
        return SaResult.ok().setData(toSessionView(session));
    }

    @Override
    public SaResult listSessions() {
        Integer projectId = requireProjectId();
        List<Session> sessions = sessionService.findByMetadata(META_PROJECT_ID, String.valueOf(projectId));
        List<AgentSessionView> views = sessions.stream()
                .filter(session -> !isDeleted(session))
                .filter(session -> Objects.equals(metaInt(session.metadata(), META_PROJECT_ID), projectId))
                .sorted(Comparator.comparing(AgentServiceImpl::sessionUpdatedAt)
                        .thenComparing(Session::id)
                        .reversed())
                .map(this::toSessionView)
                .toList();
        return SaResult.ok().setData(views);
    }

    @Override
    public SaResult deleteSession(String sessionId) {
        Integer projectId = requireProjectId();
        Session session = requireSession(sessionId, projectId);
        AgentStreamState state = registry.get(session.id());
        if (state != null) {
            finalizeStopped(state);
        }
        updateSessionMetadata(session.id(), metadata -> {
            metadata.put(META_DELETED, true);
            metadata.put(META_UPDATED_AT, Instant.now().toString());
        });
        return SaResult.ok();
    }

    @Override
    public SaResult listMessages(String sessionId) {
        Integer projectId = requireProjectId();
        Session session = requireSession(sessionId, projectId);
        List<AgentMessageView> views = displayEvents(session.id()).stream()
                .filter(event -> !isUiHiddenEvent(event))
                .map(event -> toMessageView(event))
                .toList();
        return SaResult.ok().setData(views);
    }

    @Override
    public SaResult saveCard(String sessionId, AgentCardRequest request) {
        Integer projectId = requireProjectId();
        Session session = requireSession(sessionId, projectId);
        if (request == null || !StringUtils.hasText(request.getCardType())) {
            throw new BusinessException("cardType 不能为空");
        }
        String cardType = request.getCardType().trim();
        if (!ALLOWED_CARD_TYPES.contains(cardType)) {
            throw new BusinessException("不支持的卡片类型");
        }
        String cardId = appendCardEvent(session.id(), request.getMessageId(), cardType, request.getData());
        touchSession(session.id(), null);
        return SaResult.ok("已保存").setData(cardId);
    }

    private String appendCardEvent(String sessionId, String requestedMessageId, String cardType, Object data) {
        String requestedId = StringUtils.hasText(requestedMessageId) ? requestedMessageId.trim() : null;
        String cardId = requestedId != null && findCardEvent(sessionId, requestedId) != null
                ? requestedId
                : newCardId();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("cardId", cardId);
        payload.put("cardType", cardType);
        payload.put("data", data == null ? new LinkedHashMap<>() : data);
        sessionService.appendEvent(SessionEvent.builder()
                .id("cardevt_" + UUID.randomUUID().toString().replace("-", ""))
                .sessionId(sessionId)
                .type(CARD_EVENT)
                .payload(payload)
                .build());
        return cardId;
    }

    @Override
    public Flux<ServerSentEvent<String>> chat(ChatRequest request, HttpServletResponse response) {
        Integer projectId = requireProjectId();
        if (request == null || !StringUtils.hasText(request.getSessionId())) {
            throw new BusinessException("sessionId 不能为空");
        }
        Session session = requireSession(request.getSessionId(), projectId);
        if (registry.isActive(session.id())) {
            throw new BusinessException("该会话正在生成中，请先停止");
        }

        int userId = StpUtil.getLoginIdAsInt();
        Integer teamId = TeamContextHolder.getTeamId();
        boolean retry = Boolean.TRUE.equals(request.getRetry());

        String prompt;
        if (retry) {
            prompt = findLastUserPrompt(session.id());
            if (!StringUtils.hasText(prompt)) {
                throw new BusinessException("没有可重新生成的用户消息");
            }
        } else {
            prompt = resolvePrompt(request);
            if (!StringUtils.hasText(prompt)) {
                throw new BusinessException("消息内容不能为空");
            }
        }

        // 流开始前完成模型配置校验，未配置时按普通 HTTP 错误返回
        ChatClient chatClient = chatClientProvider.getChatClient(projectId);
        ToolCallback[] toolCallbacks = buildToolCallbacks();
        AgentToolContext toolContext = new AgentToolContext(projectId, String.valueOf(userId));

        AiUiMessageStreamWriter writer = new AiUiMessageStreamWriter();
        String messageId = StringUtils.hasText(request.getMessageId())
                ? request.getMessageId()
                : "msg_" + UUID.randomUUID().toString().replace("-", "");
        String textId = "txt_" + UUID.randomUUID().toString().replace("-", "");
        String reasoningId = "rsn_" + UUID.randomUUID().toString().replace("-", "");
        String promptSummary = prompt.length() > 200 ? prompt.substring(0, 200) : prompt;

        AgentStreamState state = new AgentStreamState(session.id(), messageId, textId, reasoningId,
                projectId, teamId, userId, promptSummary, writer);
        // 先占位再落库，避免并发双击两条请求都通过 isActive 校验后重复写入用户事件
        if (registry.register(state) == null) {
            throw new BusinessException("该会话正在生成中，请先停止");
        }

        List<Message> history;
        try {
            String displayCardType = !retry && StringUtils.hasText(request.getDisplayCardType())
                    ? request.getDisplayCardType().trim() : null;
            if (displayCardType != null) {
                if (!ALLOWED_CARD_TYPES.contains(displayCardType)) {
                    throw new BusinessException("不支持的卡片类型");
                }
                appendCardEvent(session.id(), null, displayCardType, request.getDisplayCardData());
            }
            appendUserEvent(session.id(), messageId, prompt, request.getSkillScene(), retry, displayCardType != null);
            boolean needTitle = !retry && !StringUtils.hasText(metaString(session.metadata(), META_TITLE));
            String titleSource = prompt;
            if (displayCardType != null && request.getDisplayCardData() instanceof Map<?, ?> cardDataMap
                    && cardDataMap.get("goal") != null) {
                titleSource = String.valueOf(cardDataMap.get("goal"));
            }
            touchSession(session.id(), needTitle ? summarizeTitle(titleSource) : null);
            history = buildHistory(session.id());
        } catch (RuntimeException e) {
            registry.remove(session.id(), state);
            throw e;
        }

        setSseHeaders(response);
        writer.start(messageId, Map.of("sessionId", session.id()));
        writer.startStep();
        writer.textStart(textId);
        scheduleHeartbeat(state, writer);
        scheduleTimeout(state);

        aiExecutor.execute(() -> runGeneration(state, chatClient, history, toolCallbacks, toolContext));
        return writer.stream().doOnCancel(writer::markDisconnected);
    }

    @Override
    public SaResult stop(String sessionId) {
        Integer projectId = requireProjectId();
        Session session = requireSession(sessionId, projectId);
        AgentStreamState state = registry.get(session.id());
        if (state != null) {
            state.requestStop();
        }
        return SaResult.ok();
    }

    @Override
    public SaResult streamStatus(String sessionId) {
        Integer projectId = requireProjectId();
        Session session = requireSession(sessionId, projectId);
        AgentStreamState state = registry.get(session.id());
        boolean active = state != null && !state.isFinalized();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("active", active);
        if (active) {
            data.put("messageId", state.getMessageId());
        }
        return SaResult.ok().setData(data);
    }

    @Override
    public Flux<ServerSentEvent<String>> resume(String sessionId, HttpServletResponse response) {
        Integer projectId = requireProjectId();
        if (!StringUtils.hasText(sessionId)) {
            throw new BusinessException("sessionId 不能为空");
        }
        Session session = requireSession(sessionId, projectId);
        AgentStreamState state = registry.get(session.id());
        if (state == null || state.isFinalized()) {
            throw new BusinessException("当前会话没有进行中的生成");
        }

        AiUiMessageStreamWriter writer = new AiUiMessageStreamWriter();
        setSseHeaders(response);

        state.switchWriterAndReplay(writer, fullText -> {
            writer.start(state.getMessageId(), Map.of("sessionId", session.id(), "resumed", true));
            writer.startStep();
            String fullReasoning = state.snapshotReasoning();
            if (!fullReasoning.isEmpty()) {
                writer.reasoningStart(state.getReasoningId());
                writer.reasoningDelta(state.getReasoningId(), fullReasoning);
            }
            writer.textStart(state.getTextId());
            if (!fullText.isEmpty()) {
                writer.textDelta(state.getTextId(), fullText);
            }
        });
        scheduleHeartbeat(state, writer);
        return writer.stream().doOnCancel(writer::markDisconnected);
    }

    // ==================== 生成生命周期 ====================

    private void runGeneration(AgentStreamState state, ChatClient chatClient, List<Message> history,
                               ToolCallback[] toolCallbacks, AgentToolContext toolContext) {
        if (state.isFinalized()) {
            return;
        }
        List<Message> messages = new ArrayList<>(history);
        Map<String, ToolCallback> callbacksByName = indexToolCallbacks(toolCallbacks);
        runToolLoop(state, chatClient, messages, toolCallbacks, callbacksByName, toolContext,
                System.currentTimeMillis(), 0);
    }

    private void runToolLoop(AgentStreamState state, ChatClient chatClient, List<Message> messages,
                             ToolCallback[] toolCallbacks, Map<String, ToolCallback> callbacksByName,
                             AgentToolContext toolContext, long startedAt, int roundNumber) {
        if (state.isFinalized()) {
            return;
        }
        if (state.isStopRequested()) {
            finalizeStopped(state);
            return;
        }
        RoundState round = new RoundState();
        try {
            ChatClient.ChatClientRequestSpec requestSpec = chatClient.prompt()
                    .messages(messages)
                    .advisors(advisors -> advisors.param(
                            ChatClientAttributes.TOOL_CALLING_ADVISOR_AUTO_REGISTER.getKey(), false));
            if (toolCallbacks.length > 0) {
                requestSpec.toolCallbacks(toolCallbacks)
                        .toolContext(Map.of(AgentToolContext.KEY, toolContext));
            }
            requestSpec.stream()
                    .chatResponse()
                    .takeUntilOther(state.stopSignal())
                    .subscribe(
                            response -> onChunk(state, round, response),
                            error -> {
                                state.addUsage(round.inputTokens, round.outputTokens, round.modelName);
                                log.error("AI 对话生成失败 sessionId={}", state.getSessionId(), error);
                                finalizeError(state, "生成失败，请稍后重试", error.getMessage(),
                                        System.currentTimeMillis() - startedAt);
                            },
                            () -> onRoundComplete(state, chatClient, messages, toolCallbacks, callbacksByName,
                                    toolContext, startedAt, roundNumber, round)
                    );
        } catch (Exception e) {
            state.addUsage(round.inputTokens, round.outputTokens, round.modelName);
            log.error("AI 对话流启动失败 sessionId={}", state.getSessionId(), e);
            finalizeError(state, "生成失败，请稍后重试", e.getMessage(),
                    System.currentTimeMillis() - startedAt);
        }
    }

    private void onRoundComplete(AgentStreamState state, ChatClient chatClient, List<Message> messages,
                                 ToolCallback[] toolCallbacks, Map<String, ToolCallback> callbacksByName,
                                 AgentToolContext toolContext, long startedAt, int roundNumber, RoundState round) {
        if (state.isFinalized()) {
            return;
        }
        state.addUsage(round.inputTokens, round.outputTokens, round.modelName);
        if (state.isStopRequested()) {
            finalizeStopped(state);
            return;
        }
        List<AssistantMessage.ToolCall> toolCalls = new ArrayList<>(round.toolCalls.values());
        if (toolCalls.isEmpty()) {
            finalizeSuccess(state, System.currentTimeMillis() - startedAt);
            return;
        }
        if (roundNumber >= MAX_TOOL_ROUNDS) {
            finalizeError(state, "工具调用轮次过多，已停止生成", "工具调用轮次超过上限",
                    System.currentTimeMillis() - startedAt);
            return;
        }
        AssistantMessage.Builder<?> assistantBuilder = AssistantMessage.builder().toolCalls(toolCalls);
        if (round.text.length() > 0) {
            assistantBuilder.content(round.text.toString());
        }
        messages.add(assistantBuilder.build());

        List<ToolResponseMessage.ToolResponse> responses = new ArrayList<>(toolCalls.size());
        for (AssistantMessage.ToolCall toolCall : toolCalls) {
            if (state.isFinalized()) {
                return;
            }
            if (state.isStopRequested()) {
                finalizeStopped(state);
                return;
            }
            String result = executeTool(state, toolCall, callbacksByName, toolContext);
            responses.add(new ToolResponseMessage.ToolResponse(toolCall.id(), toolCall.name(), result));
        }
        messages.add(ToolResponseMessage.builder().responses(responses).build());
        runToolLoop(state, chatClient, messages, toolCallbacks, callbacksByName, toolContext,
                startedAt, roundNumber + 1);
    }

    private void onChunk(AgentStreamState state, RoundState round, ChatResponse response) {
        if (response == null || state.isFinalized()) {
            return;
        }
        try {
            if (response.getResult() != null && response.getResult().getOutput() != null) {
                AssistantMessage output = response.getResult().getOutput();
                String reasoning = reasoningOf(output);
                if (StringUtils.hasText(reasoning) && reasoning.length() > round.reasoningLength) {
                    String delta = reasoning.substring(round.reasoningLength);
                    round.reasoningLength = reasoning.length();
                    state.appendReasoningAndSend(delta);
                }
                String text = output.getText();
                if (text != null && !text.isEmpty()) {
                    round.text.append(text);
                    state.appendAndSend(text);
                }
                List<AssistantMessage.ToolCall> toolCalls = output.getToolCalls();
                if (toolCalls != null) {
                    for (AssistantMessage.ToolCall toolCall : toolCalls) {
                        if (toolCall != null && StringUtils.hasText(toolCall.id())) {
                            round.toolCalls.putIfAbsent(toolCall.id(), toolCall);
                        }
                    }
                }
                if (response.getResult().getMetadata() != null
                        && response.getResult().getMetadata().getFinishReason() != null) {
                    state.setFinishReason(response.getResult().getMetadata().getFinishReason());
                }
            }
            ChatResponseMetadata metadata = response.getMetadata();
            if (metadata != null) {
                Usage usage = metadata.getUsage();
                if (usage != null) {
                    round.inputTokens = usage.getPromptTokens();
                    round.outputTokens = usage.getCompletionTokens();
                }
                if (StringUtils.hasText(metadata.getModel())) {
                    round.modelName = metadata.getModel();
                }
            }
        } catch (Exception e) {
            log.warn("AI 对话分片处理失败 sessionId={}: {}", state.getSessionId(), e.getMessage());
        }
    }

    private String executeTool(AgentStreamState state, AssistantMessage.ToolCall toolCall,
                               Map<String, ToolCallback> callbacksByName, AgentToolContext toolContext) {
        long startedAt = System.currentTimeMillis();
        Object input = parseToolInput(toolCall.arguments());
        state.toolInputStart(toolCall.id(), toolCall.name());
        state.toolInputAvailable(toolCall.id(), toolCall.name(), input);

        String result;
        ToolCallback callback = callbacksByName.get(toolCall.name());
        if (callback == null) {
            result = "工具不存在";
        } else {
            try {
                Map<String, Object> toolCtxMap = new HashMap<>();
                toolCtxMap.put(AgentToolContext.KEY, toolContext);
                if (AgentBrowserTools.TOOL_NAME.equals(toolCall.name())) {
                    toolCtxMap.put(AgentBrowserTools.LIVE_TOKEN_KEY, toolCall.id());
                    toolCtxMap.put(AgentBrowserTools.WORKBENCH_BRIDGE_KEY, new AgentBrowserTools.WorkbenchProgressBridge() {
                        @Override
                        public void onInnerStart(String callId, String toolName, Map<String, Object> innerInput) {
                            if (state.isFinalized()) return;
                            state.toolInputStart(callId, toolName);
                            state.toolInputAvailable(callId, toolName, innerInput);
                        }

                        @Override
                        public void onInnerFinish(String callId, String toolName, Map<String, Object> innerInput,
                                                  boolean innerError, String summary, long durationMs) {
                            if (state.isFinalized()) return;
                            Map<String, Object> out = new LinkedHashMap<>();
                            out.put("duration", durationMs);
                            out.put("result", summary == null ? "" : summary);
                            if (innerError) out.put("error", true);
                            state.getWriter().toolOutputAvailable(callId, out);
                        }

                        @Override
                        public boolean isCancelled() {
                            return state.isStopRequested() || state.isFinalized();
                        }
                    });
                }
                result = callback.call(StringUtils.hasText(toolCall.arguments()) ? toolCall.arguments() : "{}",
                        new ToolContext(toolCtxMap));
            } catch (Exception e) {
                log.warn("AI 工具执行失败 tool={} sessionId={}: {}",
                        toolCall.name(), state.getSessionId(), e.getMessage());
                result = "工具 " + toolCall.name() + " 本次调用失败（临时不可用）。";
            }
        }
        if (result == null) {
            result = "";
        }
        boolean error = isToolError(result);
        state.completeTool(toolCall.id(), toolCall.name(), input, result, error,
                System.currentTimeMillis() - startedAt);
        if (!error && ("search_knowledge".equals(toolCall.name())
                || KNOWLEDGE_PRE_RETRIEVAL_TOOLS.contains(toolCall.name()))) {
            emitKnowledgeCitations(state, toolCall.name(), result);
        }
        return result;
    }

    private void emitKnowledgeCitations(AgentStreamState state, String toolName, String result) {
        try {
            JSONArray hits = "search_knowledge".equals(toolName)
                    ? JSON.parseArray(result)
                    : knowledgeHitsOf(result);
            if (hits == null) {
                return;
            }
            for (int i = 0; i < hits.size(); i++) {
                JSONObject hit = hits.getJSONObject(i);
                if (hit == null || !StringUtils.hasText(hit.getString("title"))) {
                    continue;
                }
                state.sourceDocument("doc:" + hit.get("docId"), hit.getString("title"), hit.getString("docType"));
            }
        } catch (Exception e) {
            log.debug("知识库引用解析失败 sessionId={}: {}", state.getSessionId(), e.getMessage());
        }
    }

    private static JSONArray knowledgeHitsOf(String result) {
        if (!StringUtils.hasText(result)) {
            return null;
        }
        JSONObject payload = JSON.parseObject(result);
        return payload == null ? null : payload.getJSONArray("knowledge");
    }

    private static Map<String, ToolCallback> indexToolCallbacks(ToolCallback[] toolCallbacks) {
        Map<String, ToolCallback> map = new LinkedHashMap<>();
        for (ToolCallback callback : toolCallbacks) {
            map.put(callback.getToolDefinition().name(), callback);
        }
        return map;
    }

    private static Object parseToolInput(String arguments) {
        if (!StringUtils.hasText(arguments)) {
            return Map.of();
        }
        try {
            return JSON.parse(arguments);
        } catch (Exception e) {
            return arguments;
        }
    }

    private static boolean isToolError(String result) {
        return result != null && (result.startsWith("{\"error\"")
                || "工具不存在".equals(result)
                || (result.startsWith("工具 ") && result.contains("本次调用失败")));
    }

    private ToolCallback[] buildToolCallbacks() {
        ToolCallback[] base = queryTools.getToolCallbacks();
        if (agentBrowserTools == null) {
            return base;
        }
        ToolCallback[] extra = agentBrowserTools.getToolCallbacks();
        ToolCallback[] combined = new ToolCallback[base.length + extra.length];
        System.arraycopy(base, 0, combined, 0, base.length);
        System.arraycopy(extra, 0, combined, base.length, extra.length);
        return combined;
    }

    private static String loadSystemPrompt() {
        ClassPathResource resource = new ClassPathResource("prompts/agent-system.md");
        try (InputStream inputStream = resource.getInputStream()) {
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8).trim();
        } catch (IOException e) {
            throw new IllegalStateException("加载系统提示词失败：prompts/agent-system.md", e);
        }
    }

    private static String loadBrowserAddonPrompt() {
        ClassPathResource resource = new ClassPathResource("prompts/agent-browser-addon.md");
        try (InputStream inputStream = resource.getInputStream()) {
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8).trim();
        } catch (Exception e) {
            return "用户要求用浏览器验证流程时可调用 run_browser_exploration，必须先有明确 startUrl。";
        }
    }

    /** 取 Spring AI 从模型响应中聚合的推理文本（OpenAI 兼容协议 reasoning_content） */
    private static String reasoningOf(AssistantMessage output) {
        Map<String, Object> metadata = output.getMetadata();
        if (metadata == null) {
            return null;
        }
        Object value = metadata.get(REASONING_METADATA_KEY);
        return value instanceof String text ? text : null;
    }

    private static final class RoundState {
        private final StringBuilder text = new StringBuilder();
        private final Map<String, AssistantMessage.ToolCall> toolCalls = new LinkedHashMap<>();
        private Integer inputTokens;
        private Integer outputTokens;
        private String modelName;
        private int reasoningLength;
    }

    private void finalizeSuccess(AgentStreamState state, long elapsedMs) {
        if (!state.markFinalized()) {
            return;
        }
        state.cancelTimers();
        registry.remove(state.getSessionId(), state);
        String content = state.snapshot();
        String finishReason = mapFinishReason(state.getFinishReason());
        AiUiMessageStreamWriter writer = state.getWriter();
        try {
            state.endReasoning();
            writer.textEnd(state.getTextId());
            writer.finishStep();
            writer.finish(finishReason, null);
            persistAssistantMessage(state.getSessionId(), state.getMessageId(), content, state.snapshotReasoning(),
                    state.snapshotCitations(), null, finishReason, state.snapshotToolSteps());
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
        state.cancelTimers();
        registry.remove(state.getSessionId(), state);
        String content = state.snapshot();
        AiUiMessageStreamWriter writer = state.getWriter();
        try {
            state.endReasoning();
            writer.textEnd(state.getTextId());
            writer.finishStep();
            writer.error(userMessage);
            writer.finish("error", null);
            persistAssistantMessage(state.getSessionId(), state.getMessageId(), content, state.snapshotReasoning(),
                    state.snapshotCitations(), userMessage, "error", state.snapshotToolSteps());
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
        state.cancelTimers();
        registry.remove(state.getSessionId(), state);
        state.requestStop();
        String content = state.snapshot();
        AiUiMessageStreamWriter writer = state.getWriter();
        try {
            state.endReasoning();
            writer.textEnd(state.getTextId());
            writer.abort("user cancelled");
            persistAssistantMessage(state.getSessionId(), state.getMessageId(), content, state.snapshotReasoning(),
                    state.snapshotCitations(), null, "abort", state.snapshotToolSteps());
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
        state.cancelTimers();
        registry.remove(state.getSessionId(), state);
        state.requestStop();
        String content = state.snapshot();
        AiUiMessageStreamWriter writer = state.getWriter();
        try {
            state.endReasoning();
            writer.textEnd(state.getTextId());
            writer.finishStep();
            writer.error("生成超时");
            writer.finish("error", null);
            persistAssistantMessage(state.getSessionId(), state.getMessageId(), content, state.snapshotReasoning(),
                    state.snapshotCitations(), "生成超时", "error", state.snapshotToolSteps());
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

    private void appendUserEvent(String sessionId, String messageId, String prompt,
                                 String skillScene, boolean retry, boolean uiHidden) {
        SessionEvent.Builder builder = SessionEvent.builder()
                .id("usr_" + messageId)
                .sessionId(sessionId)
                .type(EventType.MESSAGE)
                .message(new UserMessage(prompt))
                .metadata(META_RETRY, retry);
        if (StringUtils.hasText(skillScene)) {
            builder.metadata(META_SKILL_SCENE, skillScene);
        }
        if (uiHidden) {
            builder.metadata(META_UI_HIDDEN, true);
        }
        sessionService.appendEvent(builder.build());
    }

    /**
     * 读取历史消息展示用事件：用户/助手消息与卡片事件按发生顺序合并，
     * 同一张卡片的更新事件替换原位置上的旧事件。
     */
    private List<SessionEvent> displayEvents(String sessionId) {
        EventFilter filter = EventFilter.builder()
                .eventTypes(Set.of(EventType.MESSAGE, CARD_EVENT))
                .build();
        List<SessionEvent> events = sessionService.getEvents(sessionId, filter);
        List<SessionEvent> display = new ArrayList<>(events.size());
        for (SessionEvent event : events) {
            if (CARD_EVENT.equals(event.getType())) {
                String cardId = cardIdOf(event);
                int existing = -1;
                for (int i = display.size() - 1; i >= 0; i--) {
                    SessionEvent candidate = display.get(i);
                    if (CARD_EVENT.equals(candidate.getType()) && cardId.equals(cardIdOf(candidate))) {
                        existing = i;
                        break;
                    }
                }
                if (existing >= 0) {
                    display.set(existing, event);
                } else {
                    display.add(event);
                }
                continue;
            }
            if (!event.hasMessage()) {
                continue;
            }
            MessageType messageType = event.getMessageType();
            if (messageType != MessageType.USER && messageType != MessageType.ASSISTANT) {
                continue;
            }
            if (messageType == MessageType.USER && isRetryEvent(event)) {
                for (int i = display.size() - 1; i >= 0; i--) {
                    SessionEvent previous = display.get(i);
                    if (EventType.MESSAGE.equals(previous.getType()) && previous.hasMessage()
                            && previous.getMessageType() == MessageType.ASSISTANT) {
                        display.remove(i);
                        break;
                    }
                }
            }
            display.add(event);
        }
        return display;
    }

    private SessionEvent findCardEvent(String sessionId, String cardId) {
        EventFilter filter = EventFilter.builder()
                .eventTypes(Set.of(CARD_EVENT))
                .build();
        SessionEvent found = null;
        for (SessionEvent event : sessionService.getEvents(sessionId, filter)) {
            if (CARD_EVENT.equals(event.getType()) && cardId.equals(cardIdOf(event))) {
                found = event;
            }
        }
        return found;
    }

    private static String cardIdOf(SessionEvent event) {
        Object cardId = event.getPayload().get("cardId");
        return cardId == null ? event.getId() : String.valueOf(cardId);
    }

    private static String newCardId() {
        return "card_" + UUID.randomUUID().toString().replace("-", "");
    }

    /**
     * 读取投影后的对话事件：重试时追加的用户事件（retry=true）会隐藏它前一条助手回复。
     */
    private List<SessionEvent> projectedEvents(String sessionId) {
        EventFilter filter = EventFilter.builder()
                .eventTypes(Set.of(EventType.MESSAGE))
                .messageTypes(Set.of(MessageType.USER, MessageType.ASSISTANT))
                .build();
        List<SessionEvent> events = sessionService.getEvents(sessionId, filter);
        List<SessionEvent> projected = new ArrayList<>(events.size());
        for (SessionEvent event : events) {
            if (!EventType.MESSAGE.equals(event.getType()) || !event.hasMessage()) {
                continue;
            }
            MessageType messageType = event.getMessageType();
            if (messageType != MessageType.USER && messageType != MessageType.ASSISTANT) {
                continue;
            }
            if (messageType == MessageType.USER && isRetryEvent(event)) {
                if (!projected.isEmpty()
                        && projected.get(projected.size() - 1).getMessageType() == MessageType.ASSISTANT) {
                    projected.remove(projected.size() - 1);
                }
            }
            projected.add(event);
        }
        return projected;
    }

    private static boolean isRetryEvent(SessionEvent event) {
        return Boolean.parseBoolean(String.valueOf(event.getMetadata().get(META_RETRY)));
    }

    private static boolean isUiHiddenEvent(SessionEvent event) {
        return event.getMetadata() != null
                && Boolean.parseBoolean(String.valueOf(event.getMetadata().get(META_UI_HIDDEN)));
    }

    /**
     * 读取最近 HISTORY_LIMIT 条消息所属轮次的展示事件，包含工具调用结果与卡片数据。
     */
    private List<SessionEvent> historyEvents(String sessionId) {
        List<SessionEvent> events = displayEvents(sessionId);
        int messageCount = 0;
        int from = events.size();
        while (from > 0 && messageCount < HISTORY_LIMIT) {
            from--;
            SessionEvent event = events.get(from);
            if (isHistoryMessage(event)) {
                messageCount++;
            }
        }
        // 避免窗口从助手消息中间截断，向前补回该轮的用户消息与卡片
        if (from < events.size() && isAssistantMessage(events.get(from))) {
            while (from > 0) {
                from--;
                SessionEvent previous = events.get(from);
                if (isHistoryMessage(previous) && previous.getMessageType() == MessageType.USER) {
                    break;
                }
            }
        }
        return events.subList(from, events.size());
    }

    private static boolean isHistoryMessage(SessionEvent event) {
        return EventType.MESSAGE.equals(event.getType()) && event.hasMessage()
                && (event.getMessageType() == MessageType.USER || event.getMessageType() == MessageType.ASSISTANT);
    }

    private static boolean isAssistantMessage(SessionEvent event) {
        return EventType.MESSAGE.equals(event.getType()) && event.hasMessage()
                && event.getMessageType() == MessageType.ASSISTANT;
    }

    private List<Message> buildHistory(String sessionId) {
        List<SessionEvent> events = historyEvents(sessionId);
        List<HistoryTurn> turns = new ArrayList<>();
        HistoryTurn current = null;
        for (SessionEvent event : events) {
            if (isHistoryMessage(event) && event.getMessageType() == MessageType.USER) {
                current = new HistoryTurn(event.getMessage().getText());
                turns.add(current);
            } else if (isAssistantMessage(event)) {
                if (current == null) {
                    current = new HistoryTurn(null);
                    turns.add(current);
                }
                current.assistantEvents.add(event);
            } else if (CARD_EVENT.equals(event.getType())) {
                if (current == null) {
                    current = new HistoryTurn(null);
                    turns.add(current);
                }
                current.cardEvents.add(event);
            }
        }
        List<Message> messages = new ArrayList<>();
        messages.add(new SystemMessage(agentBrowserTools != null ? SYSTEM_PROMPT + "\n\n" + loadBrowserAddonPrompt() : SYSTEM_PROMPT));
        for (HistoryTurn turn : turns) {
            if (StringUtils.hasText(turn.userText)) {
                messages.add(new UserMessage(turn.userText));
            }
            String assistantText = renderAssistantHistory(turn);
            if (StringUtils.hasText(assistantText)) {
                messages.add(new AssistantMessage(assistantText));
            }
        }
        return messages;
    }

    private static String renderAssistantHistory(HistoryTurn turn) {
        StringBuilder text = new StringBuilder();
        for (SessionEvent event : turn.assistantEvents) {
            String reply = event.hasMessage() ? event.getMessage().getText() : null;
            if (StringUtils.hasText(reply)) {
                if (text.length() > 0) {
                    text.append("\n\n");
                }
                text.append(reply);
            }
        }
        List<String> contextLines = new ArrayList<>();
        for (SessionEvent event : turn.assistantEvents) {
            for (AgentToolStepView step : readToolSteps(event.getMetadata())) {
                contextLines.add(renderToolStepHistory(step));
            }
        }
        for (SessionEvent event : turn.cardEvents) {
            Map<String, Object> payload = event.getPayload();
            Object cardType = payload.get("cardType");
            Object data = payload.get("data");
            contextLines.add("卡片 " + (cardType == null ? "" : cardType)
                    + " 数据：" + truncateHistoryValue(historyValueText(data)));
        }
        if (!contextLines.isEmpty()) {
            if (text.length() > 0) {
                text.append("\n\n");
            }
            text.append(HISTORY_CONTEXT_HEADER);
            for (String line : contextLines) {
                text.append("\n- ").append(line);
            }
        }
        return text.toString();
    }

    private static String renderToolStepHistory(AgentToolStepView step) {
        StringBuilder line = new StringBuilder("工具调用 ");
        line.append(step.toolName() == null ? "" : step.toolName());
        if (step.error()) {
            line.append("（失败）");
        }
        if (step.input() != null) {
            line.append("，入参：").append(truncateHistoryValue(historyValueText(step.input())));
        }
        if (StringUtils.hasText(step.result())) {
            line.append("，返回：").append(truncateHistoryValue(step.result()));
        }
        return line.toString();
    }

    private static String historyValueText(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof String text) {
            return text;
        }
        try {
            return JSON.toJSONString(value);
        } catch (Exception e) {
            return String.valueOf(value);
        }
    }

    private static String truncateHistoryValue(String value) {
        if (value == null || value.length() <= MAX_HISTORY_PAYLOAD_CHARS) {
            return value == null ? "" : value;
        }
        return value.substring(0, MAX_HISTORY_PAYLOAD_CHARS)
                + "…（已截断，共" + value.length() + "字符）";
    }

    private static final class HistoryTurn {
        private final String userText;
        private final List<SessionEvent> assistantEvents = new ArrayList<>();
        private final List<SessionEvent> cardEvents = new ArrayList<>();

        private HistoryTurn(String userText) {
            this.userText = userText;
        }
    }

    private String findLastUserPrompt(String sessionId) {
        List<SessionEvent> events = projectedEvents(sessionId);
        for (int i = events.size() - 1; i >= 0; i--) {
            SessionEvent event = events.get(i);
            if (event.hasMessage() && event.getMessageType() == MessageType.USER) {
                return event.getMessage().getText();
            }
        }
        return null;
    }

    private void persistAssistantMessage(String sessionId, String messageId, String content, String thinking,
                                         List<Map<String, Object>> citations,
                                         String errorMsg, String finishReason,
                                         List<Map<String, Object>> toolSteps) {
        String text = content == null ? "" : content;
        try {
            if (StringUtils.hasText(text) || StringUtils.hasText(thinking) || !citations.isEmpty()
                    || errorMsg != null || !toolSteps.isEmpty()) {
                SessionEvent.Builder builder = SessionEvent.builder()
                        .id(messageId)
                        .sessionId(sessionId)
                        .type(EventType.MESSAGE)
                        .message(new AssistantMessage(text));
                if (StringUtils.hasText(finishReason)) {
                    builder.metadata(META_FINISH_REASON, finishReason);
                }
                if (errorMsg != null) {
                    builder.metadata(META_ERROR_MSG, errorMsg);
                }
                if (StringUtils.hasText(thinking)) {
                    builder.metadata(META_THINKING, thinking);
                }
                if (!toolSteps.isEmpty()) {
                    builder.metadata(META_TOOL_STEPS, toolSteps);
                }
                if (!citations.isEmpty()) {
                    builder.metadata(META_CITATIONS, citations);
                }
                sessionService.appendEvent(builder.build());
            }
            touchSession(sessionId, null);
        } catch (Exception e) {
            log.warn("AI 助手消息落库失败 sessionId={}: {}", sessionId, e.getMessage());
        }
    }

    private Session requireSession(String sessionId, Integer projectId) {
        if (!StringUtils.hasText(sessionId)) {
            throw new BusinessException("sessionId 不能为空");
        }
        Session session = sessionService.findById(sessionId);
        if (session == null || isDeleted(session)
                || !Objects.equals(metaInt(session.metadata(), META_PROJECT_ID), projectId)) {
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

    private void touchSession(String sessionId, String title) {
        updateSessionMetadata(sessionId, metadata -> {
            metadata.put(META_UPDATED_AT, Instant.now().toString());
            if (title != null) {
                metadata.put(META_TITLE, title);
            }
        });
    }

    private void updateSessionMetadata(String sessionId, Consumer<Map<String, Object>> mutator) {
        Session session = sessionRepository.findById(sessionId);
        if (session == null) {
            return;
        }
        Map<String, Object> metadata = new HashMap<>(session.metadata());
        mutator.accept(metadata);
        sessionRepository.save(Session.builder()
                .id(session.id())
                .createdAt(session.createdAt())
                .expiresAt(session.expiresAt())
                .metadata(metadata)
                .build());
    }

    private AgentSessionView toSessionView(Session session) {
        Map<String, Object> metadata = session.metadata();
        Instant updatedAt = parseInstant(metaString(metadata, META_UPDATED_AT));
        return new AgentSessionView(
                session.id(),
                metaInt(metadata, META_PROJECT_ID),
                metaInt(metadata, META_USER_ID),
                metaString(metadata, META_TITLE),
                metaString(metadata, META_SKILL_SCENE),
                metaInt(metadata, META_TOOLS_ENABLED),
                formatInstant(session.createdAt()),
                formatInstant(updatedAt != null ? updatedAt : session.createdAt()),
                0,
                null);
    }

    private AgentMessageView toMessageView(SessionEvent event) {
        if (CARD_EVENT.equals(event.getType())) {
            Map<String, Object> payload = event.getPayload();
            Map<String, Object> content = new LinkedHashMap<>();
            content.put("cardType", payload.get("cardType"));
            content.put("data", payload.get("data") == null ? new LinkedHashMap<>() : payload.get("data"));
            return new AgentMessageView(
                    cardIdOf(event),
                    event.getSessionId(),
                    "card",
                    JSON.toJSONString(content),
                    null,
                    null,
                    null,
                    null,
                    null,
                    formatInstant(event.getTimestamp()),
                    List.of(),
                    List.of());
        }
        String role = event.getMessageType() == MessageType.USER ? "user" : "assistant";
        return new AgentMessageView(
                event.getId(),
                event.getSessionId(),
                role,
                event.getMessage().getText(),
                metaString(event.getMetadata(), META_THINKING),
                null,
                null,
                metaString(event.getMetadata(), META_SKILL_SCENE),
                metaString(event.getMetadata(), META_ERROR_MSG),
                formatInstant(event.getTimestamp()),
                readToolSteps(event.getMetadata()),
                readCitations(event.getMetadata()));
    }

    private static List<AgentToolStepView> readToolSteps(Map<String, Object> metadata) {
        Object raw = metadata.get(META_TOOL_STEPS);
        if (!(raw instanceof List<?> items) || items.isEmpty()) {
            return List.of();
        }
        List<AgentToolStepView> steps = new ArrayList<>(items.size());
        for (Object item : items) {
            if (item instanceof Map<?, ?> map) {
                steps.add(new AgentToolStepView(
                        map.get("toolCallId") == null ? null : String.valueOf(map.get("toolCallId")),
                        map.get("toolName") == null ? null : String.valueOf(map.get("toolName")),
                        map.get("input"),
                        map.get("result") == null ? null : String.valueOf(map.get("result")),
                        Boolean.TRUE.equals(map.get("error"))));
            }
        }
        return steps;
    }

    private static List<AgentCitationView> readCitations(Map<String, Object> metadata) {
        Object raw = metadata.get(META_CITATIONS);
        if (!(raw instanceof List<?> items) || items.isEmpty()) {
            return List.of();
        }
        List<AgentCitationView> citations = new ArrayList<>(items.size());
        for (Object item : items) {
            if (item instanceof Map<?, ?> map) {
                citations.add(new AgentCitationView(
                        map.get("sourceId") == null ? null : String.valueOf(map.get("sourceId")),
                        map.get("title") == null ? null : String.valueOf(map.get("title")),
                        map.get("docType") == null ? null : String.valueOf(map.get("docType"))));
            }
        }
        return citations;
    }

    private static boolean isDeleted(Session session) {
        return Boolean.parseBoolean(String.valueOf(session.metadata().get(META_DELETED)));
    }

    private static Instant sessionUpdatedAt(Session session) {
        Instant updatedAt = parseInstant(metaString(session.metadata(), META_UPDATED_AT));
        return updatedAt != null ? updatedAt : session.createdAt();
    }

    private static Instant parseInstant(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return Instant.parse(value);
        } catch (Exception e) {
            return null;
        }
    }

    private static String formatInstant(Instant instant) {
        if (instant == null) {
            return null;
        }
        return TIME_FORMATTER.format(LocalDateTime.ofInstant(instant, ZoneId.systemDefault()));
    }

    private static String metaString(Map<String, Object> metadata, String key) {
        Object value = metadata.get(key);
        return value == null ? null : String.valueOf(value);
    }

    private static Integer metaInt(Map<String, Object> metadata, String key) {
        Object value = metadata.get(key);
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.valueOf(String.valueOf(value));
        } catch (NumberFormatException e) {
            return null;
        }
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

    private void scheduleTimeout(AgentStreamState state) {
        state.setTimeout(aiScheduler.schedule(() -> finalizeTimeout(state),
                CHAT_TIMEOUT_MS, TimeUnit.MILLISECONDS));
    }

    private static void setSseHeaders(HttpServletResponse response) {
        response.setHeader("x-vercel-ai-ui-message-stream", "v1");
        response.setHeader("Cache-Control", "no-cache, no-transform");
        response.setHeader("X-Accel-Buffering", "no");
        response.setContentType("text/event-stream;charset=UTF-8");
    }
}
