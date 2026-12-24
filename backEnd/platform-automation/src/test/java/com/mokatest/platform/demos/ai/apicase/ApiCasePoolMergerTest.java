package com.mokatest.platform.demos.ai.apicase;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mokatest.platform.demos.ai.apicase.dto.ApiCaseDraft;
import com.mokatest.platform.demos.ai.apicase.dto.FixedParam;
import com.mokatest.platform.demos.ai.apicase.service.AiApiCasePromptService;
import com.mokatest.platform.demos.ai.apicase.service.ApiCaseDraftMaterializer;
import com.mokatest.platform.demos.ai.apicase.service.ApiCaseDraftValidator;
import com.mokatest.platform.demos.ai.apicase.service.ApiCaseFormatValidator;
import com.mokatest.platform.demos.ai.apicase.service.ApiCasePoolMerger;
import com.mokatest.platform.demos.api.domain.ApiRequest;
import com.mokatest.platform.demos.api.domain.apiEnum.ApiAssertType;
import com.mokatest.platform.demos.api.domain.apiEnum.ApiNodeType;
import com.mokatest.platform.demos.api.domain.apiEnum.BodyMode;
import com.mokatest.platform.demos.api.domain.apiEnum.RequestMethod;
import com.mokatest.platform.demos.api.domain.requestModel.AssertParameter;
import com.mokatest.platform.demos.api.domain.requestModel.Body;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ApiCasePoolMergerTest {

    private final ApiCaseDraftMaterializer materializer = new ApiCaseDraftMaterializer();
    private final ApiCasePoolMerger merger = new ApiCasePoolMerger(
            new ApiCaseDraftValidator(), materializer, new ApiCaseFormatValidator());
    private final ObjectMapper objectMapper = new ObjectMapper();

    private ApiRequest base() {
        ApiRequest api = new ApiRequest();
        api.setId(1);
        api.setProjectId(7);
        api.setTeamId(8);
        api.setApiNode(ApiNodeType.INTERFACE);
        api.setRequestMethod(RequestMethod.POST);
        api.setRequestPath("/login");
        Body body = new Body();
        body.setMode(BodyMode.JSON);
        body.setJson("{\"username\":\"u1\",\"password\":\"123456\"}");
        api.setBody(body);
        return api;
    }

    private ApiCaseDraft addDraft(String name, String bodyJson, String expectedStatus) {
        ApiCaseDraft d = new ApiCaseDraft();
        d.setApiName(name);
        d.setCategory("POSITIVE");
        ApiCaseDraft.Overrides ov = new ApiCaseDraft.Overrides();
        ov.setBodyJson(bodyJson);
        d.setOverrides(ov);
        ApiCaseDraft.AssertItem a = new ApiCaseDraft.AssertItem();
        a.setApiAssertType("STATUS_CODE");
        a.setAssertRelationship("EQUALS");
        a.setAssertValue(expectedStatus);
        d.setAssertions(List.of(a));
        return d;
    }

    @Test
    void dedupesAgainstLibraryIgnoringJsonKeyOrderAndWhitespaceAndBatchDuplicates() {
        ApiRequest base = base();
        ApiRequest existing = new ApiRequest();
        existing.setApiName("库内已有");
        existing.setRequestMethod(RequestMethod.POST);
        existing.setRequestPath("/login");
        Body eb = new Body();
        eb.setMode(BodyMode.JSON);
        eb.setJson("{\"username\": \"u1\"}");
        existing.setBody(eb);
        AssertParameter ap = new AssertParameter();
        ap.setApiAssertType(ApiAssertType.STATUS_CODE);
        ap.setAssertRelationship(com.mokatest.platform.demos.enums.AssertRelationship.EQUALS);
        ap.setAssertValue("200");
        existing.setApiResultAssert(List.of(ap));

        AiApiCasePromptService.RawModelOutput raw = new AiApiCasePromptService.RawModelOutput();
        raw.reply = "生成了 3 条";
        ApiCaseDraft dupLib = addDraft("换个名字", "{\"username\":\"u1\"}", "200");
        ApiCaseDraft good = addDraft("密码为空", "{\"username\":\"u1\",\"password\":\"\"}", "400");
        ApiCaseDraft dupBatch = addDraft("同参数不同名", "{ \"password\":\"\" , \"username\":\"u1\" }", "400");
        dupLib.setCategory("BIZ_RULE");
        good.setCategory("BIZ_RULE");
        dupBatch.setCategory("BIZ_RULE");
        raw.add = new ArrayList<>(List.of(dupLib, good, dupBatch));

        ApiCasePoolMerger.MergeOutcome outcome = merger.apply(raw, List.of(), base, null, List.of(),
                List.of(existing), false);

        assertEquals(1, outcome.addedCount);
        assertEquals(1, outcome.newPool.size());
        ApiCaseDraft item = outcome.newPool.get(0);
        assertEquals("密码为空", item.getApiName());
        assertNotNull(item.getDraftId());
        assertEquals(RequestMethod.POST, item.getRequestMethod());
        assertEquals(1, item.getSourceDratId());
        assertNotNull(item.getBody());
        assertEquals(1, item.getApiResultAssert().size());
        assertEquals(2, outcome.skippedDuplicates.size());

        // 草稿 JSON 本身就是平铺用例格式：没有 request / overrides 嵌套层
        Map<String, Object> json = objectMapper.convertValue(item, Map.class);
        assertEquals("密码为空", json.get("apiName"));
        assertFalse(json.containsKey("request"));
        assertFalse(json.containsKey("overrides"));
        assertTrue(json.containsKey("apiResultAssert"));
        assertTrue(json.containsKey("body"));
    }

    @Test
    void fixedParamMakesDifferentRequestedValuesCollapseToSameEffectiveRequest() {
        FixedParam fp = new FixedParam();
        fp.setIn("body");
        fp.setName("channel");
        fp.setValue("APP");
        List<FixedParam> fixed = new ApiCaseDraftValidator().normalizeFixedParams(List.of(fp));

        AiApiCasePromptService.RawModelOutput raw = new AiApiCasePromptService.RawModelOutput();
        raw.add = new ArrayList<>(List.of(addDraft("用例A", "{\"channel\":\"APP\",\"x\":1}", "200"),
                addDraft("用例B", "{\"channel\":\"IOS\",\"x\":1}", "200")));

        ApiCasePoolMerger.MergeOutcome outcome = merger.apply(raw, List.of(), base(), null, fixed,
                List.of(), false);
        assertEquals(1, outcome.addedCount);
        assertEquals(1, outcome.skippedDuplicates.size());
        assertTrue(outcome.newPool.get(0).getBody().getJson().contains("\"channel\":\"APP\""));
    }

    @Test
    void conversationalUpdateMergesPartialOverridesAndProtectsAdoptedDrafts() {
        AiApiCasePromptService.RawModelOutput first = new AiApiCasePromptService.RawModelOutput();
        ApiCaseDraft d1 = addDraft("草稿1", "{\"a\":1}", "200");
        ApiCaseDraft.ParamItem pi = new ApiCaseDraft.ParamItem();
        pi.setName("fromPage");
        pi.setValue("1");
        d1.getOverrides().setSetQuery(List.of(pi));
        ApiCaseDraft d2 = addDraft("草稿2", "{\"a\":2}", "200");
        first.add = new ArrayList<>(List.of(d1, d2));
        ApiCasePoolMerger.MergeOutcome o1 = merger.apply(first, List.of(), base(), null, List.of(),
                List.of(), false);
        assertEquals(2, o1.newPool.size());
        String id1 = o1.newPool.get(0).getDraftId();
        String id2 = o1.newPool.get(1).getDraftId();

        o1.newPool.get(0).setAdoptedCaseId(999);

        AiApiCasePromptService.RawModelOutput second = new AiApiCasePromptService.RawModelOutput();
        ApiCaseDraft updateAdopted = new ApiCaseDraft();
        updateAdopted.setDraftId(id1);
        updateAdopted.setApiName("试图改名");
        second.update.add(updateAdopted);
        second.removeDraftIds.add(id1);

        ApiCaseDraft updateDraft2 = new ApiCaseDraft();
        updateDraft2.setDraftId(id2);
        ApiCaseDraft.Overrides onlyBody = new ApiCaseDraft.Overrides();
        onlyBody.setBodyJson("{\"a\":2,\"b\":3}");
        updateDraft2.setOverrides(onlyBody);
        second.update.add(updateDraft2);

        ApiCasePoolMerger.MergeOutcome o2 = merger.apply(second, o1.newPool, base(), null, List.of(),
                List.of(), true);

        assertEquals(2, o2.newPool.size());
        ApiCaseDraft kept = o2.newPool.stream().filter(d -> d.getDraftId().equals(id1)).findFirst().orElseThrow();
        assertEquals("草稿1", kept.getApiName());
        assertEquals(Integer.valueOf(999), kept.getAdoptedCaseId());

        ApiCaseDraft modified = o2.newPool.stream().filter(d -> d.getDraftId().equals(id2)).findFirst().orElseThrow();
        assertEquals("草稿2", modified.getApiName());
        assertEquals("MODIFIED", modified.getChangeType());
        assertEquals(1, modified.getApiResultAssert().size());
        assertTrue(modified.getBody().getJson().contains("\"b\":3"));
        // query 参数 fromPage 在基底下被继承保留
        assertFalse(o2.warnings.isEmpty());
    }

    @Test
    void strictModeThrowsOnBadItemAndSalvageModeKeepsValidOnes() {
        AiApiCasePromptService.RawModelOutput raw = new AiApiCasePromptService.RawModelOutput();
        raw.add = new ArrayList<>(List.of(addDraft("正常", "{\"a\":1}", "200"),
                addDraft("坏断言", "{\"a\":2}", "not-a-status")));

        assertThrows(IllegalArgumentException.class,
                () -> merger.apply(raw, List.of(), base(), null, List.of(), List.of(), false));

        ApiCasePoolMerger.MergeOutcome salvaged = merger.apply(raw, List.of(), base(), null, List.of(),
                List.of(), true);
        assertEquals(1, salvaged.addedCount);
        assertEquals(1, salvaged.newPool.size());
        assertEquals("正常", salvaged.newPool.get(0).getApiName());
        assertFalse(salvaged.warnings.isEmpty());
    }

    @Test
    void postGenerationFormatValidationCatchesBadFinalCaseFormat() {
        ApiCaseFormatValidator fv = new ApiCaseFormatValidator();
        AiApiCasePromptService.RawModelOutput raw = new AiApiCasePromptService.RawModelOutput();
        ApiCaseDraft ok = addDraft("合格", "{\"a\":1}", "200");
        raw.add = new ArrayList<>(List.of(ok));
        ApiCasePoolMerger.MergeOutcome out = merger.apply(raw, List.of(), base(), null, List.of(),
                List.of(), false);

        // 人为破坏最终用例字段 -> 格式校验器必须拦截
        ApiCaseDraft broken = out.newPool.get(0);
        broken.setRequestPath("");
        assertThrows(IllegalArgumentException.class, () -> fv.validate(broken));
        broken.setRequestPath("/x".repeat(300));
        assertThrows(IllegalArgumentException.class, () -> fv.validate(broken));
        broken.setRequestPath("/login");
        broken.getBody().setJson("{broken");
        assertThrows(IllegalArgumentException.class, () -> fv.validate(broken));
        broken.getBody().setJson("{\"a\":1}");
        broken.getApiResultAssert().get(0).setAssertRelationship(null);
        assertThrows(IllegalArgumentException.class, () -> fv.validate(broken));
    }

    @Test
    void manualEditUsesTopLevelApiRequestFieldsDirectly() {
        AiApiCasePromptService.RawModelOutput raw = new AiApiCasePromptService.RawModelOutput();
        raw.add = new ArrayList<>(List.of(addDraft("初始名", "{\"a\":1}", "200")));
        ApiCaseDraft existing = merger.apply(raw, List.of(), base(), null, List.of(), List.of(), false)
                .newPool.get(0);

        // 前端直接传用例列表格式的平铺字段（不带 overrides）
        ApiCaseDraft edit = new ApiCaseDraft();
        edit.setDraftId(existing.getDraftId());
        edit.setApiName("手工改后的用例名");
        AssertParameter editAssert = new AssertParameter();
        editAssert.setApiAssertType(ApiAssertType.BODY);
        editAssert.setField("$.code");
        editAssert.setAssertRelationship(com.mokatest.platform.demos.enums.AssertRelationship.EQUALS);
        editAssert.setAssertValue("1000");
        edit.setApiResultAssert(List.of(editAssert));

        ApiCaseDraft saved = merger.applyManualEdit(existing, edit, base(), null, List.of());
        assertEquals("手工改后的用例名", saved.getApiName());
        assertEquals(1, saved.getApiResultAssert().size());
        assertEquals(ApiAssertType.BODY, saved.getApiResultAssert().get(0).getApiAssertType());
        assertEquals("初始名", existing.getApiName());

        // 平铺编辑传入坏 JSON 时格式校验拒绝
        edit.setBody(new Body(BodyMode.JSON, null, null, "{bad", null, null));
        assertThrows(IllegalArgumentException.class,
                () -> merger.applyManualEdit(existing, edit, base(), null, List.of()));
    }
}
