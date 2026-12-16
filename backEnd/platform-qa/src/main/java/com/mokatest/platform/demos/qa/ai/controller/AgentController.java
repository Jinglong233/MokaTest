package com.mokatest.platform.demos.qa.ai.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.util.SaResult;
import com.mokatest.platform.demos.qa.ai.dto.AgentCardRequest;
import com.mokatest.platform.demos.qa.ai.dto.ChatRequest;
import com.mokatest.platform.demos.qa.ai.dto.SessionCreateRequest;
import com.mokatest.platform.demos.qa.ai.dto.SessionIdRequest;
import com.mokatest.platform.demos.qa.ai.service.AgentService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

/**
 * AI Agent 对话接口（Phase 1：纯对话）。
 *
 * 权限：qa:ai:use。
 * 流式接口返回 Flux<ServerSentEvent>，遵循 Vercel UI Message Stream v1（响应头 x-vercel-ai-ui-message-stream: v1）。
 */
@Slf4j
@RestController
@RequestMapping("/qa/ai/agent")
@RequiredArgsConstructor
public class AgentController {

    private final AgentService agentService;

    /** 创建会话 */
    @SaCheckPermission("qa:ai:use")
    @PostMapping("/session")
    public SaResult createSession(@RequestBody(required = false) SessionCreateRequest request) {
        return agentService.createSession(request);
    }

    /** 会话列表 */
    @SaCheckPermission("qa:ai:use")
    @GetMapping("/sessions")
    public SaResult listSessions() {
        return agentService.listSessions();
    }

    /** 删除会话（逻辑删除，生成中会先停止） */
    @SaCheckPermission("qa:ai:use")
    @DeleteMapping("/session/{id}")
    public SaResult deleteSession(@PathVariable("id") String sessionId) {
        return agentService.deleteSession(sessionId);
    }

    /** 会话历史消息 */
    @SaCheckPermission("qa:ai:use")
    @GetMapping("/session/{id}/messages")
    public SaResult listMessages(@PathVariable("id") String sessionId) {
        return agentService.listMessages(sessionId);
    }

    /** 保存或更新会话中的卡片消息 */
    @SaCheckPermission("qa:ai:use")
    @PostMapping("/session/{id}/card")
    public SaResult saveCard(@PathVariable("id") String sessionId, @RequestBody AgentCardRequest request) {
        return agentService.saveCard(sessionId, request);
    }

    /** 对话（SSE，v1） */
    @SaCheckPermission("qa:ai:use")
    @PostMapping(value = "/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> chat(@RequestBody ChatRequest request, HttpServletResponse response) {
        return agentService.chat(request, response);
    }

    /** 停止生成（协作式取消，保留已生成内容） */
    @SaCheckPermission("qa:ai:use")
    @PostMapping("/chat/stop")
    public SaResult stop(@RequestBody SessionIdRequest request) {
        return agentService.stop(request.getSessionId());
    }

    /** 查询会话是否有进行中的生成（断线恢复探测） */
    @SaCheckPermission("qa:ai:use")
    @GetMapping("/session/{id}/stream-status")
    public SaResult streamStatus(@PathVariable("id") String sessionId) {
        return agentService.streamStatus(sessionId);
    }

    /** 恢复进行中的生成（SSE，v1）：复用原 messageId 回放全量文本后接续增量 */
    @SaCheckPermission("qa:ai:use")
    @PostMapping(value = "/chat/resume", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> resume(@RequestBody SessionIdRequest request, HttpServletResponse response) {
        return agentService.resume(request.getSessionId(), response);
    }
}
