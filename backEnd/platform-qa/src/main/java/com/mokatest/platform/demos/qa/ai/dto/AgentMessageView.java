package com.mokatest.platform.demos.qa.ai.dto;

/**
 * 会话历史消息视图（由 Spring AI Session 事件映射，保持原接口字段不变）
 */
public record AgentMessageView(
        String id,
        String sessionId,
        String role,
        String content,
        String toolName,
        String toolResult,
        String skillScene,
        String errorMsg,
        String createTime
) {
}
