package com.mokatest.platform.demos.ai.apicase;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mokatest.platform.demos.ai.apicase.dto.ApiCaseDraft;
import com.mokatest.platform.demos.ai.apicase.dto.FixedParam;
import com.mokatest.platform.demos.ai.apicase.service.ApiCaseDraftMaterializer;
import com.mokatest.platform.demos.ai.apicase.service.ApiCaseDraftValidator;
import com.mokatest.platform.demos.api.domain.ApiRequest;
import com.mokatest.platform.demos.api.domain.apiEnum.ApiAssertType;
import com.mokatest.platform.demos.api.domain.apiEnum.ApiNodeType;
import com.mokatest.platform.demos.api.domain.apiEnum.BodyMode;
import com.mokatest.platform.demos.api.domain.apiEnum.ParameterType;
import com.mokatest.platform.demos.api.domain.apiEnum.RequestMethod;
import com.mokatest.platform.demos.api.domain.requestModel.Body;
import com.mokatest.platform.demos.api.domain.requestModel.MockFieldRule;
import com.mokatest.platform.demos.api.domain.requestModel.RequestExecuteInfo;
import com.mokatest.platform.demos.api.domain.requestModel.RequestParameter;
import com.mokatest.platform.demos.api.domain.requestModel.ResponseSchema;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ApiCaseDraftValidatorMaterializerTest {

    private final ApiCaseDraftValidator validator = new ApiCaseDraftValidator();
    private final ApiCaseDraftMaterializer materializer = new ApiCaseDraftMaterializer();

    private ApiRequest base() {
        ApiRequest api = new ApiRequest();
        api.setId(10);
        api.setProjectId(3);
        api.setTeamId(5);
        api.setApiNode(ApiNodeType.INTERFACE);
        api.setRequestMethod(RequestMethod.POST);
        api.setRequestPath("/orders");
        api.setQuery(new ArrayList<>(List.of(param("channel", "APP"), param("page", "1"))));
        api.setRequestHeader(new ArrayList<>(List.of(param("X-Trace", "abc"))));

        Body body = new Body();
        body.setMode(BodyMode.JSON);
        body.setJson("{\"quantity\":1,\"password\":\"secret\"}");
        ResponseSchema binding = new ResponseSchema();
        binding.setMode(ResponseSchema.Mode.INLINE);
        binding.setSchema(new MockFieldRule());
        body.setSchemaBinding(binding);
        api.setBody(body);

        ResponseSchema rs = new ResponseSchema();
        rs.setMode(ResponseSchema.Mode.INLINE);
        rs.setValidateEnabled(true);
        api.setResponseSchema(rs);
        api.setApiResultAssert(List.of());
        return api;
    }

    private RequestParameter param(String name, String value) {
        RequestParameter p = new RequestParameter();
        p.setName(name);
        p.setValue(value);
        p.setType(ParameterType.STRING);
        return p;
    }

    private ApiCaseDraft draft(String category) {
        ApiCaseDraft d = new ApiCaseDraft();
        d.setApiName("测试用例");
        d.setCategory(category);
        d.setOverrides(new ApiCaseDraft.Overrides());
        ApiCaseDraft.AssertItem a = new ApiCaseDraft.AssertItem();
        a.setApiAssertType("status_code");
        a.setAssertValue("400");
        d.setAssertions(List.of(a));
        return d;
    }

    @Test
    void patchMergesByNameDisablesParamsAndClearsSchemaBindingOnBodyOverride() {
        ApiCaseDraft d = draft("REQUIRED");
        d.getOverrides().setSetQuery(List.of(item("page", "2"), item("extra", "x")));
        ApiCaseDraft.ParamItem disabled = item("channel", "APP");
        disabled.setDisabled(true);
        d.getOverrides().setSetQuery(List.of(disabled, item("extra", "x")));
        d.getOverrides().setRemoveHeaderNames(List.of("X-Trace"));
        d.getOverrides().setBodyJson("{\"quantity\":0}");

        validator.validateAndNormalize(d);
        ApiRequest baseObj = base();
        ApiRequest result = materializer.materialize(d, baseObj, null, null);

        assertEquals(RequestMethod.POST, result.getRequestMethod());
        assertEquals("/orders", result.getRequestPath());
        assertEquals(10, result.getSourceDratId());
        assertEquals(3, result.getQuery().size());
        assertTrue(result.getQuery().stream().anyMatch(p -> p.getName().equals("channel") && p.isDisabled()));
        assertTrue(result.getQuery().stream().anyMatch(p -> p.getName().equals("extra") && "x".equals(p.getValue())));
        assertTrue(result.getRequestHeader().isEmpty());
        assertEquals(BodyMode.JSON, result.getBody().getMode());
        assertNull(result.getBody().getSchemaBinding());
        // 非 POSITIVE：关闭成功响应 schema 校验
        assertEquals(Boolean.FALSE, result.getResponseSchema().getValidateEnabled());
        // 草稿自身断言只保留显式断言
        assertEquals(1, result.getApiResultAssert().size());
        assertEquals(ApiAssertType.STATUS_CODE, result.getApiResultAssert().get(0).getApiAssertType());

        // 不污染源接口基底对象（page 在基底仍是 "1"，未被覆盖成 "2"）
        assertTrue(baseObj.getQuery().stream().anyMatch(p -> "page".equals(p.getName()) && "1".equals(p.getValue())));
        assertEquals("APP", baseObj.getQuery().get(0).getValue());
    }

    private ApiCaseDraft.ParamItem item(String name, String value) {
        ApiCaseDraft.ParamItem p = new ApiCaseDraft.ParamItem();
        p.setName(name);
        p.setValue(value);
        return p;
    }

    @Test
    void blankBodyJsonInheritsBaseAndPositiveKeepsSchemaValidation() {
        ApiCaseDraft d = draft("POSITIVE");
        d.getOverrides().setBodyJson("");
        validator.validateAndNormalize(d);
        ApiRequest base = base();
        base.getBody().getSchemaBinding().setTemplateId(99);
        ApiRequest result = materializer.materialize(d, base, null, null);
        assertEquals(BodyMode.JSON, result.getBody().getMode());
        assertNotNull(result.getBody().getSchemaBinding());
        assertEquals(Integer.valueOf(99), result.getBody().getSchemaBinding().getTemplateId());
        assertEquals(Boolean.TRUE, result.getResponseSchema().getValidateEnabled());
    }

    @Test
    void fixedParamsAreEnforcedOverModelOverridesAndCoerceBodyType() {
        ApiCaseDraft d = draft("BOUNDARY");
        d.getOverrides().setSetQuery(List.of(item("channel", "WEB")));
        d.getOverrides().setBodyJson("{\"quantity\":999,\"tag\":\"a\"}");
        validator.validateAndNormalize(d);

        FixedParam fq = new FixedParam();
        fq.setIn("query");
        fq.setName("channel");
        fq.setValue("APP");
        FixedParam fb = new FixedParam();
        fb.setIn("body");
        fb.setName("quantity");
        fb.setValue("50");

        ApiRequest result = materializer.materialize(d, base(), null,
                validator.normalizeFixedParams(List.of(fq, fb)));
        assertEquals("APP", result.getQuery().stream()
                .filter(p -> "channel".equals(p.getName())).findFirst().orElseThrow().getValue());
        assertTrue(result.getBody().getJson().contains("\"quantity\":50"));
        assertTrue(result.getBody().getJson().contains("\"tag\":\"a\""));
    }

    @Test
    void validatorRejectsDangerousOrInvalidRulesWithoutSilentFallback() {
        assertThrows(IllegalArgumentException.class, () -> validator.validateAndNormalize(draft("BAD_CAT")));

        ApiCaseDraft custom = draft("BIZ_RULE");
        custom.getAssertions().get(0).setApiAssertType("CUSTOM");
        assertThrows(IllegalArgumentException.class, () -> validator.validateAndNormalize(custom));

        ApiCaseDraft badPath = draft("BIZ_RULE");
        ApiCaseDraft.AssertItem bi = new ApiCaseDraft.AssertItem();
        bi.setApiAssertType("BODY");
        bi.setField("not-jsonpath");
        bi.setAssertRelationship("EQUALS");
        bi.setAssertValue("1");
        badPath.setAssertions(List.of(bi));
        assertThrows(IllegalArgumentException.class, () -> validator.validateAndNormalize(badPath));

        ApiCaseDraft badNum = draft("BIZ_RULE");
        ApiCaseDraft.AssertItem ni = new ApiCaseDraft.AssertItem();
        ni.setApiAssertType("BODY");
        ni.setField("$.code");
        ni.setAssertRelationship("GT");
        ni.setAssertValue("abc");
        badNum.setAssertions(List.of(ni));
        assertThrows(IllegalArgumentException.class, () -> validator.validateAndNormalize(badNum));

        ApiCaseDraft longName = draft("POSITIVE");
        longName.setApiName("a".repeat(101));
        assertThrows(IllegalArgumentException.class, () -> validator.validateAndNormalize(longName));

        ApiCaseDraft badJson = draft("POSITIVE");
        badJson.getOverrides().setBodyJson("{bad json");
        assertThrows(IllegalArgumentException.class, () -> validator.validateAndNormalize(badJson));
    }
}
