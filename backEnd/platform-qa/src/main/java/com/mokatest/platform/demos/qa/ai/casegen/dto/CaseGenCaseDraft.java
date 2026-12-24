package com.mokatest.platform.demos.qa.ai.casegen.dto;

import com.mokatest.platform.demos.qa.domain.TestCase;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * AI 用例生成任务中的用例草稿。
 */
@Data
public class CaseGenCaseDraft {

    private String draftId;

    private String tpId;

    private String caseName;

    private String preCondition;

    private List<TestCase.TestStepItem> testSteps = new ArrayList<>();

    private String caseType;

    private String priority;

    private String tags;

    /** ACTIVE：当前有效；SUPERSEDED：已被重新生成替换 */
    private String status;

    /** 采纳后对应的正式用例 ID */
    private Integer adoptedCaseId;
}
