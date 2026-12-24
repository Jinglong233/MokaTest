package com.mokatest.platform.demos.qa.ai.casegen.dto;

import lombok.Data;

/**
 * 测试点生成或调整请求。
 */
@Data
public class CaseGenPointsRequest {

    private Integer requirementId;

    private String recordNo;

    private String instruction;
}
