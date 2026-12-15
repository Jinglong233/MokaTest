package com.mokatest.platform.demos.qa.ai.dto;

/**
 * 会话视图（由 Spring AI Session 元数据映射，保持原接口字段不变）
 */
public record AgentSessionView(
        String id,
        Integer projectId,
        Integer userId,
        String title,
        String skillScene,
        Integer toolsEnabled,
        String createTime,
        String updateTime,
        Integer isDeleted,
        String deletedAt
) {
}
