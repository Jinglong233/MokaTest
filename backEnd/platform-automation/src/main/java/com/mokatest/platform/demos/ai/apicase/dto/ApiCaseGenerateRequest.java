package com.mokatest.platform.demos.ai.apicase.dto;

import lombok.Data;

import java.util.List;

@Data
public class ApiCaseGenerateRequest {
    private Integer apiId;
    /** 必选的用例类型编码列表（用户在生成面板勾选的类型） */
    private List<String> caseTypes;
    private String instruction;
    private Integer count;
    private Integer envId;
    private List<FixedParam> fixedParams;
}
