package com.mokatest.platform.demos.qa.ai.dto;

/**
 * 助手消息中的知识库引用来源（与实时 source-document 帧同源，供历史消息回放）
 */
public record AgentCitationView(
        String sourceId,
        String title,
        String docType
) {
}
