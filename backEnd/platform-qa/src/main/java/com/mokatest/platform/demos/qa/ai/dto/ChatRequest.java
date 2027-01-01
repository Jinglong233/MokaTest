package com.mokatest.platform.demos.qa.ai.dto;

import lombok.Data;

import java.util.List;

/**
 * Agent 对话请求。
 *
 * 兼容两种形态：
 * 1) Vercel UI Message：messages[*].parts[type=text]；
 * 2) 平台旧形态：{sessionId, message, partialContent?, retry?, skillScene?}。
 */
@Data
public class ChatRequest {

    private String sessionId;

    /** 平台旧形态的输入文本 */
    private String message;

    /** Vercel UIMessage 形态 */
    private List<UiMessage> messages;

    /** 客户端预分配的 assistant 消息 ID（可缺省） */
    private String messageId;

    /** 停止后继续生成时的已有部分内容 */
    private String partialContent;

    /** 重新生成：取库里最后一条 user 消息重跑，不新增用户消息 */
    private Boolean retry;

    private String skillScene;

    /** 展示卡片类型：传入后用户消息仍按 message 喂给模型，但聊天界面展示该卡片并隐藏原始 prompt 气泡 */
    private String displayCardType;

    /** 展示卡片数据 */
    private Object displayCardData;

    @Data
    public static class UiMessage {
        private String id;
        private String role;
        private List<UiPart> parts;
    }

    @Data
    public static class UiPart {
        private String type;
        private String text;
    }
}
