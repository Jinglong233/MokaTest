package com.mokatest.platform.demos.qa.ai.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.mokatest.platform.demos.ai.config.ModelManager;
import com.mokatest.platform.demos.ai.service.AiUsageRecorder;
import com.mokatest.platform.demos.config.GlobalExceptionHandler;
import com.mokatest.platform.demos.config.saTokenConfig.ProjectContextHolder;
import com.mokatest.platform.demos.qa.ai.service.impl.AgentServiceImpl;
import com.mokatest.platform.demos.qa.ai.stream.AgentStreamRegistry;
import com.mokatest.platform.demos.qa.domain.AgentMessage;
import com.mokatest.platform.demos.qa.domain.AgentSession;
import com.mokatest.platform.demos.qa.mapper.AgentMessageMapper;
import com.mokatest.platform.demos.qa.mapper.AgentSessionMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledExecutorService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AgentControllerSseTest {

    private AgentSessionMapper sessionMapper;
    private AgentMessageMapper messageMapper;
    private ModelManager modelManager;
    private AiUsageRecorder usageRecorder;
    private ExecutorService executor;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        sessionMapper = mock(AgentSessionMapper.class);
        messageMapper = mock(AgentMessageMapper.class);
        modelManager = mock(ModelManager.class);
        usageRecorder = mock(AiUsageRecorder.class);
        executor = mock(ExecutorService.class);
        doAnswer(invocation -> {
            ((Runnable) invocation.getArgument(0)).run();
            return null;
        }).when(executor).execute(any(Runnable.class));

        AgentServiceImpl service = new AgentServiceImpl(sessionMapper, messageMapper, modelManager,
                usageRecorder, new AgentStreamRegistry(), executor, mock(ScheduledExecutorService.class));
        mockMvc = MockMvcBuilders.standaloneSetup(new AgentController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        ProjectContextHolder.setProjectId(1);
        AgentSession session = new AgentSession();
        session.setId(10L);
        session.setProjectId(1);
        session.setIsDeleted(0);
        when(sessionMapper.selectById(10L)).thenReturn(session);
        when(sessionMapper.updateById(any(AgentSession.class))).thenReturn(1);
        when(messageMapper.insert(any(AgentMessage.class))).thenReturn(1);

        AgentMessage historyRow = new AgentMessage();
        historyRow.setId(1L);
        historyRow.setSessionId(10L);
        historyRow.setRole("user");
        historyRow.setContent("你好");
        when(messageMapper.selectList(any())).thenReturn(List.of(historyRow));
    }

    @AfterEach
    void tearDown() {
        ProjectContextHolder.clear();
    }

    @Test
    void chatStreamsV1FramesAndPersistsAssistant() throws Exception {
        OpenAiChatModel chatModel = mock(OpenAiChatModel.class);
        when(modelManager.getChatModel(1)).thenReturn(chatModel);
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(
                chunk("你"), chunk("好"), finishChunk()));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsInt).thenReturn(7);

            MvcResult result = mockMvc.perform(post("/qa/ai/agent/chat")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"sessionId\":10,\"message\":\"你好\"}"))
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

        verify(messageMapper, org.mockito.Mockito.times(2)).insert(any(AgentMessage.class));
        verify(usageRecorder).record(eq(1), any(), eq(7), eq(AiUsageRecorder.SCENE_AGENT_CHAT),
                any(), any(), any(), eq("stop"), anyLong(), eq(true), any(), anyString());

        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(promptCaptor.capture());
        assertThat(promptCaptor.getValue().getInstructions())
                .anyMatch(message -> "你好".equals(message.getText()));
    }

    @Test
    void missingModelConfigFailsBeforeOpeningStream() throws Exception {
        when(modelManager.getChatModel(1)).thenThrow(
                new com.mokatest.platform.demos.exception.BusinessException("AI 对话模型未配置"));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsInt).thenReturn(7);

            mockMvc.perform(post("/qa/ai/agent/chat")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"sessionId\":10,\"message\":\"你好\"}"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("AI 对话模型未配置")));
        }
    }

    private static ChatResponse chunk(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }

    private static ChatResponse finishChunk() {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(""),
                ChatGenerationMetadata.builder().finishReason("stop").build())));
    }
}
