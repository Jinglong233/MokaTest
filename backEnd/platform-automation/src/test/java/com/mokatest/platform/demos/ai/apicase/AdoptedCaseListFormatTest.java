package com.mokatest.platform.demos.ai.apicase;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mokatest.platform.demos.ai.apicase.dto.ApiCaseDraft;
import com.mokatest.platform.demos.ai.apicase.service.ApiCaseDraftMaterializer;
import com.mokatest.platform.demos.ai.apicase.service.ApiCaseDraftValidator;
import com.mokatest.platform.demos.api.domain.ApiRequest;
import com.mokatest.platform.demos.api.domain.apiEnum.ApiNodeType;
import com.mokatest.platform.demos.api.domain.apiEnum.ApiType;
import com.mokatest.platform.demos.api.domain.apiEnum.BodyMode;
import com.mokatest.platform.demos.api.domain.apiEnum.ParameterType;
import com.mokatest.platform.demos.api.domain.apiEnum.RequestMethod;
import com.mokatest.platform.demos.api.domain.requestModel.Body;
import com.mokatest.platform.demos.api.domain.requestModel.MockResponse;
import com.mokatest.platform.demos.api.domain.requestModel.ScriptItem;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 验证 AI 草稿物化并采纳后的实体 JSON 与现有接口用例列表（api_request / ApiRequest.ts）结构一致。
 */
class AdoptedCaseListFormatTest {

    @Test
    void materializedEntitySerializesAsStandardApiRequestRow() throws Exception {
        ApiRequest base = new ApiRequest();
        base.setId(50);
        base.setProjectId(1);
        base.setTeamId(2);
        base.setApiNode(ApiNodeType.INTERFACE);
        base.setApiType(ApiType.HTTP);
        base.setRequestMethod(RequestMethod.POST);
        base.setRequestPath("/orders");
        base.setBody(new Body(BodyMode.JSON, null, null, "{\"qty\":1}", null, null));
        MockResponse mock = new MockResponse();
        mock.setEnabled(true);
        base.setMockResponse(mock);
        ScriptItem script = new ScriptItem();
        script.setId("s1");
        script.setContent("context.log('pre')");
        base.setPreScript(List.of(script));

        ApiCaseDraft draft = new ApiCaseDraft();
        draft.setApiName("订单数量越界");
        draft.setCaseType("INVALID_VALUE");
        ApiCaseDraft.Overrides ov = new ApiCaseDraft.Overrides();
        ov.setBodyJson("{\"qty\":\"not-a-number\"}");
        draft.setOverrides(ov);
        ApiCaseDraft.AssertItem a1 = new ApiCaseDraft.AssertItem();
        a1.setApiAssertType("STATUS_CODE");
        a1.setAssertRelationship("EQUALS");
        a1.setAssertValue("400");
        ApiCaseDraft.AssertItem a2 = new ApiCaseDraft.AssertItem();
        a2.setApiAssertType("BODY");
        a2.setField("$.code");
        a2.setAssertRelationship("NOT_EQUALS");
        a2.setAssertValue("0");
        draft.setAssertions(List.of(a1, a2));

        ApiCaseDraftValidator validator = new ApiCaseDraftValidator();
        validator.validateAndNormalize(draft);
        ApiRequest entity = new ApiCaseDraftMaterializer().materialize(draft, base, null, null);
        entity.setId(1099);
        entity.setProjectId(1);
        entity.setTeamId(2);
        entity.setSourceDratId(50);
        entity.setCreateTime(new Date());
        entity.setUpdateTime(new Date());
        entity.setIsDeleted(0);

        ObjectMapper mapper = new ObjectMapper();
        String json = mapper.writeValueAsString(entity);
        Map<String, Object> map = mapper.readValue(json, new TypeReference<Map<String, Object>>() {});

        // ApiCaseList.vue 表格直接读取的字段
        assertEquals(1099, map.get("id"));
        assertEquals("订单数量越界", map.get("apiName"));
        assertEquals("POST", map.get("requestMethod"));
        assertEquals("INTERFACE", map.get("apiNode"));
        assertEquals("HTTP", map.get("apiType"));
        assertEquals(50, map.get("sourceDratId"));

        // 必须不在普通接口目录树里（parentId=0 且 sourceDratId 非空）
        assertEquals(0, map.get("parentId"));
        assertNotNull(map.get("createTime"));

        // 枚举序列化为字符串，body.json 为字符串，query 参数结构一致
        assertEquals(Boolean.FALSE, ((Map<?, ?>) map.get("mockResponse")).get("enabled"));
        Map<?, ?> body = (Map<?, ?>) map.get("body");
        assertEquals("JSON", body.get("mode"));
        assertInstanceOf(String.class, body.get("json"));

        List<?> asserts = (List<?>) map.get("apiResultAssert");
        assertEquals(2, asserts.size());
        Map<?, ?> firstAssert = (Map<?, ?>) asserts.get(0);
        assertEquals("STATUS_CODE", firstAssert.get("apiAssertType"));
        assertEquals("EQUALS", firstAssert.get("assertRelationship"));

        assertEquals("INVALID_VALUE", map.get("caseType"));

        // 序列化回 ApiRequest（等价于前端保存编辑后再传回后端）字段完整不丢
        ApiRequest roundTrip = mapper.readValue(json, ApiRequest.class);
        assertEquals(50, roundTrip.getSourceDratId());
        assertEquals(2, roundTrip.getApiResultAssert().size());
        assertEquals("{\"qty\":\"not-a-number\"}", roundTrip.getBody().getJson());
        assertEquals(1, roundTrip.getPreScript().size());
        assertEquals(0, roundTrip.getPreScript().get(0).getSort().intValue());
        assertEquals("context.log('pre')", roundTrip.getPreScript().get(0).getContent());
        assertNotNull(base.getBody()); // 基底未被修改
        assertEquals(Boolean.TRUE, base.getMockResponse().isEnabled());
    }
}
