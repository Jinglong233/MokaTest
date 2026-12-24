package com.mokatest.platform.demos.ai.apicase.dto;

import lombok.Data;

import java.util.List;

@Data
public class ApiCaseAppendRequest {
    private String recordNo;
    private String instruction;
    /** 可选：本次追加新增用例限定在这些类型内；不传则不限制类型 */
    private List<String> caseTypes;
    private Integer envId;
    private List<FixedParam> fixedParams;
    private List<TrialFeedback> trialFeedback;

    @Data
    public static class TrialFeedback {
        private String draftId;
        private String caseName;
        private Boolean passed;
        private Integer statusCode;
        private String assertionSummary;
        private String responseSnippet;
    }
}
