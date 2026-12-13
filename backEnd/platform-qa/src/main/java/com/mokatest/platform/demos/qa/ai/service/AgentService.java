package com.mokatest.platform.demos.qa.ai.service;

import cn.dev33.satoken.util.SaResult;
import com.mokatest.platform.demos.qa.ai.dto.ChatRequest;
import com.mokatest.platform.demos.qa.ai.dto.SessionCreateRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * AI Agent 对话（Phase 1：纯对话，无工具/卡片/RAG）
 */
public interface AgentService {

    SaResult createSession(SessionCreateRequest request);

    SaResult listSessions();

    SaResult deleteSession(Long sessionId);

    SaResult listMessages(Long sessionId);

    SseEmitter chat(ChatRequest request, HttpServletResponse response);

    SaResult stop(Long sessionId);

    SaResult streamStatus(Long sessionId);

    SseEmitter resume(Long sessionId, HttpServletResponse response);
}
