package com.mokatest.platform.demos.qa.ai.casegen.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * AI 用例生成任务中的测试点。
 */
@Data
public class CaseGenTestPoint {

    private String tpId;

    private String title;

    private String description;

    private List<String> sourceRefs = new ArrayList<>();

    private Boolean included;

    private Integer sort;

    /** 用例生成状态：PENDING/GENERATING/READY/FAILED/SKIPPED */
    private String caseStatus;

    private String caseError;
}
