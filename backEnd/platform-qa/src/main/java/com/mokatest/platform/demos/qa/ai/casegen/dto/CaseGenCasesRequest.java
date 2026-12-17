package com.mokatest.platform.demos.qa.ai.casegen.dto;

import lombok.Data;

/**
 * 用例草稿生成或调整请求。
 */
@Data
public class CaseGenCasesRequest {

    private String recordNo;

    private String targetTpId;

    private String instruction;

    private Boolean confirmOutdated;
}
