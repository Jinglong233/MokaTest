package com.mokatest.platform.demos.ai.apicase.service;

import com.alibaba.fastjson.JSON;
import com.jayway.jsonpath.JsonPath;
import com.mokatest.platform.demos.api.domain.ApiRequest;
import com.mokatest.platform.demos.api.domain.apiEnum.ApiAssertType;
import com.mokatest.platform.demos.api.domain.apiEnum.ApiNodeType;
import com.mokatest.platform.demos.api.domain.apiEnum.ApiType;
import com.mokatest.platform.demos.api.domain.apiEnum.BodyMode;
import com.mokatest.platform.demos.api.domain.apiEnum.ExtractType;
import com.mokatest.platform.demos.api.domain.apiEnum.RequestMethod;
import com.mokatest.platform.demos.api.domain.requestModel.ApiExtraction;
import com.mokatest.platform.demos.api.domain.requestModel.AssertParameter;
import com.mokatest.platform.demos.api.domain.requestModel.Body;
import com.mokatest.platform.demos.api.domain.requestModel.RequestParameter;
import com.mokatest.platform.demos.api.domain.requestModel.ScriptItem;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 最终用例格式校验器：在生成物化之后、手工保存、试跑执行前、采纳落库前统一校验，
 * 确保产出的对象符合接口用例列表（api_request / ApiRequest）结构与数据库约束。
 */
@Component
public class ApiCaseFormatValidator {

    private static final Set<RequestMethod> DB_METHODS = Set.of(
            RequestMethod.GET, RequestMethod.POST, RequestMethod.PUT, RequestMethod.DELETE);
    private static final Set<ApiAssertType> ALLOWED_ASSERTS = Set.of(
            ApiAssertType.STATUS_CODE, ApiAssertType.BODY, ApiAssertType.HEADER, ApiAssertType.RESPONSE_TIME);
    private static final Pattern VARIABLE_NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]{0,63}");

    public void validate(ApiRequest c) {
        if (c == null) {
            throw new IllegalArgumentException("用例对象不能为空");
        }
        String label = StringUtils.defaultIfBlank(c.getApiName(), "(未命名)");
        if (StringUtils.isBlank(c.getApiName()) || c.getApiName().trim().length() > 100) {
            throw new IllegalArgumentException("用例「" + label + "」apiName 必填且长度不能超过 100 字符");
        }
        if (c.getApiNode() != ApiNodeType.INTERFACE) {
            throw new IllegalArgumentException("用例「" + label + "」apiNode 必须为 INTERFACE");
        }
        if (c.getApiType() != null && c.getApiType() != ApiType.HTTP) {
            throw new IllegalArgumentException("用例「" + label + "」apiType 仅支持 HTTP");
        }
        if (c.getRequestMethod() == null || !DB_METHODS.contains(c.getRequestMethod())) {
            throw new IllegalArgumentException("用例「" + label + "」requestMethod 仅支持 GET/POST/PUT/DELETE");
        }
        if (StringUtils.isBlank(c.getRequestPath()) || c.getRequestPath().length() > 500) {
            throw new IllegalArgumentException("用例「" + label + "」requestPath 必填且不能超过 500 字符");
        }
        if (c.getSourceDratId() == null || c.getSourceDratId() <= 0) {
            throw new IllegalArgumentException("用例「" + label + "」缺少来源接口 sourceDratId");
        }
        if (c.getProjectId() == null) {
            throw new IllegalArgumentException("用例「" + label + "」缺少 projectId");
        }
        if (c.getTeamId() == null) {
            throw new IllegalArgumentException("用例「" + label + "」缺少 teamId");
        }
        if (c.getCaseType() != null && ApiCaseTypeCatalog.find(c.getCaseType()) == null) {
            throw new IllegalArgumentException("用例「" + label + "」caseType 非法：" + c.getCaseType());
        }

        validateParams(c.getQuery(), "query");
        validateParams(c.getRequestHeader(), "requestHeader");
        validateParams(c.getCookies(), "cookies");
        validateBody(c.getBody(), label);
        validateAssertions(c.getApiResultAssert(), label);
        validateExtractions(c.getAssociationExtraction(), label);
        validateScripts(c.getPreScript(), "preScript", label);
        validateScripts(c.getPostScript(), "postScript", label);
    }

    private void validateParams(List<RequestParameter> list, String field) {
        if (list == null) {
            return;
        }
        if (list.size() > 200) {
            throw new IllegalArgumentException(field + " 参数数量超过 200 上限");
        }
        for (int i = 0; i < list.size(); i++) {
            RequestParameter p = list.get(i);
            if (p == null || StringUtils.isBlank(p.getName())) {
                throw new IllegalArgumentException(field + "[" + i + "] 参数 name 不能为空");
            }
            if (p.getValue() == null) {
                throw new IllegalArgumentException(field + "[" + i + "] 参数「" + p.getName() + "」value 不能为 null");
            }
        }
    }

    private void validateBody(Body body, String label) {
        if (body == null || body.getMode() == null) {
            throw new IllegalArgumentException("用例「" + label + "」body 及 body.mode 不能为空（无 Body 时 mode=NONE）");
        }
        if (body.getMode() == BodyMode.JSON && StringUtils.isNotBlank(body.getJson())) {
            try {
                Object parsed = JSON.parse(body.getJson());
                if (parsed == null) {
                    throw new IllegalArgumentException("JSON null");
                }
            } catch (Exception e) {
                throw new IllegalArgumentException("用例「" + label + "」body.json 不是合法 JSON 字符串");
            }
        }
    }

    private void validateAssertions(List<AssertParameter> list, String label) {
        if (list == null || list.isEmpty()) {
            throw new IllegalArgumentException("用例「" + label + "」apiResultAssert 至少需要一条断言");
        }
        if (list.size() > 30) {
            throw new IllegalArgumentException("用例「" + label + "」断言数量超过 30 条上限");
        }
        for (int i = 0; i < list.size(); i++) {
            AssertParameter a = list.get(i);
            if (a == null || a.getApiAssertType() == null || !ALLOWED_ASSERTS.contains(a.getApiAssertType())) {
                throw new IllegalArgumentException("用例「" + label + "」apiResultAssert[" + i
                        + "].apiAssertType 非法（仅支持 STATUS_CODE/BODY/HEADER/RESPONSE_TIME）");
            }
            if (a.getAssertRelationship() == null) {
                throw new IllegalArgumentException("用例「" + label + "」apiResultAssert[" + i + "].assertRelationship 不能为空");
            }
            String rel = a.getAssertRelationship().name();
            String value = a.getAssertValue() == null ? "" : a.getAssertValue().trim();
            String field = a.getField() == null ? "" : a.getField().trim();
            String prefix = "用例「" + label + "」apiResultAssert[" + i + "]";
            switch (a.getApiAssertType()) {
                case STATUS_CODE -> {
                    int code;
                    try {
                        code = Integer.parseInt(value);
                    } catch (NumberFormatException e) {
                        throw new IllegalArgumentException(prefix + " 状态码断言值必须是整数：" + value);
                    }
                    if (code < 100 || code > 599) {
                        throw new IllegalArgumentException(prefix + " 状态码超出 100-599 范围：" + code);
                    }
                    if (Set.of("CONTAINS", "NOT_CONTAINS", "REGULAR").contains(rel)) {
                        throw new IllegalArgumentException(prefix + " 状态码断言不支持关系 " + rel);
                    }
                }
                case BODY -> {
                    if (!field.startsWith("$")) {
                        throw new IllegalArgumentException(prefix + " BODY 断言 field 必须是以 $ 开头的 JSONPath");
                    }
                    try {
                        JsonPath.compile(field);
                    } catch (Exception e) {
                        throw new IllegalArgumentException(prefix + " JSONPath 非法：" + field);
                    }
                }
                case HEADER -> {
                    if (field.isEmpty()) {
                        throw new IllegalArgumentException(prefix + " HEADER 断言必须指定 field 响应头名称");
                    }
                }
                case RESPONSE_TIME -> {
                    if (!Set.of("GT", "GE", "LT", "LE").contains(rel)) {
                        throw new IllegalArgumentException(prefix + " RESPONSE_TIME 断言关系仅支持 GT/GE/LT/LE");
                    }
                }
            }
            if (Set.of("GT", "LT", "GE", "LE").contains(rel)) {
                try {
                    double d = Double.parseDouble(value);
                    if (Double.isNaN(d) || Double.isInfinite(d)) throw new NumberFormatException("NaN");
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException(prefix + " 关系 " + rel + " 的 assertValue 必须是数值");
                }
            }
            if ("REGULAR".equals(rel)) {
                try {
                    Pattern.compile(value);
                } catch (Exception e) {
                    throw new IllegalArgumentException(prefix + " 正则表达式非法：" + value);
                }
            }
        }
    }

    private void validateExtractions(List<ApiExtraction> list, String label) {
        if (list == null) {
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            ApiExtraction e = list.get(i);
            String prefix = "用例「" + label + "」associationExtraction[" + i + "]";
            if (e == null || e.getType() == null) {
                throw new IllegalArgumentException(prefix + " type 不能为空");
            }
            if (StringUtils.isBlank(e.getVariableName())
                    || !VARIABLE_NAME.matcher(e.getVariableName().trim()).matches()) {
                throw new IllegalArgumentException(prefix + " variableName 非法：" + e.getVariableName());
            }
            String expr = StringUtils.defaultString(e.getExpression()).trim();
            switch (e.getType()) {
                case JSON_PATH -> {
                    if (!expr.startsWith("$")) {
                        throw new IllegalArgumentException(prefix + " JSON_PATH 表达式必须以 $ 开头");
                    }
                    try {
                        JsonPath.compile(expr);
                    } catch (Exception ex) {
                        throw new IllegalArgumentException(prefix + " JSONPath 非法：" + expr);
                    }
                }
                case REGEX -> {
                    try {
                        if (expr.isEmpty()) throw new IllegalArgumentException("empty");
                        Pattern.compile(expr);
                    } catch (Exception ex) {
                        throw new IllegalArgumentException(prefix + " 正则表达式非法：" + expr);
                    }
                }
                case HEADER, COOKIE -> {
                    if (expr.isEmpty()) throw new IllegalArgumentException(prefix + " expression 不能为空");
                }
                case STATUS_CODE -> {
                    // 状态码提取无需表达式
                }
            }
        }
    }

    private void validateScripts(List<ScriptItem> scripts, String field, String label) {
        if (scripts == null) return;
        for (int i = 0; i < scripts.size(); i++) {
            if (scripts.get(i) == null) {
                throw new IllegalArgumentException("用例「" + label + "」" + field + "[" + i + "] 不能为空");
            }
        }
    }
}
