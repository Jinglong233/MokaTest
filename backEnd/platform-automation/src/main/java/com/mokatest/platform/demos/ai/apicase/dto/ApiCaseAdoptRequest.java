package com.mokatest.platform.demos.ai.apicase.dto;

import lombok.Data;

import java.util.List;

@Data
public class ApiCaseAdoptRequest {
    private String recordNo;
    private List<ApiCaseDraft> items;
    private Boolean confirmOutdated;
}
