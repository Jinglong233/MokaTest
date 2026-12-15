package com.mokatest.platform.demos.qa.ai.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.mokatest.platform.demos.ai.service.AiChatClientProvider;
import com.mokatest.platform.demos.ai.service.AiUsageRecorder;
import com.mokatest.platform.demos.config.GlobalExceptionHandler;
import com.mokatest.platform.demos.config.saTokenConfig.ProjectContextHolder;
import com.mokatest.platform.demos.qa.ai.service.impl.AgentServiceImpl;
import com.mokatest.platform.demos.qa.ai.stream.AgentStreamRegistry;
import com.mokatest.platform.demos.qa.ai.stream.AgentStreamState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionRepository;
import org.springframework.ai.session.SessionService;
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
        AgentServiceImpl service = new AgentServiceImpl(sessionService, sessionRepository, chatClientProvider,
                usageRecorder, registry, executor, mock(ScheduledExecutorService.class));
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
