package com.mokatest.platform.demos.qa.ai.casegen.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.mokatest.platform.demos.qa.common.ProjectScoped;
import lombok.Data;

import java.util.Date;

/**
 * AI 需求生成功能用例任务记录。
 */
@TableName("ai_casegen_record")
@Data
public class AiCaseGenRecord implements ProjectScoped {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String recordNo;

    private Integer projectId;

    private Integer requirementId;

    private String status;

    /** 创建任务时固定的需求依据快照 JSON */
    private String inputSnapshot;

    /** 测试点草稿 JSON 数组 */
    private String testPointsDraft;

    /** 已确认测试点 JSON 数组 */
    private String testPointsConfirmed;

    /** 用例草稿 JSON 数组 */
    private String caseDrafts;

    private String lastError;

    private Integer createUserId;

    private Integer pointsConfirmUserId;

    private Date pointsConfirmTime;

    private Integer adoptUserId;

    private Date adoptTime;

    private Date createTime;

    private Date updateTime;

    @TableLogic
    private Integer isDeleted;

    private Date deletedAt;
}
