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

    /** 原文摘录：模型产出，必须是需求快照中的逐字片段 */
    private List<String> quotes = new ArrayList<>();

    /** 来源标题：服务端按摘录反查回填 */
    private List<String> sourceRefs = new ArrayList<>();

    private Boolean included;

    private Integer sort;

    /** 用例生成状态：PENDING/GENERATING/READY/FAILED/SKIPPED */
    private String caseStatus;

    private String caseError;
}
