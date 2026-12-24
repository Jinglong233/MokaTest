package com.mokatest.platform.demos.ai.apicase.service;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mokatest.platform.demos.ai.apicase.dto.ApiCaseDraft;
import com.mokatest.platform.demos.ai.apicase.dto.FixedParam;
import com.mokatest.platform.demos.api.domain.ApiRequest;
import com.mokatest.platform.demos.api.domain.apiEnum.ApiNodeType;
import com.mokatest.platform.demos.api.domain.apiEnum.ApiType;
import com.mokatest.platform.demos.api.domain.apiEnum.BodyMode;
import com.mokatest.platform.demos.api.domain.apiEnum.ParameterType;
import com.mokatest.platform.demos.api.domain.requestModel.Body;
import com.mokatest.platform.demos.api.domain.requestModel.RequestExecuteInfo;
import com.mokatest.platform.demos.api.domain.requestModel.RequestParameter;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 草稿补丁 → 标准用例（ApiRequest 结构）物化器。
 * 生成的草稿对象自身即携带完整用例字段，预览、格式校验、试跑、采纳共用同一份结构。
 */
@Component
public class ApiCaseDraftMaterializer {

    private final ObjectMapper objectMapper = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    /** 模型补丁物化为标准 ApiRequest 实体 */
    public ApiRequest materialize(ApiCaseDraft patchDraft, ApiRequest baseSnapshot, Integer envIdOverride,
                                  List<FixedParam> fixedParams) {
        ApiRequest target = deepCopyAs(baseSnapshot, ApiRequest.class);
        target.setApiName(patchDraft.getApiName() != null ? patchDraft.getApiName().trim() : null);
        target.setCaseType(patchDraft.getCaseType());
        if (patchDraft.getCaseType() != null) {
            ApiCaseTypeCatalog.TypeItem item = ApiCaseTypeCatalog.find(patchDraft.getCaseType());
            if (item != null) patchDraft.setCategory(item.category());
        }
        applyOverrides(target, patchDraft.getOverrides());
        if (patchDraft.getAssertions() != null) {
            target.setApiResultAssert(ApiCaseDraftValidator.toAssertParameters(patchDraft.getAssertions()));
        }
        if (patchDraft.getExtractions() != null) {
            target.setAssociationExtraction(ApiCaseDraftValidator.toExtractions(patchDraft.getExtractions()));
        }
        List<String> fixedWarnings = finalizeEntity(target, baseSnapshot, envIdOverride, fixedParams,
                patchDraft.getCategory(), patchDraft.getExtractions() != null);
        if (!fixedWarnings.isEmpty()) patchDraft.setWarnings(fixedWarnings);
        return target;
    }

    /** 模型补丁物化后直接填充到草稿对象（草稿自身就是平铺 ApiRequest 格式） */
    public ApiCaseDraft materializeDraft(ApiCaseDraft patchDraft, ApiRequest baseSnapshot, Integer envIdOverride,
                                         List<FixedParam> fixedParams) {
        String draftId = patchDraft.getDraftId();
        ApiRequest mat = materialize(patchDraft, baseSnapshot, envIdOverride, fixedParams);
        ApiCaseDraft result = objectMapper.convertValue(mat, ApiCaseDraft.class);
        result.setDraftId(draftId);
        result.setDescription(patchDraft.getDescription());
        result.setWarnings(patchDraft.getWarnings());
        return result;
    }

    /** 把模型 update 补丁直接叠加到已物化的完整用例字段上 */
    public void applyUpdatePatch(ApiCaseDraft target, ApiCaseDraft patch, ApiRequest baseSnapshot,
                                 Integer envIdOverride, List<FixedParam> fixedParams) {
        applyOverrides(target, patch.getOverrides());
        if (patch.getAssertions() != null) {
            target.setApiResultAssert(ApiCaseDraftValidator.toAssertParameters(patch.getAssertions()));
        }
        if (patch.getExtractions() != null) {
            target.setAssociationExtraction(ApiCaseDraftValidator.toExtractions(patch.getExtractions()));
        }
        if (StringUtils.isNotBlank(patch.getApiName())) {
            target.setApiName(patch.getApiName().trim());
        }
        if (patch.getCaseType() != null) {
            target.setCaseType(patch.getCaseType());
            ApiCaseTypeCatalog.TypeItem typeItem = ApiCaseTypeCatalog.find(patch.getCaseType());
            if (typeItem != null) patch.setCategory(typeItem.category());
        } else if (target.getCaseType() != null) {
            ApiCaseTypeCatalog.TypeItem typeItem = ApiCaseTypeCatalog.find(target.getCaseType());
            patch.setCategory(typeItem != null ? typeItem.category() : target.getCategory());
        }
        finalizeEntity(target, baseSnapshot, envIdOverride, fixedParams, patch.getCategory(),
                patch.getExtractions() != null);
    }

    /** 手工以标准 ApiRequest 字段提交的编辑（apiName/query/body/apiResultAssert 等直接在顶层）合并 */
    public ApiRequest mergeManualCaseEdit(ApiCaseDraft poolDraft, ApiCaseDraft editItem, ApiRequest baseSnapshot,
                                          Integer envIdOverride, List<FixedParam> fixedParams) {
        ApiCaseDraft merged = objectMapper.convertValue(poolDraft, ApiCaseDraft.class);
        // 若编辑项仍带补丁结构则按补丁叠加，否则按平铺 ApiRequest 字段覆盖
        if (editItem.getOverrides() != null || editItem.getAssertions() != null) {
            applyUpdatePatch(merged, editItem, baseSnapshot, envIdOverride, fixedParams);
        } else {
            if (StringUtils.isNotBlank(editItem.getApiName())) merged.setApiName(editItem.getApiName().trim());
            if (editItem.getQuery() != null) merged.setQuery(deepCopyList(editItem.getQuery()));
            if (editItem.getRequestHeader() != null) merged.setRequestHeader(deepCopyList(editItem.getRequestHeader()));
            if (editItem.getCookies() != null) merged.setCookies(deepCopyList(editItem.getCookies()));
            if (editItem.getBody() != null) merged.setBody(deepCopy(editItem.getBody()));
            if (editItem.getApiResultAssert() != null) {
                merged.setApiResultAssert(deepCopyList(editItem.getApiResultAssert()));
            }
            if (editItem.getAssociationExtraction() != null) {
                merged.setAssociationExtraction(deepCopyList(editItem.getAssociationExtraction()));
            }
            if (editItem.getCaseType() != null) merged.setCaseType(editItem.getCaseType());
            if (editItem.getDescription() != null) merged.setDescription(editItem.getDescription());
            if (merged.getBody() != null && StringUtils.isNotBlank(editItem.getBody() != null
                    ? editItem.getBody().getJson() : null)) {
                // 手写 JSON 与 schemaBinding 同时存在时以手写 JSON 为准
                merged.getBody().setSchemaBinding(null);
            }
            String category = null;
            if (merged.getCaseType() != null) {
                ApiCaseTypeCatalog.TypeItem ti = ApiCaseTypeCatalog.find(merged.getCaseType());
                if (ti != null) category = ti.category();
            }
            finalizeEntity(merged, baseSnapshot, envIdOverride, fixedParams, category, true);
        }
        merged.setDraftId(poolDraft.getDraftId());
        merged.setAdoptedCaseId(poolDraft.getAdoptedCaseId());
        return toPlainApiRequest(merged);
    }

    public ApiRequest toPlainApiRequest(ApiCaseDraft draft) {
        return objectMapper.convertValue(draft, ApiRequest.class);
    }

    public void applyOverrides(ApiRequest target, ApiCaseDraft.Overrides ov) {
        if (ov == null) return;
        target.setRequestHeader(mergeParams(target.getRequestHeader(), ov.getSetHeaders(), ov.getRemoveHeaderNames()));
        target.setQuery(mergeParams(target.getQuery(), ov.getSetQuery(), ov.getRemoveQueryNames()));
        target.setCookies(mergeParams(target.getCookies(), ov.getSetCookies(), ov.getRemoveCookieNames()));
        if (StringUtils.isNotBlank(ov.getBodyJson())) {
            Body body = target.getBody() != null ? target.getBody() : new Body();
            body.setMode(BodyMode.JSON);
            body.setJson(ov.getBodyJson());
            body.setSchemaBinding(null);
            target.setBody(body);
        }
        if (Boolean.TRUE.equals(ov.getClearAuth())) {
            target.setAuthConfig(null);
        }
    }

    public List<String> finalizeEntity(ApiRequest target, ApiRequest base, Integer envIdOverride,
                                       List<FixedParam> fixedParams, String category, boolean extractionsExplicit) {
        target.setId(null);
        target.setSourceDratId(base.getId());
        target.setProjectId(base.getProjectId());
        if (target.getTeamId() == null) target.setTeamId(base.getTeamId() != null ? base.getTeamId() : 0);
        target.setApiNode(ApiNodeType.INTERFACE);
        if (target.getApiType() == null) target.setApiType(ApiType.HTTP);
        target.setParentId(0);
        target.setSort(0);
        target.setSpecSchema(null);
        if (target.getBody() != null && target.getBody().getMode() == null) {
            target.getBody().setMode(BodyMode.NONE);
        }
        normalizeParamValues(target.getQuery());
        normalizeParamValues(target.getRequestHeader());
        normalizeParamValues(target.getCookies());

        if (target.getEnvInfo() != null || envIdOverride != null) {
            RequestExecuteInfo envInfo = target.getEnvInfo() != null
                    ? target.getEnvInfo() : new RequestExecuteInfo();
            if (envIdOverride != null) envInfo.setEnvId(envIdOverride);
            target.setEnvInfo(envInfo);
        }
        if (target.getMockResponse() != null) {
            target.getMockResponse().setEnabled(false);
        }
        if (!"POSITIVE".equals(category)) {
            if (target.getResponseSchema() != null) {
                target.getResponseSchema().setValidateEnabled(false);
            }
            if (!extractionsExplicit) {
                target.setAssociationExtraction(new ArrayList<>());
            }
        }
        return applyFixedParams(target, fixedParams);
    }

    private void normalizeParamValues(List<RequestParameter> params) {
        if (params == null) return;
        for (RequestParameter p : params) {
            if (p != null && p.getValue() == null) p.setValue("");
        }
    }

    private List<String> applyFixedParams(ApiRequest target, List<FixedParam> fixedParams) {
        List<String> warnings = new ArrayList<>();
        if (fixedParams == null || fixedParams.isEmpty()) return warnings;
        for (FixedParam fp : fixedParams) {
            switch (fp.getIn()) {
                case "query" -> upsertParam(target.getQuery() != null ? target.getQuery()
                        : new ArrayList<>(), fp.getName(), fp.getValue(), target::setQuery);
                case "header" -> upsertParam(target.getRequestHeader() != null ? target.getRequestHeader()
                        : new ArrayList<>(), fp.getName(), fp.getValue(), target::setRequestHeader);
                case "body" -> {
                    Body body = target.getBody() != null ? target.getBody() : new Body();
                    try {
                        Object parsed = StringUtils.isNotBlank(body.getJson()) ? JSON.parse(body.getJson()) : new JSONObject();
                        if (parsed instanceof JSONObject obj) {
                            Object existing = obj.get(fp.getName());
                            obj.put(fp.getName(), coerceFixedValue(fp.getValue(), existing));
                            body.setMode(BodyMode.JSON);
                            body.setJson(JSON.toJSONString(obj));
                            body.setSchemaBinding(null);
                            target.setBody(body);
                        } else {
                            warnings.add("固定入参「" + fp.getName() + "」无法写入非对象 JSON Body，已跳过");
                        }
                    } catch (Exception e) {
                        warnings.add("固定入参「" + fp.getName() + "」写入 Body 失败");
                    }
                }
                default -> warnings.add("不支持的固定入参位置：" + fp.getIn());
            }
        }
        return warnings;
    }

    private Object coerceFixedValue(String value, Object existing) {
        if (existing instanceof Number) {
            try {
                return Long.parseLong(value);
            } catch (NumberFormatException e) {
                try {
                    return Double.parseDouble(value);
                } catch (NumberFormatException ignored) {
                    return value;
                }
            }
        }
        if (existing instanceof Boolean) return Boolean.valueOf(value);
        return value;
    }

    private void upsertParam(List<RequestParameter> list, String name, String value,
                             java.util.function.Consumer<List<RequestParameter>> setter) {
        boolean found = false;
        for (RequestParameter p : list) {
            if (p != null && name.equalsIgnoreCase(p.getName())) {
                p.setValue(value);
                p.setDisabled(false);
                found = true;
                break;
            }
        }
        if (!found) {
            RequestParameter p = new RequestParameter();
            p.setName(name);
            p.setValue(value);
            p.setType(ParameterType.STRING);
            p.setDisabled(false);
            list.add(p);
        }
        setter.accept(list);
    }

    private List<RequestParameter> mergeParams(List<RequestParameter> base,
                                               List<ApiCaseDraft.ParamItem> setItems,
                                               List<String> removeNames) {
        Map<String, RequestParameter> ordered = new LinkedHashMap<>();
        if (base != null) {
            for (RequestParameter p : base) {
                if (p != null && p.getName() != null) ordered.put(p.getName(), deepCopy(p));
            }
        }
        if (removeNames != null) {
            for (String name : removeNames) {
                if (name != null) ordered.keySet().removeIf(k -> k.equalsIgnoreCase(name));
            }
        }
        if (setItems != null) {
            for (ApiCaseDraft.ParamItem item : setItems) {
                if (item == null || item.getName() == null) continue;
                RequestParameter existing = ordered.get(item.getName());
                if (existing == null) {
                    for (Map.Entry<String, RequestParameter> e : ordered.entrySet()) {
                        if (e.getKey().equalsIgnoreCase(item.getName())) {
                            existing = e.getValue();
                            break;
                        }
                    }
                }
                RequestParameter p = existing != null ? existing : new RequestParameter();
                if (existing == null) {
                    p.setName(item.getName());
                    ordered.put(item.getName(), p);
                }
                p.setValue(item.getValue() == null ? "" : item.getValue());
                p.setDisabled(Boolean.TRUE.equals(item.getDisabled()));
                if (StringUtils.isNotBlank(item.getType())) {
                    p.setType(ParameterType.valueOf(item.getType()));
                } else if (p.getType() == null) {
                    p.setType(ParameterType.STRING);
                }
            }
        }
        return new ArrayList<>(ordered.values());
    }

    public <T> T deepCopy(T obj) {
        if (obj == null) return null;
        return deepCopyAs(obj, (Class<T>) obj.getClass());
    }

    public <T> T deepCopyAs(Object obj, Class<T> type) {
        if (obj == null) return null;
        return objectMapper.convertValue(obj, type);
    }

    public <T> List<T> copyList(List<T> list) {
        return deepCopyList(list);
    }

    private <T> List<T> deepCopyList(List<T> list) {
        if (list == null) return null;
        List<T> copy = new ArrayList<>();
        for (T item : list) copy.add(deepCopy(item));
        return copy;
    }
}
