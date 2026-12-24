package com.mokatest.platform.demos.qa.ai.stream;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 进行中的对话生成注册表：一个会话同一时间至多一个生成任务。
 * 客户端断线后任务继续运行，供 resume 回放。
 */
@Component
public class AgentStreamRegistry {

    private final Map<String, AgentStreamState> active = new ConcurrentHashMap<>();

    /** 注册；已有进行中的任务返回 null */
    public AgentStreamState register(AgentStreamState state) {
        AgentStreamState prev = active.putIfAbsent(state.getSessionId(), state);
        return prev == null ? state : null;
    }

    public AgentStreamState get(String sessionId) {
        return active.get(sessionId);
    }

    public boolean isActive(String sessionId) {
        return active.containsKey(sessionId);
    }

    public void remove(String sessionId, AgentStreamState state) {
        active.remove(sessionId, state);
    }
}
