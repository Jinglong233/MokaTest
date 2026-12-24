package com.mokatest.platform.demos.qa.ai.dto;

import lombok.Data;

/**
 * 卡片消息保存请求。
 */
@Data
public class AgentCardRequest {

    private String cardType;

    private Object data;

    /** 需要更新既有卡片时传卡片消息 ID，不传则新建 */
    private String messageId;
}
