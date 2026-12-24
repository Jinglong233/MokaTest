package com.mokatest.platform.demos.qa.ai.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.alibaba.fastjson.JSON;
import com.mokatest.platform.demos.ai.service.AiChatClientProvider;
import com.mokatest.platform.demos.ai.service.AiUsageRecorder;
import com.mokatest.platform.demos.config.GlobalExceptionHandler;
import com.mokatest.platform.demos.config.saTokenConfig.ProjectContextHolder;
import com.mokatest.platform.demos.qa.ai.service.impl.AgentServiceImpl;
import com.mokatest.platform.demos.qa.ai.stream.AgentStreamRegistry;
import com.mokatest.platform.demos.qa.ai.stream.AgentStreamState;
import com.mokatest.platform.demos.qa.ai.tool.AgentQueryTools;
import com.mokatest.platform.demos.qa.ai.tool.AgentToolContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.EventType;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionRepository;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.support.SessionEventCodec;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import reactor.core.publisher.Flux;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledExecutorService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AgentControllerSseTest {

    private static final String SESSION_ID = "sess-7f3c2a1b";

    private SessionService sessionService;
    private SessionRepository sessionRepository;
    private AiChatClientProvider chatClientProvider;
    private AiUsageRecorder usageRecorder;
    private AgentStreamRegistry registry;
    private ExecutorService executor;
    private AgentQueryTools queryTools;
    private MockMvc mockMvc;
    private final List<SessionEvent> events = new ArrayList<>();

    @BeforeEach
    void setUp() {
        sessionService = mock(SessionService.class);
        sessionRepository = mock(SessionRepository.class);
        chatClientProvider = mock(AiChatClientProvider.class);
        usageRecorder = mock(AiUsageRecorder.class);
        executor = mock(ExecutorService.class);
        doAnswer(invocation -> {
            ((Runnable) invocation.getArgument(0)).run();
            return null;
        }).when(executor).execute(any(Runnable.class));

        registry = new AgentStreamRegistry();
        queryTools = mock(AgentQueryTools.class);
        when(queryTools.getToolCallbacks()).thenReturn(new ToolCallback[0]);
        AgentServiceImpl service = new AgentServiceImpl(sessionService, sessionRepository, chatClientProvider,
                usageRecorder, registry, executor, mock(ScheduledExecutorService.class), queryTools);
        mockMvc = MockMvcBuilders.standaloneSetup(new AgentController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        ProjectContextHolder.setProjectId(1);

        Map<String, Object> metadata = new HashMap<>();
        metadata.put("projectId", 1);
        metadata.put("userId", 7);
        metadata.put("title", "会话标题");
        metadata.put("updatedAt", Instant.now().toString());
        metadata.put("principalName", "7");
        Session session = Session.builder()
                .id(SESSION_ID)
                .createdAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(3600))
                .metadata(metadata)
                .build();
        when(sessionService.findById(SESSION_ID)).thenReturn(session);
        when(sessionRepository.findById(SESSION_ID)).thenReturn(session);
        when(sessionRepository.save(any(Session.class))).thenAnswer(invocation -> invocation.getArgument(0));
        doAnswer(invocation -> {
            events.add(invocation.getArgument(0));
            return null;
        }).when(sessionService).appendEvent(any(SessionEvent.class));
        when(sessionService.getEvents(anyString(), any(EventFilter.class)))
                .thenAnswer(invocation -> new ArrayList<>(events));
    }

    @AfterEach
    void tearDown() {
        ProjectContextHolder.clear();
    }

    @Test
    void chatStreamsV1FramesAndPersistsAssistant() throws Exception {
        OpenAiChatModel chatModel = mock(OpenAiChatModel.class);
        when(chatModel.getOptions()).thenReturn(OpenAiChatOptions.builder().model("test-model").build());
        when(chatClientProvider.getChatClient(1)).thenReturn(ChatClient.create(chatModel));
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(
                chunk("你"), chunk("好"), finishChunk()));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsInt).thenReturn(7);

            MvcResult result = mockMvc.perform(post("/qa/ai/agent/chat")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"sessionId\":\"" + SESSION_ID + "\",\"message\":\"你好\"}"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("x-vercel-ai-ui-message-stream", "v1"))
                    .andExpect(request().asyncStarted())
                    .andReturn();

            mockMvc.perform(asyncDispatch(result))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("\"type\":\"start\"")))
                    .andExpect(content().string(containsString("\"type\":\"text-delta\"")))
                    .andExpect(content().string(containsString("\"delta\":\"你\"")))
                    .andExpect(content().string(containsString("\"type\":\"finish\"")))
                    .andExpect(content().string(containsString("\"finishReason\":\"stop\"")))
                    .andExpect(content().string(containsString("[DONE]")));
        }

        verify(sessionService, times(2)).appendEvent(any(SessionEvent.class));
        assertThat(events).hasSize(2);
        assertThat(events.get(0).getMessageType()).isEqualTo(MessageType.USER);
        assertThat(events.get(0).getMessage().getText()).isEqualTo("你好");
        SessionEvent assistantEvent = events.get(1);
        assertThat(assistantEvent.getMessageType()).isEqualTo(MessageType.ASSISTANT);
        assertThat(assistantEvent.getMessage().getText()).isEqualTo("你好");
        assertThat(assistantEvent.getMetadata().get("finishReason")).isEqualTo("stop");
        assertThat(assistantEvent.getId()).startsWith("msg_");

        verify(usageRecorder).record(eq(1), any(), eq(7), eq(AiUsageRecorder.SCENE_AGENT_CHAT),
                any(), any(), any(), eq("stop"), anyLong(), eq(true), any(), anyString());

        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(promptCaptor.capture());
        assertThat(promptCaptor.getValue().getInstructions())
                .anyMatch(message -> "你好".equals(message.getText()));
    }

    @Test
    void stopCancelsStreamAndWritesAbortFrame() throws Exception {
        OpenAiChatModel chatModel = mock(OpenAiChatModel.class);
        when(chatModel.getOptions()).thenReturn(OpenAiChatOptions.builder().model("test-model").build());
        when(chatClientProvider.getChatClient(1)).thenReturn(ChatClient.create(chatModel));
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(chunk("你")).concatWith(Flux.never()));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsInt).thenReturn(7);

            MvcResult result = mockMvc.perform(post("/qa/ai/agent/chat")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"sessionId\":\"" + SESSION_ID + "\",\"message\":\"你好\"}"))
                    .andExpect(status().isOk())
                    .andExpect(request().asyncStarted())
                    .andReturn();

            long deadline = System.currentTimeMillis() + 3000;
            while (System.currentTimeMillis() < deadline) {
                AgentStreamState state = registry.get(SESSION_ID);
                if (state != null && "你".equals(state.snapshot())) {
                    break;
                }
                Thread.sleep(20);
            }

            mockMvc.perform(post("/qa/ai/agent/chat/stop")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"sessionId\":\"" + SESSION_ID + "\"}"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("\"code\":200")));

            mockMvc.perform(asyncDispatch(result))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("\"delta\":\"你\"")))
                    .andExpect(content().string(containsString("\"type\":\"abort\"")))
                    .andExpect(content().string(containsString("user cancelled")))
                    .andExpect(content().string(containsString("[DONE]")));
        }

        verify(sessionService, times(2)).appendEvent(any(SessionEvent.class));
        assertThat(events).hasSize(2);
        SessionEvent assistantEvent = events.get(1);
        assertThat(assistantEvent.getMessageType()).isEqualTo(MessageType.ASSISTANT);
        assertThat(assistantEvent.getMessage().getText()).isEqualTo("你");
        assertThat(assistantEvent.getMetadata().get("finishReason")).isEqualTo("abort");
        verify(usageRecorder).record(eq(1), any(), eq(7), eq(AiUsageRecorder.SCENE_AGENT_CHAT),
                any(), any(), any(), eq("abort"), anyLong(), eq(true), any(), anyString());
    }

    @Test
    void missingModelConfigFailsBeforeOpeningStream() throws Exception {
        when(chatClientProvider.getChatClient(1)).thenThrow(
                new com.mokatest.platform.demos.exception.BusinessException("AI 对话模型未配置"));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsInt).thenReturn(7);

            mockMvc.perform(post("/qa/ai/agent/chat")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"sessionId\":\"" + SESSION_ID + "\",\"message\":\"你好\"}"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("AI 对话模型未配置")));
        }

        verify(sessionService, never()).appendEvent(any(SessionEvent.class));
    }

    @Test
    void retryHidesPreviousAssistantReplyInMessagesAndHistory() throws Exception {
        events.add(messageEvent("usr_1", SESSION_ID, MessageType.USER, "原问题", null));
        events.add(messageEvent("msg_1", SESSION_ID, MessageType.ASSISTANT, "旧回复", "stop"));

        OpenAiChatModel chatModel = mock(OpenAiChatModel.class);
        when(chatModel.getOptions()).thenReturn(OpenAiChatOptions.builder().model("test-model").build());
        when(chatClientProvider.getChatClient(1)).thenReturn(ChatClient.create(chatModel));
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(chunk("新回复"), finishChunk()));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsInt).thenReturn(7);

            MvcResult result = mockMvc.perform(post("/qa/ai/agent/chat")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"sessionId\":\"" + SESSION_ID + "\",\"retry\":true}"))
                    .andExpect(status().isOk())
                    .andExpect(request().asyncStarted())
                    .andReturn();
            mockMvc.perform(asyncDispatch(result))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("\"finishReason\":\"stop\"")));

            mockMvc.perform(get("/qa/ai/agent/session/" + SESSION_ID + "/messages"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("原问题")))
                    .andExpect(content().string(containsString("新回复")))
                    .andExpect(content().string(not(containsString("旧回复"))));
        }

        SessionEvent retryUserEvent = events.stream()
                .filter(event -> event.getMessageType() == MessageType.USER)
                .filter(event -> "usr_".equals(event.getId().substring(0, 4)))
                .reduce((first, second) -> second)
                .orElseThrow();
        assertThat(retryUserEvent.getMetadata().get("retry")).isEqualTo(true);

        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(promptCaptor.capture());
        assertThat(promptCaptor.getValue().getInstructions())
                .anyMatch(message -> "原问题".equals(message.getText()))
                .noneMatch(message -> "旧回复".equals(message.getText()));
    }

    @Test
    void toolCallRoundStreamsToolFramesAndFeedsResultBack() throws Exception {
        ToolCallback callback = mock(ToolCallback.class);
        when(callback.getToolDefinition()).thenReturn(
                new DefaultToolDefinition("search_requirements", "搜索需求", "{}"));
        when(callback.call(eq("{\"keyword\":\"登录\"}"), any(ToolContext.class))).thenReturn("[{\"id\":1}]");
        when(queryTools.getToolCallbacks()).thenReturn(new ToolCallback[]{callback});

        OpenAiChatModel chatModel = mock(OpenAiChatModel.class);
        when(chatModel.getOptions()).thenReturn(OpenAiChatOptions.builder().model("test-model").build());
        when(chatClientProvider.getChatClient(1)).thenReturn(ChatClient.create(chatModel));
        AssistantMessage.ToolCall toolCall = new AssistantMessage.ToolCall(
                "call_1", "function", "search_requirements", "{\"keyword\":\"登录\"}");
        ChatResponse toolCallResponse = new ChatResponse(List.of(new Generation(
                AssistantMessage.builder().toolCalls(List.of(toolCall)).build(),
                ChatGenerationMetadata.builder().finishReason("tool_calls").build())));
        when(chatModel.stream(any(Prompt.class))).thenReturn(
                Flux.just(toolCallResponse),
                Flux.just(chunk("找到 1 条需求"), finishChunk()));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsInt).thenReturn(7);

            MvcResult result = mockMvc.perform(post("/qa/ai/agent/chat")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"sessionId\":\"" + SESSION_ID + "\",\"message\":\"查登录需求\"}"))
                    .andExpect(status().isOk())
                    .andExpect(request().asyncStarted())
                    .andReturn();

            mockMvc.perform(asyncDispatch(result))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("\"type\":\"tool-input-start\"")))
                    .andExpect(content().string(containsString("\"type\":\"tool-input-available\"")))
                    .andExpect(content().string(containsString("\"type\":\"tool-output-available\"")))
                    .andExpect(content().string(containsString("\"toolCallId\":\"call_1\"")))
                    .andExpect(content().string(containsString("\"toolName\":\"search_requirements\"")))
                    .andExpect(content().string(containsString("\"result\":\"[{\\\"id\\\":1}]\"")))
                    .andExpect(content().string(containsString("\"delta\":\"找到 1 条需求\"")))
                    .andExpect(content().string(containsString("\"finishReason\":\"stop\"")));

            mockMvc.perform(get("/qa/ai/agent/session/" + SESSION_ID + "/messages"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("\"toolSteps\":[{")))
                    .andExpect(content().string(containsString("\"toolCallId\":\"call_1\"")))
                    .andExpect(content().string(containsString("\"toolName\":\"search_requirements\"")))
                    .andExpect(content().string(containsString("\"keyword\":\"登录\"")))
                    .andExpect(content().string(containsString("\"result\":\"[{\\\"id\\\":1}]\"")))
                    .andExpect(content().string(containsString("\"error\":false")));
        }

        ArgumentCaptor<ToolContext> contextCaptor = ArgumentCaptor.forClass(ToolContext.class);
        verify(callback).call(eq("{\"keyword\":\"登录\"}"), contextCaptor.capture());
        assertThat(contextCaptor.getValue().getContext().get(AgentToolContext.KEY))
                .isEqualTo(new AgentToolContext(1, "7"));

        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel, times(2)).stream(promptCaptor.capture());
        var secondRound = promptCaptor.getAllValues().get(1).getInstructions();
        assertThat(secondRound).anyMatch(message -> message instanceof AssistantMessage assistant
                && assistant.getToolCalls().stream().anyMatch(call -> "call_1".equals(call.id())));
        ToolResponseMessage toolResponse = secondRound.stream()
                .filter(ToolResponseMessage.class::isInstance)
                .map(ToolResponseMessage.class::cast)
                .findFirst()
                .orElseThrow();
        assertThat(toolResponse.getResponses()).hasSize(1);
        assertThat(toolResponse.getResponses().get(0).id()).isEqualTo("call_1");
        assertThat(toolResponse.getResponses().get(0).name()).isEqualTo("search_requirements");
        assertThat(toolResponse.getResponses().get(0).responseData()).isEqualTo("[{\"id\":1}]");

        SessionEvent assistantEvent = events.get(events.size() - 1);
        assertThat(assistantEvent.getMessageType()).isEqualTo(MessageType.ASSISTANT);
        assertThat(assistantEvent.getMessage().getText()).isEqualTo("找到 1 条需求");
        assertThat(assistantEvent.getMetadata().get("finishReason")).isEqualTo("stop");
        List<?> toolSteps = (List<?>) assistantEvent.getMetadata().get("toolSteps");
        assertThat(toolSteps).hasSize(1);
        Map<?, ?> step = (Map<?, ?>) toolSteps.get(0);
        assertThat(step.get("toolCallId")).isEqualTo("call_1");
        assertThat(step.get("toolName")).isEqualTo("search_requirements");
        assertThat(step.get("result")).isEqualTo("[{\"id\":1}]");
        assertThat(step.get("error")).isEqualTo(false);
        assertThat(((Map<?, ?>) step.get("input")).get("keyword")).isEqualTo("登录");
    }

    @Test
    void stopAfterToolPersistsToolStepsWithEmptyAssistantContent() throws Exception {
        ToolCallback callback = mock(ToolCallback.class);
        when(callback.getToolDefinition()).thenReturn(
                new DefaultToolDefinition("search_requirements", "搜索需求", "{}"));
        when(callback.call(eq("{\"keyword\":\"登录\"}"), any(ToolContext.class))).thenReturn("[]");
        when(queryTools.getToolCallbacks()).thenReturn(new ToolCallback[]{callback});

        OpenAiChatModel chatModel = mock(OpenAiChatModel.class);
        when(chatModel.getOptions()).thenReturn(OpenAiChatOptions.builder().model("test-model").build());
        when(chatClientProvider.getChatClient(1)).thenReturn(ChatClient.create(chatModel));
        AssistantMessage.ToolCall toolCall = new AssistantMessage.ToolCall(
                "call_1", "function", "search_requirements", "{\"keyword\":\"登录\"}");
        ChatResponse toolCallResponse = new ChatResponse(List.of(new Generation(
                AssistantMessage.builder().toolCalls(List.of(toolCall)).build(),
                ChatGenerationMetadata.builder().finishReason("tool_calls").build())));
        when(chatModel.stream(any(Prompt.class))).thenReturn(
                Flux.just(toolCallResponse),
                Flux.never());

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsInt).thenReturn(7);

            MvcResult result = mockMvc.perform(post("/qa/ai/agent/chat")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"sessionId\":\"" + SESSION_ID + "\",\"message\":\"查登录需求\"}"))
                    .andExpect(status().isOk())
                    .andExpect(request().asyncStarted())
                    .andReturn();

            long deadline = System.currentTimeMillis() + 3000;
            while (System.currentTimeMillis() < deadline) {
                AgentStreamState state = registry.get(SESSION_ID);
                if (state != null && state.snapshotToolSteps().size() == 1) {
                    break;
                }
                Thread.sleep(20);
            }

            mockMvc.perform(post("/qa/ai/agent/chat/stop")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"sessionId\":\"" + SESSION_ID + "\"}"))
                    .andExpect(status().isOk());

            mockMvc.perform(asyncDispatch(result))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("\"type\":\"abort\"")));
        }

        SessionEvent assistantEvent = events.get(events.size() - 1);
        assertThat(assistantEvent.getMessageType()).isEqualTo(MessageType.ASSISTANT);
        assertThat(assistantEvent.getMessage().getText()).isEmpty();
        assertThat(assistantEvent.getMetadata().get("finishReason")).isEqualTo("abort");
        List<?> toolSteps = (List<?>) assistantEvent.getMetadata().get("toolSteps");
        assertThat(toolSteps).hasSize(1);
        Map<?, ?> step = (Map<?, ?>) toolSteps.get(0);
        assertThat(step.get("toolName")).isEqualTo("search_requirements");
        assertThat(step.get("result")).isEqualTo("[]");
    }

    @Test
    void searchApisToolOutputForwardsResultForCandidateCard() throws Exception {
        ToolCallback callback = mock(ToolCallback.class);
        when(callback.getToolDefinition()).thenReturn(
                new DefaultToolDefinition("search_apis", "搜索接口", "{}"));
        when(callback.call(eq("{\"keyword\":\"登录\"}"), any(ToolContext.class)))
                .thenReturn("[{\"id\":3,\"name\":\"登录\",\"method\":\"POST\",\"path\":\"/login\"}]");
        when(queryTools.getToolCallbacks()).thenReturn(new ToolCallback[]{callback});

        OpenAiChatModel chatModel = mock(OpenAiChatModel.class);
        when(chatModel.getOptions()).thenReturn(OpenAiChatOptions.builder().model("test-model").build());
        when(chatClientProvider.getChatClient(1)).thenReturn(ChatClient.create(chatModel));
        AssistantMessage.ToolCall toolCall = new AssistantMessage.ToolCall(
                "call_api", "function", "search_apis", "{\"keyword\":\"登录\"}");
        ChatResponse toolCallResponse = new ChatResponse(List.of(new Generation(
                AssistantMessage.builder().toolCalls(List.of(toolCall)).build(),
                ChatGenerationMetadata.builder().finishReason("tool_calls").build())));
        when(chatModel.stream(any(Prompt.class))).thenReturn(
                Flux.just(toolCallResponse),
                Flux.just(chunk("请选择接口"), finishChunk()));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsInt).thenReturn(7);

            MvcResult result = mockMvc.perform(post("/qa/ai/agent/chat")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"sessionId\":\"" + SESSION_ID + "\",\"message\":\"给登录接口生成用例\"}"))
                    .andExpect(status().isOk())
                    .andExpect(request().asyncStarted())
                    .andReturn();

            mockMvc.perform(asyncDispatch(result))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("\"toolName\":\"search_apis\"")))
                    .andExpect(content().string(containsString("\"result\":\"[{")))
                    .andExpect(content().string(containsString("\"delta\":\"请选择接口\"")))
                    .andExpect(content().string(containsString("\"finishReason\":\"stop\"")));
        }

        SessionEvent assistantEvent = events.get(events.size() - 1);
        List<?> toolSteps = (List<?>) assistantEvent.getMetadata().get("toolSteps");
        assertThat(toolSteps).hasSize(1);
        assertThat(((Map<?, ?>) toolSteps.get(0)).get("result"))
                .isEqualTo("[{\"id\":3,\"name\":\"登录\",\"method\":\"POST\",\"path\":\"/login\"}]");
    }

    @Test
    void startCaseGenerationToolOutputForwardsRequirementEntryCardResult() throws Exception {
        ToolCallback callback = mock(ToolCallback.class);
        when(callback.getToolDefinition()).thenReturn(
                new DefaultToolDefinition("start_case_generation", "打开用例生成入口", "{}"));
        when(callback.call(eq("{\"requirementId\":8}"), any(ToolContext.class)))
                .thenReturn("{\"mode\":\"casegen\",\"requirementId\":8,\"reqCode\":\"REQ-8\","
                        + "\"title\":\"支付需求\",\"caseCount\":5}");
        when(queryTools.getToolCallbacks()).thenReturn(new ToolCallback[]{callback});

        OpenAiChatModel chatModel = mock(OpenAiChatModel.class);
        when(chatModel.getOptions()).thenReturn(OpenAiChatOptions.builder().model("test-model").build());
        when(chatClientProvider.getChatClient(1)).thenReturn(ChatClient.create(chatModel));
        AssistantMessage.ToolCall toolCall = new AssistantMessage.ToolCall(
                "call_gen", "function", "start_case_generation", "{\"requirementId\":8}");
        ChatResponse toolCallResponse = new ChatResponse(List.of(new Generation(
                AssistantMessage.builder().toolCalls(List.of(toolCall)).build(),
                ChatGenerationMetadata.builder().finishReason("tool_calls").build())));
        when(chatModel.stream(any(Prompt.class))).thenReturn(
                Flux.just(toolCallResponse),
                Flux.just(chunk("请点击卡片前往用例生成页面"), finishChunk()));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsInt).thenReturn(7);

            MvcResult result = mockMvc.perform(post("/qa/ai/agent/chat")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"sessionId\":\"" + SESSION_ID + "\",\"message\":\"给支付需求生成用例\"}"))
                    .andExpect(status().isOk())
                    .andExpect(request().asyncStarted())
                    .andReturn();

            mockMvc.perform(asyncDispatch(result))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("\"toolName\":\"start_case_generation\"")))
                    .andExpect(content().string(containsString("\\\"mode\\\":\\\"casegen\\\"")))
                    .andExpect(content().string(containsString("\\\"requirementId\\\":8")))
                    .andExpect(content().string(containsString("\"delta\":\"请点击卡片前往用例生成页面\"")))
                    .andExpect(content().string(containsString("\"finishReason\":\"stop\"")));
        }

        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel, times(2)).stream(promptCaptor.capture());
        ToolResponseMessage toolResponse = promptCaptor.getAllValues().get(1).getInstructions().stream()
                .filter(ToolResponseMessage.class::isInstance)
                .map(ToolResponseMessage.class::cast)
                .findFirst()
                .orElseThrow();
        assertThat(toolResponse.getResponses().get(0).responseData()).contains("\"mode\":\"casegen\"");
    }

    @Test
    void startCaseGenerationEmitsAndPersistsPreRetrievedKnowledgeCitations() throws Exception {
        ToolCallback callback = mock(ToolCallback.class);
        when(callback.getToolDefinition()).thenReturn(
                new DefaultToolDefinition("start_case_generation", "打开用例生成入口", "{}"));
        when(callback.call(eq("{\"requirementId\":8}"), any(ToolContext.class)))
                .thenReturn("{\"mode\":\"casegen\",\"requirementId\":8,\"reqCode\":\"REQ-8\","
                        + "\"title\":\"支付需求\",\"caseCount\":5,\"knowledge\":[{"
                        + "\"chunkId\":1,\"docId\":12,\"title\":\"身份证业务规则\","
                        + "\"docType\":\"MD\",\"chunkIndex\":0,\"chunkText\":\"校验规则\",\"similarity\":0.9}]}");
        when(queryTools.getToolCallbacks()).thenReturn(new ToolCallback[]{callback});

        OpenAiChatModel chatModel = mock(OpenAiChatModel.class);
        when(chatModel.getOptions()).thenReturn(OpenAiChatOptions.builder().model("test-model").build());
        when(chatClientProvider.getChatClient(1)).thenReturn(ChatClient.create(chatModel));
        AssistantMessage.ToolCall toolCall = new AssistantMessage.ToolCall(
                "call_gen", "function", "start_case_generation", "{\"requirementId\":8}");
        ChatResponse toolCallResponse = new ChatResponse(List.of(new Generation(
                AssistantMessage.builder().toolCalls(List.of(toolCall)).build(),
                ChatGenerationMetadata.builder().finishReason("tool_calls").build())));
        when(chatModel.stream(any(Prompt.class))).thenReturn(
                Flux.just(toolCallResponse),
                Flux.just(chunk("请点击卡片前往用例生成页面"), finishChunk()));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsInt).thenReturn(7);

            MvcResult result = mockMvc.perform(post("/qa/ai/agent/chat")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"sessionId\":\"" + SESSION_ID + "\",\"message\":\"给支付需求生成用例\"}"))
                    .andExpect(status().isOk())
                    .andExpect(request().asyncStarted())
                    .andReturn();

            mockMvc.perform(asyncDispatch(result))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("\"type\":\"source-document\"")))
                    .andExpect(content().string(containsString("\"sourceId\":\"doc:12\"")))
                    .andExpect(content().string(containsString("\"title\":\"身份证业务规则\"")))
                    .andExpect(content().string(containsString("\"docType\":\"MD\"")));

            mockMvc.perform(get("/qa/ai/agent/session/" + SESSION_ID + "/messages"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("\"citations\":[{")))
                    .andExpect(content().string(containsString("\"sourceId\":\"doc:12\"")));
        }
    }

    @Test
    void unknownToolCallReportsErrorAndFeedsToolNotFound() throws Exception {
        OpenAiChatModel chatModel = mock(OpenAiChatModel.class);
        when(chatModel.getOptions()).thenReturn(OpenAiChatOptions.builder().model("test-model").build());
        when(chatClientProvider.getChatClient(1)).thenReturn(ChatClient.create(chatModel));
        AssistantMessage.ToolCall toolCall = new AssistantMessage.ToolCall(
                "call_unknown", "function", "not_exists", "{}");
        ChatResponse toolCallResponse = new ChatResponse(List.of(new Generation(
                AssistantMessage.builder().toolCalls(List.of(toolCall)).build(),
                ChatGenerationMetadata.builder().finishReason("tool_calls").build())));
        when(chatModel.stream(any(Prompt.class))).thenReturn(
                Flux.just(toolCallResponse),
                Flux.just(chunk("该工具不可用"), finishChunk()));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsInt).thenReturn(7);

            MvcResult result = mockMvc.perform(post("/qa/ai/agent/chat")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"sessionId\":\"" + SESSION_ID + "\",\"message\":\"查不存在的工具\"}"))
                    .andExpect(status().isOk())
                    .andExpect(request().asyncStarted())
                    .andReturn();

            mockMvc.perform(asyncDispatch(result))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("\"toolName\":\"not_exists\"")))
                    .andExpect(content().string(containsString("\"error\":true")))
                    .andExpect(content().string(containsString("\"delta\":\"该工具不可用\"")));
        }

        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel, times(2)).stream(promptCaptor.capture());
        ToolResponseMessage toolResponse = promptCaptor.getAllValues().get(1).getInstructions().stream()
                .filter(ToolResponseMessage.class::isInstance)
                .map(ToolResponseMessage.class::cast)
                .findFirst()
                .orElseThrow();
        assertThat(toolResponse.getResponses().get(0).responseData()).isEqualTo("工具不存在");
    }

    @Test
    void saveCardPersistsAndUpdatesInPlaceInHistory() throws Exception {
        String createResponse = mockMvc.perform(post("/qa/ai/agent/session/" + SESSION_ID + "/card")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cardType\":\"case-draft\",\"data\":{\"caseName\":\"登录草稿\",\"saved\":false}}"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"code\":200")))
                .andReturn().getResponse().getContentAsString();
        String cardId = JSON.parseObject(createResponse).getString("data");
        assertThat(cardId).startsWith("card_");
        assertThat(events).hasSize(1);
        assertThat(events.get(0).getType().name()).isEqualTo("CARD");
        assertThat(events.get(0).getPayload().get("cardId")).isEqualTo(cardId);
        assertThat(events.get(0).getPayload().get("cardType")).isEqualTo("case-draft");

        String updateResponse = mockMvc.perform(post("/qa/ai/agent/session/" + SESSION_ID + "/card")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cardType\":\"case-draft\",\"messageId\":\"" + cardId
                                + "\",\"data\":{\"caseName\":\"登录草稿\",\"saved\":true,\"caseCode\":\"CASE-9\"}}"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"code\":200")))
                .andReturn().getResponse().getContentAsString();
        assertThat(JSON.parseObject(updateResponse).getString("data")).isEqualTo(cardId);
        assertThat(events).hasSize(2);
        assertThat(events.get(1).getType().name()).isEqualTo("CARD");
        assertThat(events.get(1).getPayload().get("cardId")).isEqualTo(cardId);

        String messagesResponse = mockMvc.perform(get("/qa/ai/agent/session/" + SESSION_ID + "/messages"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        com.alibaba.fastjson.JSONArray data = JSON.parseObject(messagesResponse).getJSONArray("data");
        assertThat(data).hasSize(1);
        assertThat(data.getJSONObject(0).getString("id")).isEqualTo(cardId);
        assertThat(data.getJSONObject(0).getString("role")).isEqualTo("card");
        com.alibaba.fastjson.JSONObject content =
                JSON.parseObject(data.getJSONObject(0).getString("content"));
        assertThat(content.getString("cardType")).isEqualTo("case-draft");
        assertThat(content.getJSONObject("data").getBooleanValue("saved")).isTrue();
        assertThat(content.getJSONObject("data").getString("caseCode")).isEqualTo("CASE-9");
    }

    @Test
    void saveCardRejectsUnknownCardType() throws Exception {
        mockMvc.perform(post("/qa/ai/agent/session/" + SESSION_ID + "/card")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cardType\":\"not-exists\",\"data\":{}}"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("不支持的卡片类型")));
        verify(sessionService, never()).appendEvent(any(SessionEvent.class));
    }

    @Test
    void saveCardRejectsSessionOutsideCurrentProject() throws Exception {
        ProjectContextHolder.setProjectId(2);

        mockMvc.perform(post("/qa/ai/agent/session/" + SESSION_ID + "/card")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cardType\":\"case-draft\",\"data\":{}}"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("会话不存在")));
        verify(sessionService, never()).appendEvent(any(SessionEvent.class));
    }

    @Test
    void previousToolResultsAndCardsAreIncludedInModelHistory() throws Exception {
        Map<String, Object> step = new java.util.LinkedHashMap<>();
        step.put("toolCallId", "call_1");
        step.put("toolName", "search_requirements");
        step.put("input", JSON.parse("{\"keyword\":\"\"}"));
        step.put("result", "[{\"id\":8,\"reqCode\":\"REQ-8\",\"title\":\"支付需求\"}]");
        step.put("error", false);
        events.add(messageEvent("usr_1", SESSION_ID, MessageType.USER, "查需求", null));
        events.add(SessionEvent.builder()
                .id("msg_1")
                .sessionId(SESSION_ID)
                .type(EventType.MESSAGE)
                .message(new AssistantMessage("已找到 1 条需求"))
                .metadata("toolSteps", List.of(step))
                .build());
        events.add(SessionEvent.builder()
                .id("cardevt_1")
                .sessionId(SESSION_ID)
                .type(EventType.of("CARD"))
                .payload(Map.of("cardId", "card_1", "cardType", "case-draft",
                        "data", Map.of("caseName", "历史草稿内容")))
                .build());

        OpenAiChatModel chatModel = mock(OpenAiChatModel.class);
        when(chatModel.getOptions()).thenReturn(OpenAiChatOptions.builder().model("test-model").build());
        when(chatClientProvider.getChatClient(1)).thenReturn(ChatClient.create(chatModel));
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(chunk("好的"), finishChunk()));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsInt).thenReturn(7);

            MvcResult result = mockMvc.perform(post("/qa/ai/agent/chat")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"sessionId\":\"" + SESSION_ID + "\",\"message\":\"第一个需求生成测试用例\"}"))
                    .andExpect(status().isOk())
                    .andExpect(request().asyncStarted())
                    .andReturn();
            mockMvc.perform(asyncDispatch(result))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("\"finishReason\":\"stop\"")));
        }

        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(promptCaptor.capture());
        assertThat(promptCaptor.getValue().getInstructions())
                .anyMatch(message -> message.getText() != null
                        && message.getText().contains("已找到 1 条需求")
                        && message.getText().contains("search_requirements")
                        && message.getText().contains("REQ-8"))
                .anyMatch(message -> message.getText() != null
                        && message.getText().contains("卡片 case-draft 数据")
                        && message.getText().contains("历史草稿内容"));
    }

    @Test
    void toolStepsMetadataRoundTripsThroughSessionCodec() {
        Map<String, Object> step = new java.util.LinkedHashMap<>();
        step.put("toolCallId", "call_1");
        step.put("toolName", "search_requirements");
        step.put("input", JSON.parse("{\"keyword\":\"登录\"}"));
        step.put("result", "[{\"id\":1}]");
        step.put("error", false);
        SessionEvent event = SessionEvent.builder()
                .id("msg_step")
                .sessionId(SESSION_ID)
                .message(new AssistantMessage("回答"))
                .metadata("toolSteps", List.of(step))
                .build();

        SessionEventCodec codec = new SessionEventCodec();
        Map<String, Object> metadata = codec.fromJsonMap(codec.toJson(event.getMetadata()));
        List<?> steps = (List<?>) metadata.get("toolSteps");
        assertThat(steps).hasSize(1);
        Map<?, ?> restored = (Map<?, ?>) steps.get(0);
        assertThat(restored.get("toolName")).isEqualTo("search_requirements");
        assertThat(((Map<?, ?>) restored.get("input")).get("keyword")).isEqualTo("登录");
        assertThat(restored.get("result")).isEqualTo("[{\"id\":1}]");
        assertThat(restored.get("error")).isEqualTo(false);
    }

    private static SessionEvent messageEvent(String id, String sessionId, MessageType type,
                                             String text, String finishReason) {
        SessionEvent.Builder builder = SessionEvent.builder()
                .id(id)
                .sessionId(sessionId)
                .message(type == MessageType.USER ? new UserMessage(text) : new AssistantMessage(text));
        if (finishReason != null) {
            builder.metadata("finishReason", finishReason);
        }
        return builder.build();
    }

    private static ChatResponse chunk(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }

    private static ChatResponse finishChunk() {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(""),
                ChatGenerationMetadata.builder().finishReason("stop").build())));
    }
}
