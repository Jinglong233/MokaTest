package com.mokatest.platform.demos.ai.apicase.service;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mokatest.platform.demos.ai.apicase.dto.ApiCaseAppendRequest;
import com.mokatest.platform.demos.ai.apicase.dto.ApiCaseDraft;
import com.mokatest.platform.demos.ai.apicase.dto.FixedParam;
import com.mokatest.platform.demos.api.domain.ApiRequest;
import com.mokatest.platform.demos.api.domain.requestModel.ApiResponseExample;
import com.mokatest.platform.demos.api.domain.requestModel.Body;
import com.mokatest.platform.demos.api.domain.requestModel.RequestParameter;
import com.mokatest.platform.demos.api.domain.requestModel.ResponseSchema;
import org.apache.commons.lang3.StringUtils;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class AiApiCasePromptService {

    private static final String SYSTEM_PROMPT = loadPrompt();

    private final ObjectMapper objectMapper = new ObjectMapper();

    public String systemPrompt() {
        return SYSTEM_PROMPT;
    }

    public Map<String, Object> buildUserPayload(ApiRequest base, String specSchemaJson,
                                                List<FixedParam> fixedParams,
                                                List<ApiCaseDraft> currentPool,
                                                List<ApiRequest> existingCases,
                                                List<ApiRequest> siblings,
                                                List<Map<String, Object>> rounds,
                                                String instruction,
                                                Integer targetCount,
                                                List<ApiCaseAppendRequest.TrialFeedback> trialFeedback) {
        return buildUserPayload(base, specSchemaJson, fixedParams, currentPool, existingCases, siblings,
                rounds, instruction, targetCount, trialFeedback, null);
    }

    public Map<String, Object> buildUserPayload(ApiRequest base, String specSchemaJson,
                                                List<FixedParam> fixedParams,
                                                List<ApiCaseDraft> currentPool,
                                                List<ApiRequest> existingCases,
                                                List<ApiRequest> siblings,
                                                List<Map<String, Object>> rounds,
                                                String instruction,
                                                Integer targetCount,
                                                List<ApiCaseAppendRequest.TrialFeedback> trialFeedback,
                                                List<ApiCaseTypeCatalog.TypeItem> selectedTypes) {
        Map<String, Object> payload = new LinkedHashMap<>();

        Map<String, Object> api = new LinkedHashMap<>();
        api.put("apiName", base.getApiName());
        api.put("method", base.getRequestMethod());
        api.put("requestPath", base.getRequestPath());
        api.put("apiType", base.getApiType() != null ? base.getApiType().name() : "HTTP");
        api.put("query", sanitizeParams(base.getQuery()));
        api.put("headers", sanitizeParams(base.getRequestHeader()));
        api.put("cookies", sanitizeParams(base.getCookies()));
        if (base.getAuthConfig() != null) {
            api.put("authType", String.valueOf(base.getAuthConfig().getAuthType()));
        }
        Body body = base.getBody();
        if (body != null) {
            Map<String, Object> bodyMap = new LinkedHashMap<>();
            bodyMap.put("mode", body.getMode());
            if (StringUtils.isNotBlank(body.getJson())) {
                bodyMap.put("jsonExample", truncate(maskJsonSecrets(body.getJson()), 6000));
            }
            if (body.getFormData() != null) bodyMap.put("formData", sanitizeParams(body.getFormData()));
            if (body.getXWwwFormUrlencoded() != null) {
                bodyMap.put("urlencoded", sanitizeParams(body.getXWwwFormUrlencoded()));
            }
            if (body.getSchemaBinding() != null
                    && body.getSchemaBinding().getMode() != ResponseSchema.Mode.NONE) {
                bodyMap.put("bodySchemaRule", safeSchemaMap(body.getSchemaBinding()));
            }
            api.put("body", bodyMap);
        }
        payload.put("接口定义", api);

        if (StringUtils.isNotBlank(specSchemaJson)) {
            try {
                payload.put("OpenAPI参数与请求体约束", objectMapper.readValue(specSchemaJson, Map.class));
            } catch (Exception ignored) {
                payload.put("OpenAPI参数与请求体约束原文", truncate(specSchemaJson, 8000));
            }
        }

        if (base.getResponseSchema() != null
                && base.getResponseSchema().getMode() != null
                && base.getResponseSchema().getMode() != ResponseSchema.Mode.NONE) {
            Object schemaMap = safeSchemaMap(base.getResponseSchema());
            if (schemaMap != null) {
                payload.put("响应结构定义", schemaMap);
            }
        }

        List<Map<String, Object>> examples = new ArrayList<>();
        if (base.getResponseExamples() != null) {
            for (ApiResponseExample ex : base.getResponseExamples()) {
                if (ex == null || examples.size() >= 8) continue;
                Map<String, Object> e = new LinkedHashMap<>();
                e.put("statusCode", ex.getStatusCode());
                e.put("description", ex.getDescription());
                e.put("body", truncate(ex.getBody(), 1200));
                examples.add(e);
            }
        }
        payload.put("已声明响应示例", examples);

        List<Map<String, Object>> existing = new ArrayList<>();
        if (existingCases != null) {
            for (ApiRequest c : existingCases) {
                if (c == null || existing.size() >= 30) break;
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("caseName", c.getApiName());
                item.put("query", summarizeParams(c.getQuery()));
                item.put("bodySnippet", truncate(maskJsonSecrets(
                        c.getBody() != null ? c.getBody().getJson() : null), 400));
                List<String> status = new ArrayList<>();
                if (c.getApiResultAssert() != null) {
                    for (var a : c.getApiResultAssert()) {
                        if (a != null && !a.isDisabled()
                                && a.getApiAssertType() == com.mokatest.platform.demos.api.domain.apiEnum.ApiAssertType.STATUS_CODE) {
                            status.add(a.getAssertValue());
                        }
                    }
                }
                item.put("expectedStatus", status);
                existing.add(item);
            }
        }
        payload.put("库内已有用例（防重复）", existing);

        List<Map<String, Object>> siblingList = new ArrayList<>();
        if (siblings != null) {
            for (ApiRequest s : siblings) {
                if (s == null || siblingList.size() >= 10) continue;
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("method", s.getRequestMethod());
                m.put("path", s.getRequestPath());
                m.put("apiName", s.getApiName());
                siblingList.add(m);
            }
        }
        payload.put("同目录参考接口（仅理解业务背景，勿借用字段）", siblingList);

        List<Map<String, Object>> pool = new ArrayList<>();
        if (currentPool != null) {
            for (ApiCaseDraft d : currentPool) {
                if (d == null) continue;
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("draftId", d.getDraftId());
                m.put("apiName", d.getApiName());
                m.put("caseType", d.getCaseType());
                m.put("description", d.getDescription());
                m.put("query", d.getQuery());
                m.put("bodyJson", d.getBody() != null ? d.getBody().getJson() : null);
                m.put("apiResultAssert", d.getApiResultAssert());
                m.put("adopted", d.getAdoptedCaseId() != null);
                pool.add(m);
            }
        }
        payload.put("当前草稿池（平铺用例字段，draftId 用于 update/remove）", pool);

        List<Map<String, Object>> history = new ArrayList<>();
        if (rounds != null) {
            int start = Math.max(0, rounds.size() - 6);
            for (int i = start; i < rounds.size(); i++) {
                Map<String, Object> r = rounds.get(i);
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("instruction", r.get("instruction"));
                m.put("reply", r.get("reply"));
                m.put("status", r.get("status"));
                history.add(m);
            }
        }
        payload.put("近期对话历史", history);

        payload.put("固定入参要求（每条用例必须携带）", fixedParams != null ? fixedParams : List.of());
        if (selectedTypes != null && !selectedTypes.isEmpty()) {
            List<Map<String, Object>> typeRules = new ArrayList<>();
            for (ApiCaseTypeCatalog.TypeItem t : selectedTypes) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("code", t.code());
                m.put("label", t.label());
                m.put("规则", t.rule());
                typeRules.add(m);
            }
            payload.put("本次勾选的用例类型（caseType 只能从这里选）", typeRules);
        }
        if (targetCount != null) {
            payload.put("本轮目标条数（add 参考数量，用户指令另有指定时优先指令）", targetCount);
        }
        if (StringUtils.isNotBlank(instruction)) {
            payload.put("用户本轮指令", instruction.trim());
        }
        if (trialFeedback != null && !trialFeedback.isEmpty()) {
            payload.put("试跑结果反馈（请据此修正草稿入参或断言）", trialFeedback);
        }
        return payload;
    }

    public String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            throw new IllegalStateException("提示词 JSON 序列化失败", e);
        }
    }

    public RawModelOutput parseRaw(String raw) {
        if (StringUtils.isBlank(raw)) {
            throw new IllegalArgumentException("模型输出为空");
        }
        String text = raw.trim();
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw new IllegalArgumentException("模型输出中未找到 JSON 对象");
        }
        JSONObject root;
        try {
            root = JSON.parseObject(text.substring(start, end + 1));
        } catch (Exception e) {
            throw new IllegalArgumentException("模型输出 JSON 解析失败：" + e.getMessage());
        }
        if (root == null) {
            throw new IllegalArgumentException("模型输出不是合法 JSON 对象");
        }
        RawModelOutput out = new RawModelOutput();
        out.reply = StringUtils.defaultIfBlank(root.getString("reply"), "");
        JSONArray unc = root.getJSONArray("uncertainties");
        if (unc != null) {
            for (Object u : unc) {
                if (u != null && StringUtils.isNotBlank(String.valueOf(u))) {
                    out.uncertainties.add(String.valueOf(u).trim());
                }
            }
        }

        JSONArray add = requireArrayOrNull(root, "add");
        if (add != null) {
            for (int i = 0; i < add.size(); i++) {
                JSONObject obj = add.getJSONObject(i);
                if (obj == null) throw new IllegalArgumentException("add 第 " + (i + 1) + " 项不是 JSON 对象");
                out.add.add(toDraft(obj, false));
            }
        }
        JSONArray update = requireArrayOrNull(root, "update");
        if (update != null) {
            for (int i = 0; i < update.size(); i++) {
                JSONObject obj = update.getJSONObject(i);
                if (obj == null || StringUtils.isBlank(obj.getString("draftId"))) {
                    throw new IllegalArgumentException("update 第 " + (i + 1) + " 项缺少有效 draftId");
                }
                out.update.add(toDraft(obj, true));
            }
        }
        JSONArray remove = requireArrayOrNull(root, "removeDraftIds");
        if (remove != null) {
            for (Object r : remove) {
                if (r != null && StringUtils.isNotBlank(String.valueOf(r))) {
                    out.removeDraftIds.add(String.valueOf(r).trim());
                }
            }
        }
        return out;
    }

    /** 解析流式扫描出的单个 add/update 草稿元素 JSON（仅作内部模型补丁输入） */
    public ApiCaseDraft parseSingleItem(String rawItemJson, String arrayKey) {
        if (StringUtils.isBlank(rawItemJson)) {
            throw new IllegalArgumentException("单条用例输出为空");
        }
        JSONObject obj;
        try {
            obj = JSON.parseObject(rawItemJson);
        } catch (Exception e) {
            throw new IllegalArgumentException("单条用例 JSON 解析失败");
        }
        if (obj == null) {
            throw new IllegalArgumentException("单条用例不是 JSON 对象");
        }
        boolean isUpdate = "update".equals(arrayKey);
        if (isUpdate && StringUtils.isBlank(obj.getString("draftId"))) {
            throw new IllegalArgumentException("update 单条缺少 draftId");
        }
        return toDraft(obj, isUpdate);
    }

    private JSONArray requireArrayOrNull(JSONObject root, String key) {
        if (!root.containsKey(key) || root.get(key) == null) {
            return null;
        }
        if (!(root.get(key) instanceof JSONArray arr)) {
            throw new IllegalArgumentException(key + " 必须是数组");
        }
        return arr;
    }

    private ApiCaseDraft toDraft(JSONObject obj, boolean isUpdate) {
        ApiCaseDraft d = new ApiCaseDraft();
        if (isUpdate) {
            d.setDraftId(obj.getString("draftId"));
        }
        d.setApiName(StringUtils.defaultIfBlank(obj.getString("apiName"), obj.getString("caseName")));
        d.setCaseType(obj.getString("caseType"));
        d.setCategory(obj.getString("category"));
        d.setDescription(obj.getString("description"));
        if (obj.containsKey("overrides") && obj.get("overrides") != null) {
            Object ovObj = obj.get("overrides");
            if (!(ovObj instanceof JSONObject ov)) {
                throw new IllegalArgumentException("overrides 必须是对象");
            }
            ApiCaseDraft.Overrides overrides = new ApiCaseDraft.Overrides();
            overrides.setSetQuery(toParams(ov, "setQuery"));
            overrides.setRemoveQueryNames(toStrings(ov, "removeQueryNames"));
            overrides.setSetHeaders(toParams(ov, "setHeaders"));
            overrides.setRemoveHeaderNames(toStrings(ov, "removeHeaderNames"));
            overrides.setSetCookies(toParams(ov, "setCookies"));
            overrides.setRemoveCookieNames(toStrings(ov, "removeCookieNames"));
            if (ov.containsKey("bodyJson")) overrides.setBodyJson(ov.getString("bodyJson"));
            if (ov.containsKey("clearAuth")) overrides.setClearAuth(ov.getBoolean("clearAuth"));
            d.setOverrides(overrides);
        }
        if (obj.get("assertions") instanceof JSONArray arr) {
            List<ApiCaseDraft.AssertItem> list = new ArrayList<>();
            for (Object item : arr) {
                if (!(item instanceof JSONObject a)) {
                    throw new IllegalArgumentException("assertions 元素必须是对象");
                }
                ApiCaseDraft.AssertItem ai = new ApiCaseDraft.AssertItem();
                ai.setApiAssertType(a.getString("apiAssertType"));
                ai.setField(a.getString("field"));
                ai.setAssertRelationship(a.getString("assertRelationship"));
                ai.setAssertValue(a.getString("assertValue"));
                list.add(ai);
            }
            d.setAssertions(list);
        } else if (obj.containsKey("assertions") && obj.get("assertions") != null) {
            throw new IllegalArgumentException("assertions 必须是数组");
        }
        if (obj.get("extractions") instanceof JSONArray arr) {
            List<ApiCaseDraft.ExtractItem> list = new ArrayList<>();
            for (Object item : arr) {
                if (!(item instanceof JSONObject e)) {
                    throw new IllegalArgumentException("extractions 元素必须是对象");
                }
                ApiCaseDraft.ExtractItem ei = new ApiCaseDraft.ExtractItem();
                ei.setType(e.getString("type"));
                ei.setExpression(e.getString("expression"));
                ei.setVariableName(e.getString("variableName"));
                ei.setDefaultValue(e.getString("defaultValue"));
                list.add(ei);
            }
            d.setExtractions(list);
        } else if (obj.containsKey("extractions") && obj.get("extractions") != null) {
            throw new IllegalArgumentException("extractions 必须是数组");
        }
        return d;
    }

    private List<ApiCaseDraft.ParamItem> toParams(JSONObject parent, String key) {
        if (parent.get(key) == null) return null;
        if (!(parent.get(key) instanceof JSONArray arr)) {
            throw new IllegalArgumentException(key + " 必须是数组");
        }
        List<ApiCaseDraft.ParamItem> list = new ArrayList<>();
        for (Object item : arr) {
            if (!(item instanceof JSONObject p)) {
                throw new IllegalArgumentException(key + " 元素必须是对象");
            }
            ApiCaseDraft.ParamItem pi = new ApiCaseDraft.ParamItem();
            pi.setName(p.getString("name"));
            pi.setValue(p.getString("value"));
            pi.setType(p.getString("type"));
            pi.setDisabled(p.getBoolean("disabled"));
            list.add(pi);
        }
        return list;
    }

    private List<String> toStrings(JSONObject parent, String key) {
        if (parent.get(key) == null) return null;
        if (!(parent.get(key) instanceof JSONArray arr)) {
            throw new IllegalArgumentException(key + " 必须是数组");
        }
        List<String> list = new ArrayList<>();
        for (Object item : arr) {
            list.add(item == null ? null : String.valueOf(item));
        }
        return list;
    }

    private List<Map<String, Object>> sanitizeParams(List<RequestParameter> params) {
        List<Map<String, Object>> list = new ArrayList<>();
        if (params == null) return list;
        for (RequestParameter p : params) {
            if (p == null) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", p.getName());
            m.put("value", maskValue(p.getName(), p.getValue()));
            if (p.getType() != null) m.put("type", p.getType().name());
            m.put("disabled", p.isDisabled());
            if (p.getDescription() != null) m.put("description", truncate(p.getDescription(), 200));
            list.add(m);
        }
        return list;
    }

    private String summarizeParams(List<RequestParameter> params) {
        if (params == null || params.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (RequestParameter p : params) {
            if (p == null || p.isDisabled()) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append(p.getName()).append("=").append(maskValue(p.getName(), p.getValue()));
            if (sb.length() > 300) return sb.substring(0, 300) + "...";
        }
        return sb.toString();
    }

    private String maskValue(String name, String value) {
        if (value == null) return "";
        String n = name == null ? "" : name.toLowerCase();
        boolean sensitive = n.contains("authorization") || n.contains("cookie")
                || n.contains("token") || n.contains("secret") || n.contains("password")
                || n.contains("api-key") || n.contains("apikey");
        if (sensitive && !value.startsWith("{{") && !value.startsWith("${") && !value.isEmpty()) {
            return "***";
        }
        return value;
    }

    private String maskJsonSecrets(String json) {
        if (StringUtils.isBlank(json)) return json;
        try {
            Object parsed = JSON.parse(json);
            Object masked = maskJsonNode(parsed);
            return JSON.toJSONString(masked);
        } catch (Exception e) {
            return json;
        }
    }

    @SuppressWarnings("unchecked")
    private Object maskJsonNode(Object node) {
        if (node instanceof JSONObject obj) {
            JSONObject copy = new JSONObject(new LinkedHashMap<>());
            for (Map.Entry<String, Object> e : obj.entrySet()) {
                copy.put(e.getKey(), maskByKey(e.getKey(), e.getValue()));
            }
            return copy;
        }
        if (node instanceof Map<?, ?> map) {
            JSONObject copy = new JSONObject(new LinkedHashMap<>());
            for (Map.Entry<?, ?> e : map.entrySet()) {
                copy.put(String.valueOf(e.getKey()), maskByKey(String.valueOf(e.getKey()), e.getValue()));
            }
            return copy;
        }
        if (node instanceof List<?> list) {
            List<Object> out = new ArrayList<>();
            for (Object o : list) out.add(maskJsonNode(o));
            return out;
        }
        return node;
    }

    private Object maskByKey(String key, Object val) {
        String k = key.toLowerCase();
        boolean sensitive = k.contains("password") || k.contains("passwd") || k.equals("pwd")
                || k.contains("secret") || (k.contains("token") && !k.contains("tokenname"));
        if (sensitive && val instanceof String s && !s.isEmpty()
                && !s.startsWith("{{") && !s.startsWith("${")) {
            return "***";
        }
        return maskJsonNode(val);
    }

    private Object safeSchemaMap(ResponseSchema schema) {
        try {
            String json = objectMapper.writeValueAsString(schema);
            if (json.length() <= 6000) {
                return objectMapper.readValue(json, Map.class);
            }
            return truncate(json, 6000);
        } catch (Exception ignored) {
            return null;
        }
    }

    private String truncate(String s, int max) {
        if (s == null || s.length() <= max) return s;
        return s.substring(0, max) + "...";
    }

    private static String loadPrompt() {
        try (InputStream in = new ClassPathResource("prompts/apicase/api-case-gen.md").getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("加载 AI 接口用例提示词失败", e);
        }
    }

    public static class RawModelOutput {
        public String reply;
        public List<ApiCaseDraft> add = new ArrayList<>();
        public List<ApiCaseDraft> update = new ArrayList<>();
        public List<String> removeDraftIds = new ArrayList<>();
        public List<String> uncertainties = new ArrayList<>();
    }
}
