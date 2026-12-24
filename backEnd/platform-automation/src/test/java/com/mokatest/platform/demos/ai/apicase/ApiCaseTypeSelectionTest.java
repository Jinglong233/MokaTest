package com.mokatest.platform.demos.ai.apicase;

import com.mokatest.platform.demos.ai.apicase.dto.ApiCaseDraft;
import com.mokatest.platform.demos.ai.apicase.service.AiApiCasePromptService;
import com.mokatest.platform.demos.ai.apicase.service.ApiCaseDraftMaterializer;
import com.mokatest.platform.demos.ai.apicase.service.ApiCaseDraftValidator;
import com.mokatest.platform.demos.ai.apicase.service.ApiCaseFormatValidator;
import com.mokatest.platform.demos.ai.apicase.service.ApiCasePoolMerger;
import com.mokatest.platform.demos.ai.apicase.service.ApiCaseTypeCatalog;
import com.mokatest.platform.demos.api.domain.ApiRequest;
import com.mokatest.platform.demos.api.domain.apiEnum.ApiNodeType;
import com.mokatest.platform.demos.api.domain.apiEnum.RequestMethod;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ApiCaseTypeSelectionTest {

    private final ApiCaseDraftMaterializer materializer = new ApiCaseDraftMaterializer();
    private final ApiCaseDraftValidator validator = new ApiCaseDraftValidator();
    private final ApiCasePoolMerger merger = new ApiCasePoolMerger(validator, materializer,
            new ApiCaseFormatValidator());

    @Test
    void catalogHasUniqueCodesExpectedLabelsGroupsAndDefaults() {
        List<ApiCaseTypeCatalog.TypeItem> all = ApiCaseTypeCatalog.all();
        assertEquals(17, all.size());
        assertEquals(17, all.stream().map(ApiCaseTypeCatalog.TypeItem::code).distinct().count());

        Map<String, String> labels = new java.util.HashMap<>();
        for (var item : all) labels.put(item.code(), item.label());
        assertEquals("无效值", labels.get("INVALID_VALUE"));
        assertEquals("字符串过长", labels.get("STRING_TOO_LONG"));
        assertEquals("字符串过短", labels.get("STRING_TOO_SHORT"));

        List<ApiCaseTypeCatalog.GroupView> tree = ApiCaseTypeCatalog.treeView();
        assertEquals(List.of("POSITIVE", "NEGATIVE", "BOUNDARY", "SECURITY"),
                tree.stream().map(ApiCaseTypeCatalog.GroupView::group).toList());
        int leafCount = tree.stream().mapToInt(g -> g.children().size()).sum();
        assertEquals(17, leafCount);

        for (String category : ApiCaseDraftValidator.CATEGORIES) {
            assertNotNull(ApiCaseTypeCatalog.find(ApiCaseTypeCatalog.defaultCaseTypeForCategory(category)));
        }

        List<ApiCaseTypeCatalog.TypeItem> resolved = ApiCaseTypeCatalog.resolveSelected(
                List.of("string_too_long", "INVALID_VALUE", "string_too_long"));
        assertEquals(List.of("STRING_TOO_LONG", "INVALID_VALUE"),
                resolved.stream().map(ApiCaseTypeCatalog.TypeItem::code).toList());
        assertThrows(IllegalArgumentException.class,
                () -> ApiCaseTypeCatalog.resolveSelected(List.of("NOT_A_TYPE")));
    }

    @Test
    void mergerFiltersUnselectedTypesAndDerivesCategoryFromCaseType() {
        Set<String> allowed = new HashSet<>(Set.of("STRING_TOO_LONG", "INVALID_VALUE"));
        AiApiCasePromptService.RawModelOutput raw = new AiApiCasePromptService.RawModelOutput();
        ApiCaseDraft longStr = draft("remark超长", "string_too_long", "{\"remark\":\"aaaaa\"}");
        longStr.setCategory("POSITIVE"); // 故意给错误 category，服务端应以 caseType 推导覆盖
        ApiCaseDraft invalid = draft("邮箱格式无效", "INVALID_VALUE", "{\"email\":\"not-email\"}");
        ApiCaseDraft sql = draft("SQL注入", "SQL_INJECTION", "{\"q\":\"' OR 1=1--\"}");
        raw.add = new ArrayList<>(List.of(longStr, invalid, sql));

        // 严格模式：混入未勾选类型直接抛错回炉
        assertThrows(IllegalArgumentException.class, () -> merger.apply(
                raw, List.of(), base(), null, List.of(), List.of(), false, allowed));

        // 挽救模式：剔除未勾选类型，保留勾选内草稿
        ApiCasePoolMerger.MergeOutcome outcome = merger.apply(
                raw, List.of(), base(), null, List.of(), List.of(), true, allowed);

        assertEquals(2, outcome.newPool.size());
        ApiCaseDraft kept = outcome.newPool.get(0);
        assertEquals("STRING_TOO_LONG", kept.getCaseType());
        assertEquals("FORMAT", ApiCaseTypeCatalog.find(kept.getCaseType()).category());
        assertEquals("STRING_TOO_LONG", kept.getCaseType());
        assertFalse(outcome.warnings.isEmpty());
        assertTrue(outcome.warnings.stream().anyMatch(w -> w.contains("不在本次勾选")));
    }

    @Test
    void promptPayloadContainsOnlySelectedTypeRules() {
        List<ApiCaseTypeCatalog.TypeItem> selected =
                ApiCaseTypeCatalog.resolveSelected(List.of("STRING_TOO_LONG"));
        AiApiCasePromptService promptService = new AiApiCasePromptService();
        Map<String, Object> payload = promptService.buildUserPayload(base(), null, List.of(), List.of(),
                List.of(), List.of(), List.of(), "生成", 3, null, selected);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rules = (List<Map<String, Object>>) payload.get("本次勾选的用例类型（caseType 只能从这里选）");
        assertNotNull(rules);
        assertEquals(1, rules.size());
        assertEquals("STRING_TOO_LONG", rules.get(0).get("code"));
    }

    private ApiCaseDraft draft(String name, String caseType, String bodyJson) {
        ApiCaseDraft d = new ApiCaseDraft();
        d.setApiName(name);
        d.setCaseType(caseType);
        ApiCaseDraft.Overrides ov = new ApiCaseDraft.Overrides();
        ov.setBodyJson(bodyJson);
        d.setOverrides(ov);
        ApiCaseDraft.AssertItem a = new ApiCaseDraft.AssertItem();
        a.setApiAssertType("STATUS_CODE");
        a.setAssertRelationship("EQUALS");
        a.setAssertValue("400");
        d.setAssertions(List.of(a));
        return d;
    }

    private ApiRequest base() {
        ApiRequest api = new ApiRequest();
        api.setId(1);
        api.setProjectId(1);
        api.setTeamId(1);
        api.setApiNode(ApiNodeType.INTERFACE);
        api.setRequestMethod(RequestMethod.POST);
        api.setRequestPath("/test");
        return api;
    }
}
