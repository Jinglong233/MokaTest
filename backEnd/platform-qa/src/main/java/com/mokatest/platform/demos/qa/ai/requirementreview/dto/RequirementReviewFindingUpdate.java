package com.mokatest.platform.demos.qa.ai.requirementreview.dto;

import lombok.Data;

/**
 * 保存单条评审问题处理结果。
 */
@Data
public class RequirementReviewFindingUpdate {

    private String findingId;

    private String status;

    private String confirmAnswer;
}
