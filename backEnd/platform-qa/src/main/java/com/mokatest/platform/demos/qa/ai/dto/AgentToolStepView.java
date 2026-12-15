package com.mokatest.platform.demos.qa.ai.dto;

/**
 * 助手消息中的单次工具调用步骤（与 SSE 工具帧同源，供历史消息回放）
 */
public record AgentToolStepView(
        String toolCallId,
        String toolName,
        Object input,
        String result,
        boolean error
) {
}
