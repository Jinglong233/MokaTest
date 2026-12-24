package com.mokatest.platform.demos.ai.apicase.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.util.Date;

/**
 * AI 接口用例生成会话记录。草稿池与对话轮次存 JSONB（String 映射，依赖数据源 stringtype=unspecified）。
 */
@TableName("ai_api_case_gen_record")
@Data
public class AiApiCaseGenRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String recordNo;

    private Integer projectId;

    private Integer teamId;

    private Integer apiId;

    /** ACTIVE / GENERATING */
    private String status;

    private String inputSummary;

    private Integer envId;

    /** 用户指定固定入参 JSON 数组 */
    private String fixedParams;

    /** 接口定义快照、接口指纹等 JSON */
    private String inputSnapshot;

    /** 当前有效草稿池 JSON 数组 */
    private String currentDrafts;

    /** 上一轮操作前的草稿池 JSON 数组，用于重新生成 */
    private String previousDrafts;

    /** 对话轮次 JSON 数组 */
    private String rounds;

    /** 已采纳记录 JSON 数组 [{draftId, caseId, caseName, adoptedAt}] */
    private String adoptedDetail;

    /** 生成中最近一次持久化的原始输出 */
    private String lastRawText;

    private String lastError;

    private Integer createUserId;

    private Date createTime;

    private Date updateTime;

    @TableLogic
    private Integer isDeleted;

    private Date deletedAt;
}
