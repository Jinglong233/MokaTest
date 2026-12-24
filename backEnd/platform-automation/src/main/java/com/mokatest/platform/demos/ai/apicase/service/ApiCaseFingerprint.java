package com.mokatest.platform.demos.ai.apicase.service;

import com.alibaba.fastjson.JSON;
import com.mokatest.platform.demos.api.domain.ApiRequest;
import com.mokatest.platform.demos.api.domain.apiEnum.ApiAssertType;
import com.mokatest.platform.demos.api.domain.apiEnum.BodyMode;
import com.mokatest.platform.demos.api.domain.requestModel.AssertParameter;
import com.mokatest.platform.demos.api.domain.requestModel.Body;
import com.mokatest.platform.demos.api.domain.requestModel.RequestParameter;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 用例入参等价指纹（去重）与接口定义指纹（变更检测）。
 */
public final class ApiCaseFingerprint {

    private ApiCaseFingerprint() {
    }

    public static String caseFingerprint(ApiRequest req) {
        Map<String, Object> map = new TreeMap<>();
        map.put("query", sortedParams(req != null ? req.getQuery() : null, false));
        map.put("headers", sortedParams(req != null ? req.getRequestHeader() : null, true));
        map.put("cookies", sortedParams(req != null ? req.getCookies() : null, false));
        map.put("body", bodyCanonical(req != null ? req.getBody() : null));

        List<String> statusExpect = new ArrayList<>();
        if (req != null && req.getApiResultAssert() != null) {
            for (AssertParameter a : req.getApiResultAssert()) {
                if (a != null && !a.isDisabled() && a.getApiAssertType() == ApiAssertType.STATUS_CODE) {
                    statusExpect.add(String.valueOf(a.getAssertRelationship()) + ":" + a.getAssertValue());
                }
            }
        }
        Collections.sort(statusExpect);
        map.put("expectedStatus", statusExpect);
        return sha256Hex(JSON.toJSONString(map));
    }

    public static String interfaceFingerprint(ApiRequest base) {
        Map<String, Object> map = new TreeMap<>();
        if (base == null) {
            return sha256Hex("{}");
        }
        map.put("method", base.getRequestMethod() != null ? base.getRequestMethod().name() : null);
        map.put("path", base.getRequestPath());
        List<String> paramNames = new ArrayList<>();
        if (base.getQuery() != null) {
            for (RequestParameter p : base.getQuery()) {
                if (p != null) paramNames.add(p.getName() + ":" + p.getType());
            }
        }
        Collections.sort(paramNames);
        map.put("queryNames", paramNames);
        Body body = base.getBody();
        if (body != null) {
            map.put("bodyMode", body.getMode() != null ? body.getMode().name() : null);
            map.put("bodySchema", body.getSchemaBinding() != null ? JSON.toJSON(body.getSchemaBinding()) : null);
        }
        map.put("specSchema", base.getSpecSchema() != null ? JSON.parse(base.getSpecSchema()) : null);
        map.put("responseSchema", base.getResponseSchema() != null
                && base.getResponseSchema().getValidateEnabled() != Boolean.FALSE
                ? JSON.parse(JSON.toJSONString(base.getResponseSchema())) : null);
        return sha256Hex(JSON.toJSONString(map));
    }

    private static List<String> sortedParams(List<RequestParameter> params, boolean excludeContentHeaders) {
        List<String> list = new ArrayList<>();
        if (params != null) {
            for (RequestParameter p : params) {
                if (p == null || p.isDisabled() || p.getName() == null) {
                    continue;
                }
                String name = p.getName().trim();
                if (excludeContentHeaders
                        && ("content-type".equalsIgnoreCase(name) || "host".equalsIgnoreCase(name))) {
                    continue;
                }
                list.add(name + "=" + (p.getValue() == null ? "" : p.getValue().trim()));
            }
        }
        Collections.sort(list);
        return list;
    }

    private static Object bodyCanonical(Body body) {
        if (body == null || body.getMode() == BodyMode.NONE) {
            return null;
        }
        if (body.getMode() == BodyMode.JSON || body.getMode() == null) {
            if (body.getJson() != null && !body.getJson().isBlank()) {
                try {
                    return canonicalize(JSON.parse(body.getJson()));
                } catch (Exception ignored) {
                    return body.getJson().trim();
                }
            }
            return null;
        }
        if (body.getMode() == BodyMode.FORM_DATA) {
            return sortedParams(body.getFormData(), false);
        }
        if (body.getMode() == BodyMode.X_WWW_FORM_URLENCODED) {
            return sortedParams(body.getXWwwFormUrlencoded(), false);
        }
        return body.getXml() != null ? body.getXml().trim() : null;
    }

    @SuppressWarnings("unchecked")
    private static Object canonicalize(Object value) {
        if (value instanceof Map<?, ?> rawMap) {
            Map<String, Object> sorted = new TreeMap<>();
            for (Map.Entry<?, ?> entry : rawMap.entrySet()) {
                if (entry.getKey() != null) {
                    sorted.put(String.valueOf(entry.getKey()), canonicalize(entry.getValue()));
                }
            }
            return sorted;
        }
        if (value instanceof List<?> list) {
            List<Object> out = new ArrayList<>();
            for (Object item : list) {
                out.add(canonicalize(item));
            }
            return out;
        }
        if (value instanceof Number num && !(value instanceof Long || value instanceof Integer)) {
            BigDecimal bd = new BigDecimal(num.toString()).stripTrailingZeros();
            return bd.signum() == 0 ? BigDecimal.ZERO : bd;
        }
        return value;
    }

    public static String sha256Hex(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }
}
