package com.mokatest.platform.demos.qa.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.util.Date;

/**
 * AI Agent 消息
 */
@TableName("ai_chat_message")
@Data
public class AgentMessage {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long sessionId;

    /** user/assistant/tool/card */
    private String role;

    private String content;

    private String toolName;

    private String toolResult;

    /** 快捷指令场景标识（仅 role=user 时有值） */
    private String skillScene;

    /** 失败原因（仅 role=assistant 且生成失败时有值） */
    private String errorMsg;

    private Date createTime;
}
