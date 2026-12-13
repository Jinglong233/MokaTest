package com.mokatest.platform.demos.qa.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.util.Date;

/**
 * AI Agent 会话
 */
@TableName("ai_chat_session")
@Data
public class AgentSession {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Integer projectId;

    private Integer userId;

    private String title;

    /** 会话级能力快照：绑定的快捷指令场景标识 */
    private String skillScene;

    /** 会话级能力快照：1-允许工具 0-纯对话 */
    private Integer toolsEnabled;

    private Date createTime;

    private Date updateTime;

    private Integer isDeleted;

    private Date deletedAt;
}
