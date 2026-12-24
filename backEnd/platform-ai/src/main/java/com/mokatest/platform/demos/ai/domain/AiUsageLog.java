package com.mokatest.platform.demos.ai.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.util.Date;

/**
 * AI 调用用量日志（best-effort 落库，失败不影响主流程）
 */
@TableName("ai_usage_log")
@Data
public class AiUsageLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Integer userId;

    private Integer teamId;

    private Integer projectId;

    /** 场景：AGENT_CHAT 等 */
    private String scene;

    private Integer tokens;

    private Integer inputTokens;

    private Integer outputTokens;

    private String modelName;

    private String finishReason;

    private Integer durationMs;

    private Integer success;

    private String errorMsg;

    private String promptSummary;

    private Date createTime;
}
