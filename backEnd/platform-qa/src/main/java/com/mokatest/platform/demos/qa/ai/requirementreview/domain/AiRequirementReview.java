package com.mokatest.platform.demos.qa.ai.requirementreview.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.mokatest.platform.demos.qa.common.ProjectScoped;
import lombok.Data;

import java.util.Date;

/**
 * AI 需求评审记录。
 */
@TableName("ai_requirement_review")
@Data
public class AiRequirementReview implements ProjectScoped {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String reviewNo;

    private Integer projectId;

    private Integer requirementId;

    private String status;

    /** 评审时固定的需求依据快照 JSON */
    private String inputSnapshot;

    /** 评审问题 JSON 数组 */
    private String findings;

    private Long previousReviewId;

    private String lastError;

    private Integer createUserId;

    private Date createTime;

    private Date updateTime;

    @TableLogic
    private Integer isDeleted;

    private Date deletedAt;
}
