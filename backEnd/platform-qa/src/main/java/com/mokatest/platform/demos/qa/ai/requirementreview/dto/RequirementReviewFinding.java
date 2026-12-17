package com.mokatest.platform.demos.qa.ai.requirementreview.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * AI 需求评审发现的单条问题。
 */
@Data
public class RequirementReviewFinding {

    private String findingId;

    /** 问题分类：信息缺失/表述歧义/规则冲突/边界异常/验收标准不可验证/术语不清/一致性问题等 */
    private String category;

    /** 严重级：BLOCKER/MAJOR/MINOR */
    private String severity;

    /** 问题所在字段：title/description */
    private String field;

    /** 需求原文引用 */
    private String quote;

    private String description;

    private String risk;

    /** 处理方式：REWRITE/CONFIRM */
    private String suggestionType;

    private String suggestedText;

    private String question;

    private List<String> sourceRefs = new ArrayList<>();

    /** 处理状态：OPEN/ADOPTED/PENDING_CONFIRM/IGNORED/RESOLVED */
    private String status;

    private String confirmAnswer;

    private Integer handledUserId;

    private Date handledTime;

    /** 上一轮评审中同一问题的标识，用于重评对比 */
    private String previousFindingId;
}
