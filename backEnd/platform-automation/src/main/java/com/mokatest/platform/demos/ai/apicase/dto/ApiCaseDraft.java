package com.mokatest.platform.demos.ai.apicase.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.mokatest.platform.demos.api.domain.ApiRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * AI 接口用例草稿：对外序列化结构就是接口用例列表的 ApiRequest 平铺字段
 * （apiName/query/body/apiResultAssert/associationExtraction/sourceDratId 等），
 * 仅附带 draftId 等审核流程元数据。overrides/assertions/extractions 仅作模型补丁的瞬态输入，不对外输出、不落库。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@JsonIgnoreProperties(ignoreUnknown = true)
public class ApiCaseDraft extends ApiRequest {

    private String draftId;

    private String description;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Integer adoptedCaseId;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private List<String> warnings;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String changeType;

    // ==================== 模型补丁瞬态输入（不参与 API/DB JSON 序列化） ====================

    @JsonIgnore
    private String category;

    @JsonIgnore
    private Overrides overrides;

    @JsonIgnore
    private List<AssertItem> assertions;

    @JsonIgnore
    private List<ExtractItem> extractions;

    @Data
    public static class ParamItem {
        private String name;
        private String value;
        private String type;
        private Boolean disabled;
    }

    @Data
    public static class Overrides {
        private List<ParamItem> setQuery;
        private List<String> removeQueryNames;
        private List<ParamItem> setHeaders;
        private List<String> removeHeaderNames;
        private List<ParamItem> setCookies;
        private List<String> removeCookieNames;
        private String bodyJson;
        private Boolean clearAuth;
    }

    @Data
    public static class AssertItem {
        private String apiAssertType;
        private String field;
        private String assertRelationship;
        private String assertValue;
    }

    @Data
    public static class ExtractItem {
        private String type;
        private String expression;
        private String variableName;
        private String defaultValue;
    }
}
