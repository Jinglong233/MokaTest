package com.mokatest.platform.demos.qa.ai.service;

import cn.dev33.satoken.util.SaResult;
import com.mokatest.platform.demos.qa.ai.dto.AgentCardRequest;
import com.mokatest.platform.demos.qa.ai.dto.ChatRequest;
import com.mokatest.platform.demos.qa.ai.dto.SessionCreateRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.codec.ServerSentEvent;
import reactor.core.publisher.Flux;

/**
 * AI Agent 对话（Phase 1：纯对话，无工具/卡片/RAG）
 */
public interface AgentService {

    SaResult createSession(SessionCreateRequest request);

    SaResult listSessions();

    SaResult deleteSession(String sessionId);

    SaResult listMessages(String sessionId);

    SaResult saveCard(String sessionId, AgentCardRequest request);

    Flux<ServerSentEvent<String>> chat(ChatRequest request, HttpServletResponse response);

    SaResult stop(String sessionId);

    SaResult streamStatus(String sessionId);

    Flux<ServerSentEvent<String>> resume(String sessionId, HttpServletResponse response);
}
