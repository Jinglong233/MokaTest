package com.mokatest.platform.demos.ai.apicase.service;

import com.alibaba.fastjson.JSON;
import com.jayway.jsonpath.JsonPath;
import com.mokatest.platform.demos.ai.apicase.dto.ApiCaseDraft;
import com.mokatest.platform.demos.ai.apicase.dto.FixedParam;
import com.mokatest.platform.demos.api.domain.apiEnum.ApiAssertType;
import com.mokatest.platform.demos.api.domain.apiEnum.ExtractType;
import com.mokatest.platform.demos.api.domain.apiEnum.ParameterType;
import com.mokatest.platform.demos.api.domain.requestModel.ApiExtraction;
import com.mokatest.platform.demos.api.domain.requestModel.AssertParameter;
import com.mokatest.platform.demos.enums.AssertRelationship;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 草稿严格校验器：非法枚举、坏 JSONPath/正则/断言组合直接抛错（供回炉或拒绝保存），不做静默兜底。
 */
@Component
public class ApiCaseDraftValidator {

    public static final Set<String> CATEGORIES = Set.of(
            "POSITIVE", "REQUIRED", "BOUNDARY", "TYPE", "ENUM", "FORMAT", "AUTH", "BIZ_RULE", "SECURITY");

    private static final Set<String> ASSERT_TYPES = Set.of("STATUS_CODE", "BODY", "HEADER", "RESPONSE_TIME");
    private static final Pattern VARIABLE_NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]{0,63}");

    public ApiCaseDraft validateAndNormalize(ApiCaseDraft draft) {
        return validatePatch(draft, true);
    }

    public ApiCaseDraft validatePatch(ApiCaseDraft draft, boolean requireAssertions) {
        if (draft == null) {
            throw new IllegalArgumentException("用例草稿不能为空");
        }
        if (StringUtils.isBlank(draft.getApiName())) {
            throw new IllegalArgumentException("用例名称（apiName）不能为空");
        }
        String name = draft.getApiName().trim();
        if (name.length() > 100) {
            throw new IllegalArgumentException("用例名称超过 100 字符上限：" + name.substring(0, 30) + "…");
        }
        draft.setApiName(name);

        String category;
        String rawCaseType = draft.getCaseType() == null ? "" : draft.getCaseType().trim().toUpperCase();
        if (!rawCaseType.isEmpty()) {
            ApiCaseTypeCatalog.TypeItem typeItem = ApiCaseTypeCatalog.find(rawCaseType);
            if (typeItem == null) {
                throw new IllegalArgumentException("用例「" + name + "」的 caseType 非法：" + draft.getCaseType());
            }
            draft.setCaseType(typeItem.code());
            category = typeItem.category();
        } else {
            category = draft.getCategory() == null ? "" : draft.getCategory().trim().toUpperCase();
            if (!CATEGORIES.contains(category)) {
                throw new IllegalArgumentException("用例「" + name + "」的 category 非法：" + draft.getCategory());
            }
            draft.setCaseType(ApiCaseTypeCatalog.defaultCaseTypeForCategory(category));
        }
        draft.setCategory(category);

        // 统一深拷贝可变结构，避免规范化过程改动调用方列表或池内共享子对象
        draft.setOverrides(copyOverrides(draft.getOverrides()));
        draft.setAssertions(copyAsserts(draft.getAssertions()));
        draft.setExtractions(copyExtracts(draft.getExtractions()));
        validateParams(draft.getOverrides().getSetQuery(), "setQuery");
        validateParams(draft.getOverrides().getSetHeaders(), "setHeaders");
        validateParams(draft.getOverrides().getSetCookies(), "setCookies");
        normalizeNames(draft.getOverrides().getRemoveQueryNames(), "removeQueryNames");
        normalizeNames(draft.getOverrides().getRemoveHeaderNames(), "removeHeaderNames");
        normalizeNames(draft.getOverrides().getRemoveCookieNames(), "removeCookieNames");

        if (StringUtils.isNotBlank(draft.getOverrides().getBodyJson())) {
            try {
                Object parsed = JSON.parse(draft.getOverrides().getBodyJson());
                if (parsed == null) {
                    throw new IllegalArgumentException("JSON null 不允许");
                }
                draft.getOverrides().setBodyJson(JSON.toJSONString(parsed));
            } catch (Exception e) {
                throw new IllegalArgumentException("用例「" + name + "」的 bodyJson 不是合法 JSON");
            }
        }

        if (requireAssertions && (draft.getAssertions() == null || draft.getAssertions().isEmpty())) {
            throw new IllegalArgumentException("用例「" + name + "」至少需要一条断言");
        }
        if (!requireAssertions && draft.getAssertions() == null) {
            draft.setAssertions(null);
            return draft;
        }
        if (draft.getAssertions() != null && draft.getAssertions().isEmpty()) {
            throw new IllegalArgumentException("用例「" + name + "」断言列表不能为空数组（需至少 1 条）");
        }
        if (draft.getAssertions().size() > 30) {
            throw new IllegalArgumentException("用例「" + name + "」断言数量超过 30 条上限");
        }
        for (ApiCaseDraft.AssertItem item : draft.getAssertions()) {
            normalizeAssert(name, item);
        }

        if (draft.getExtractions() != null) {
            if (draft.getExtractions().size() > 20) {
                throw new IllegalArgumentException("用例「" + name + "」提取规则超过 20 条上限");
            }
            for (ApiCaseDraft.ExtractItem item : draft.getExtractions()) {
                normalizeExtract(name, item);
            }
        }
        return draft;
    }

    public List<FixedParam> normalizeFixedParams(List<FixedParam> fixedParams) {
        List<FixedParam> result = new ArrayList<>();
        if (fixedParams == null) {
            return result;
        }
        for (FixedParam fp : fixedParams) {
            if (fp == null || StringUtils.isBlank(fp.getName())) {
                throw new IllegalArgumentException("固定入参名称不能为空");
            }
            String in = StringUtils.isBlank(fp.getIn()) ? "query" : fp.getIn().trim().toLowerCase();
            if (!Set.of("query", "header", "body").contains(in)) {
                throw new IllegalArgumentException("固定入参 in 只支持 query/header/body：" + fp.getIn());
            }
            FixedParam normalized = new FixedParam();
            normalized.setIn(in);
            normalized.setName(fp.getName().trim());
            normalized.setValue(fp.getValue() == null ? "" : fp.getValue());
            result.add(normalized);
        }
        return result;
    }

    public static List<AssertParameter> toAssertParameters(List<ApiCaseDraft.AssertItem> items) {
        List<AssertParameter> list = new ArrayList<>();
        if (items == null) {
            return list;
        }
        for (ApiCaseDraft.AssertItem item : items) {
            AssertParameter p = new AssertParameter();
            p.setApiAssertType(ApiAssertType.valueOf(item.getApiAssertType()));
            p.setField(StringUtils.isBlank(item.getField()) ? null : item.getField().trim());
            p.setAssertRelationship(AssertRelationship.valueOf(item.getAssertRelationship()));
            p.setAssertValue(item.getAssertValue());
            p.setDisabled(false);
            list.add(p);
        }
        return list;
    }

    public static List<ApiExtraction> toExtractions(List<ApiCaseDraft.ExtractItem> items) {
        List<ApiExtraction> list = new ArrayList<>();
        if (items == null) {
            return list;
        }
        for (ApiCaseDraft.ExtractItem item : items) {
            ApiExtraction e = new ApiExtraction();
            e.setType(ExtractType.valueOf(item.getType()));
            e.setExpression(StringUtils.isBlank(item.getExpression()) ? null : item.getExpression().trim());
            e.setVariableName(item.getVariableName().trim());
            e.setDefaultValue(item.getDefaultValue());
            e.setDisabled(false);
            list.add(e);
        }
        return list;
    }

    private void validateParams(List<ApiCaseDraft.ParamItem> items, String label) {
        if (items == null) {
            return;
        }
        for (ApiCaseDraft.ParamItem item : items) {
            if (item == null || StringUtils.isBlank(item.getName())) {
                throw new IllegalArgumentException(label + " 中存在未命名参数");
            }
            item.setName(item.getName().trim());
            item.setValue(item.getValue() == null ? "" : item.getValue());
            if (StringUtils.isNotBlank(item.getType())) {
                try {
                    item.setType(ParameterType.valueOf(item.getType().trim().toUpperCase()).name());
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException(label + " 参数「" + item.getName() + "」type 非法：" + item.getType());
                }
            } else {
                item.setType(null);
            }
        }
    }

    private void normalizeNames(List<String> names, String label) {
        if (names == null) {
            return;
        }
        for (int i = 0; i < names.size(); i++) {
            String n = names.get(i);
            if (StringUtils.isBlank(n)) {
                throw new IllegalArgumentException(label + " 包含空参数名");
            }
            names.set(i, n.trim());
        }
    }

    private void normalizeAssert(String caseName, ApiCaseDraft.AssertItem item) {
        if (item == null || StringUtils.isBlank(item.getApiAssertType())) {
            throw new IllegalArgumentException("用例「" + caseName + "」存在缺少 apiAssertType 的断言");
        }
        String type = item.getApiAssertType().trim().toUpperCase();
        if (!ASSERT_TYPES.contains(type)) {
            throw new IllegalArgumentException("用例「" + caseName + "」不支持的断言类型：" + item.getApiAssertType()
                    + "（仅支持 STATUS_CODE/BODY/HEADER/RESPONSE_TIME）");
        }
        item.setApiAssertType(type);

        String rel = StringUtils.isBlank(item.getAssertRelationship())
                ? "EQUALS" : item.getAssertRelationship().trim().toUpperCase();
        try {
            AssertRelationship.valueOf(rel);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("用例「" + caseName + "」断言关系非法：" + item.getAssertRelationship());
        }
        item.setAssertRelationship(rel);

        String value = item.getAssertValue() == null ? "" : item.getAssertValue().trim();
        item.setAssertValue(value);
        String field = item.getField() == null ? "" : item.getField().trim();
        item.setField(field.isEmpty() ? null : field);

        switch (type) {
            case "STATUS_CODE" -> {
                int code;
                try {
                    code = Integer.parseInt(value);
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("用例「" + caseName + "」状态码断言值必须是整数：" + value);
                }
                if (code < 100 || code > 599) {
                    throw new IllegalArgumentException("用例「" + caseName + "」状态码断言值超出范围：" + code);
                }
                if (Set.of("CONTAINS", "NOT_CONTAINS", "REGULAR").contains(rel)) {
                    throw new IllegalArgumentException("用例「" + caseName + "」状态码断言不支持关系 " + rel);
                }
            }
            case "BODY" -> {
                if (item.getField() == null || !item.getField().startsWith("$")) {
                    throw new IllegalArgumentException("用例「" + caseName + "」BODY 断言 field 必须是以 $ 开头的 JSONPath");
                }
                try {
                    JsonPath.compile(item.getField());
                } catch (Exception e) {
                    throw new IllegalArgumentException("用例「" + caseName + "」JSONPath 非法：" + item.getField());
                }
            }
            case "HEADER" -> {
                if (item.getField() == null) {
                    throw new IllegalArgumentException("用例「" + caseName + "」HEADER 断言必须指定响应头名称");
                }
            }
            case "RESPONSE_TIME" -> {
                if (!Set.of("GT", "GE", "LT", "LE").contains(rel)) {
                    throw new IllegalArgumentException("用例「" + caseName + "」RESPONSE_TIME 断言关系仅支持 GT/GE/LT/LE");
                }
            }
            default -> throw new IllegalArgumentException("不支持的断言类型：" + type);
        }

        if (Set.of("GT", "LT", "GE", "LE").contains(rel)) {
            requireNumber(caseName, value, rel);
        }
        if ("REGULAR".equals(rel)) {
            try {
                Pattern.compile(value);
            } catch (Exception e) {
                throw new IllegalArgumentException("用例「" + caseName + "」正则表达式非法：" + value);
            }
        }
    }

    private void normalizeExtract(String caseName, ApiCaseDraft.ExtractItem item) {
        if (item == null || StringUtils.isBlank(item.getType())) {
            throw new IllegalArgumentException("用例「" + caseName + "」提取规则缺少 type");
        }
        ExtractType type;
        try {
            type = ExtractType.valueOf(item.getType().trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("用例「" + caseName + "」提取类型非法：" + item.getType());
        }
        item.setType(type.name());
        if (StringUtils.isBlank(item.getVariableName())
                || !VARIABLE_NAME.matcher(item.getVariableName().trim()).matches()) {
            throw new IllegalArgumentException("用例「" + caseName + "」提取变量名非法：" + item.getVariableName());
        }
        item.setVariableName(item.getVariableName().trim());

        String expr = StringUtils.isBlank(item.getExpression()) ? "" : item.getExpression().trim();
        switch (type) {
            case JSON_PATH -> {
                if (!expr.startsWith("$")) {
                    throw new IllegalArgumentException("用例「" + caseName + "」JSON_PATH 提取表达式必须以 $ 开头");
                }
                try {
                    JsonPath.compile(expr);
                } catch (Exception e) {
                    throw new IllegalArgumentException("用例「" + caseName + "」提取 JSONPath 非法：" + expr);
                }
            }
            case REGEX -> {
                if (expr.isEmpty()) {
                    throw new IllegalArgumentException("用例「" + caseName + "」REGEX 提取表达式不能为空");
                }
                try {
                    Pattern.compile(expr);
                } catch (Exception e) {
                    throw new IllegalArgumentException("用例「" + caseName + "」提取正则非法：" + expr);
                }
            }
            case HEADER, COOKIE -> {
                if (expr.isEmpty()) {
                    throw new IllegalArgumentException("用例「" + caseName + "」HEADER/COOKIE 提取必须填写名称");
                }
            }
            case STATUS_CODE -> expr = "";
        }
        item.setExpression(expr.isEmpty() ? null : expr);
    }

    private void requireNumber(String caseName, String value, String rel) {
        try {
            double d = Double.parseDouble(value);
            if (Double.isNaN(d) || Double.isInfinite(d)) {
                throw new NumberFormatException("NaN/Infinity");
            }
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("用例「" + caseName + "」关系 " + rel + " 的断言值必须是数值：" + value);
        }
    }

    private ApiCaseDraft.Overrides copyOverrides(ApiCaseDraft.Overrides ov) {
        ApiCaseDraft.Overrides copy = new ApiCaseDraft.Overrides();
        if (ov == null) {
            return copy;
        }
        copy.setSetQuery(copyParams(ov.getSetQuery()));
        copy.setRemoveQueryNames(copyStrings(ov.getRemoveQueryNames()));
        copy.setSetHeaders(copyParams(ov.getSetHeaders()));
        copy.setRemoveHeaderNames(copyStrings(ov.getRemoveHeaderNames()));
        copy.setSetCookies(copyParams(ov.getSetCookies()));
        copy.setRemoveCookieNames(copyStrings(ov.getRemoveCookieNames()));
        copy.setBodyJson(ov.getBodyJson());
        copy.setClearAuth(ov.getClearAuth());
        return copy;
    }

    private List<ApiCaseDraft.ParamItem> copyParams(List<ApiCaseDraft.ParamItem> items) {
        if (items == null) return null;
        List<ApiCaseDraft.ParamItem> copy = new ArrayList<>();
        for (ApiCaseDraft.ParamItem item : items) {
            if (item == null) {
                copy.add(null);
                continue;
            }
            ApiCaseDraft.ParamItem p = new ApiCaseDraft.ParamItem();
            p.setName(item.getName());
            p.setValue(item.getValue());
            p.setType(item.getType());
            p.setDisabled(item.getDisabled());
            copy.add(p);
        }
        return copy;
    }

    private List<String> copyStrings(List<String> items) {
        return items == null ? null : new ArrayList<>(items);
    }

    private List<ApiCaseDraft.AssertItem> copyAsserts(List<ApiCaseDraft.AssertItem> items) {
        if (items == null) return null;
        List<ApiCaseDraft.AssertItem> copy = new ArrayList<>();
        for (ApiCaseDraft.AssertItem item : items) {
            if (item == null) {
                copy.add(null);
                continue;
            }
            ApiCaseDraft.AssertItem a = new ApiCaseDraft.AssertItem();
            a.setApiAssertType(item.getApiAssertType());
            a.setField(item.getField());
            a.setAssertRelationship(item.getAssertRelationship());
            a.setAssertValue(item.getAssertValue());
            copy.add(a);
        }
        return copy;
    }

    private List<ApiCaseDraft.ExtractItem> copyExtracts(List<ApiCaseDraft.ExtractItem> items) {
        if (items == null) return null;
        List<ApiCaseDraft.ExtractItem> copy = new ArrayList<>();
        for (ApiCaseDraft.ExtractItem item : items) {
            if (item == null) {
                copy.add(null);
                continue;
            }
            ApiCaseDraft.ExtractItem e = new ApiCaseDraft.ExtractItem();
            e.setType(item.getType());
            e.setExpression(item.getExpression());
            e.setVariableName(item.getVariableName());
            e.setDefaultValue(item.getDefaultValue());
            copy.add(e);
        }
        return copy;
    }
}
