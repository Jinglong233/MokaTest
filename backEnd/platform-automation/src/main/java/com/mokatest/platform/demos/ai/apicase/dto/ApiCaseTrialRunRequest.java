package com.mokatest.platform.demos.ai.apicase.dto;

import lombok.Data;

import java.util.List;

@Data
public class ApiCaseTrialRunRequest {
    private String recordNo;
    private List<String> draftIds;
    /** 可选：前端已本地编辑未保存的草稿内容，服务端仍按草稿补丁规则重新物化 */
    private List<ApiCaseDraft> items;
    private Integer envId;
}
