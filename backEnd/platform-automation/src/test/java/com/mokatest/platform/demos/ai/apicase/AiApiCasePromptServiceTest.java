package com.mokatest.platform.demos.ai.apicase;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mokatest.platform.demos.ai.apicase.dto.ApiCaseDraft;
import com.mokatest.platform.demos.ai.apicase.service.AiApiCasePromptService;
import com.mokatest.platform.demos.api.domain.ApiRequest;
import com.mokatest.platform.demos.api.domain.requestModel.Body;
import com.mokatest.platform.demos.api.domain.requestModel.RequestParameter;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AiApiCasePromptServiceTest {

    private final AiApiCasePromptService service = new AiApiCasePromptService();

    @Test
    void masksSecretsWhileKeepingVariablePlaceholdersAndNestedSpecJson() throws Exception {
        ApiRequest base = new ApiRequest();
        base.setApiName("登录");
        base.setRequestHeader(List.of(param("Authorization", "Bearer real-secret"),
                param("X-Token", "{{token}}")));
        Body body = new Body();
        body.setJson("{\"password\":\"real-pwd\",\"channel\":\"APP\"}");
        base.setBody(body);

        String spec = "{\"parameters\":[{\"name\":\"size\",\"in\":\"query\"}]}";
        Map<String, Object> payload = service.buildUserPayload(base, spec, List.of(), List.of(),
                List.of(), List.of(), List.of(), "生成用例", 5, null);
        String json = service.toJson(payload);

        assertFalse(json.contains("Bearer real-secret"));
        assertFalse(json.contains("real-pwd"));
        assertTrue(json.contains("{{token}}"));
        assertTrue(json.contains("\"OpenAPI参数与请求体约束\""));
    }

    private RequestParameter param(String name, String value) {
        RequestParameter p = new RequestParameter();
        p.setName(name);
        p.setValue(value);
        return p;
    }

    @Test
    void parsesFencedJsonAndSeparatesAddUpdateRemove() {
        String raw = "好的，结果如下：\n```json\n{\n"
                + "\"reply\":\"新增1条，删除1条\",\n"
                + "\"add\":[{\"draftId\":\"fake\",\"caseName\":\"用例A\",\"category\":\"POSITIVE\","
                + "\"assertions\":[{\"apiAssertType\":\"STATUS_CODE\",\"assertValue\":\"200\"}]}],\n"
                + "\"update\":[{\"draftId\":\"d_1\",\"overrides\":{\"bodyJson\":\"{\\\"a\\\":1}\"}}],\n"
                + "\"removeDraftIds\":[\"d_2\"],\n\"uncertainties\":[\"缺错误码\"]\n}\n```";

        AiApiCasePromptService.RawModelOutput out = service.parseRaw(raw);
        assertEquals("新增1条，删除1条", out.reply);
        assertEquals(1, out.add.size());
        assertEquals("用例A", out.add.get(0).getApiName());
        assertEquals(1, out.update.size());
        assertEquals("d_1", out.update.get(0).getDraftId());
        assertNotNull(out.update.get(0).getOverrides());
        assertEquals(List.of("d_2"), out.removeDraftIds);
        assertEquals(List.of("缺错误码"), out.uncertainties);

        assertThrows(IllegalArgumentException.class,
                () -> service.parseRaw("{\"add\":\"not-array\"}"));
    }
}
