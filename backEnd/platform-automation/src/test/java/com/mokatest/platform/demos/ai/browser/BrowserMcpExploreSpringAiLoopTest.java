package com.mokatest.platform.demos.ai.browser;

import com.mokatest.platform.demos.ai.browser.mcp.PlaywrightMcpSession;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BrowserMcpExploreSpringAiLoopTest {

    @Test
    void springAiNativeToolLoopExecutesToolsAndStopsViaReturnDirect() {
        PlaywrightMcpSession session = mockMcpSession();
        Queue<ChatResponse> scripted = new ArrayDeque<>(List.of(
                toolCallResponse("tc1", "verify_url", "{\"urlFragment\":\"created=1\"}"),
                toolCallResponse("tc2", "finish_exploration", "{\"summary\":\"已验证页面URL包含created参数\"}")
        ));
        AtomicInteger modelCalls = new AtomicInteger();
        ChatModel model = prompt -> {
            modelCalls.incrementAndGet();
            assertTrue(prompt.getOptions() instanceof org.springframework.ai.model.tool.ToolCallingChatOptions, "进入模型的 options 必须是 ToolCallingChatOptions");
            return scripted.poll();
        };

        BrowserMcpExploreService service = new BrowserMcpExploreService(model, "http://127.0.0.1:19999", cfg -> session);
        BrowserExploreModels.ExploreResult r = service.explore(
                new BrowserExploreModels.ExploreRequest("测试创建后URL包含created", "https://example.test/login", null, 10, 1));

        assertEquals(2, modelCalls.get(), "finish_exploration 为 returnDirect，第二次工具调用后应立即结束循环不再多调模型");
        assertEquals(2, r.modelRounds());
        assertEquals("VERIFIED", r.status(), "探索与干净回放应通过：" + r.message());
        assertEquals(1, r.verifiedAssertions());
        assertEquals(2, r.steps().size(), "应包含 OPEN_PAGE + 1 条 ASSERT");
        assertEquals("已验证页面URL包含created参数", r.finishSummary());
    }

    @Test
    void budgetGuardAdvisorStopsRunawayModelLoopAtMaxRounds() {
        PlaywrightMcpSession session = mockMcpSession();
        AtomicInteger modelCalls = new AtomicInteger();
        ChatModel model = prompt -> {
            modelCalls.incrementAndGet();
            return toolCallResponse("tc_" + modelCalls.get(), "observe_page", "{}");
        };

        BrowserMcpExploreService service = new BrowserMcpExploreService(model, "http://127.0.0.1:19999", cfg -> session);
        BrowserExploreModels.ExploreResult r = service.explore(
                new BrowserExploreModels.ExploreRequest("永远探索不结束", "https://example.test/login", null, 3, 1));

        assertEquals(3, modelCalls.get(), "预算守护 Advisor 必须在达到 maxRounds 后阻断下一次模型调用");
        assertEquals(3, r.modelRounds());
        assertEquals("EXPLORATION_INCOMPLETE", r.status());
        assertFalse(r.steps().isEmpty(), "已执行成功的步骤草稿仍应保留");
    }

    private static PlaywrightMcpSession mockMcpSession() {
        PlaywrightMcpSession session = mock(PlaywrightMcpSession.class);
        when(session.callTool(anyString(), anyMap())).thenAnswer(inv -> {
            String tool = inv.getArgument(0);
            if ("browser_snapshot".equals(tool)) {
                return new PlaywrightMcpSession.McpReply(false,
                        "### Page\n- Page URL: https://example.test/login?created=1\n- Page Title: Demo\n", 0);
            }
            return new PlaywrightMcpSession.McpReply(false, "Done\n- Page URL: https://example.test/login?created=1\n", 0);
        });
        return session;
    }

    private static ChatResponse toolCallResponse(String id, String name, String args) {
        AssistantMessage.ToolCall call = new AssistantMessage.ToolCall(id, "function", name, args);
        AssistantMessage msg = AssistantMessage.builder().content("").toolCalls(List.of(call)).build();
        return new ChatResponse(List.of(new Generation(msg)));
    }
}
