package com.mokatest.platform.demos.api.util;

import com.alibaba.fastjson.JSON;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.parameters.RequestBody;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 从 OpenAPI Operation 提取精简接口约束快照（JSON 字符串），供 AI 用例生成识别
 * required/enum/min/max/pattern 等约束，避免 api_request 只存示例值导致边界值幻觉。
 */
public final class OpenApiSpecSchemaBuilder {

    private static final int MAX_JSON_CHARS = 32_000;
    private static final String[] MEDIA_PRIORITY = {"application/json", "application/x-www-form-urlencoded",
            "multipart/form-data", "application/xml", "text/plain"};

    private OpenApiSpecSchemaBuilder() {
    }

    public static String build(PathItem pathItem, Operation operation) {
        String json = JSON.toJSONString(buildInternal(pathItem, operation, 5, 60, 1200));
        if (json.length() > MAX_JSON_CHARS) {
            json = JSON.toJSONString(buildInternal(pathItem, operation, 3, 20, 300));
        }
        return json;
    }

    private static Map<String, Object> buildInternal(PathItem pathItem, Operation operation,
                                                     int maxDepth, int maxProps, int maxNodes) {
        int[] budget = {maxNodes};
        Map<String, Object> root = new LinkedHashMap<>();
        if (operation != null) {
            putIfText(root, "summary", operation.getSummary(), 300);
            putIfText(root, "description", operation.getDescription(), 1500);
            putIfText(root, "operationId", operation.getOperationId(), 100);
            if (operation.getSecurity() != null && !operation.getSecurity().isEmpty()) {
                List<Object> security = new ArrayList<>();
                for (SecurityRequirement req : operation.getSecurity()) {
                    if (req != null && !req.isEmpty()) {
                        security.add(new ArrayList<>(req.keySet()));
                    }
                }
                root.put("security", security);
            }
        }

        List<Parameter> mergedParams = mergeParameters(
                pathItem != null ? pathItem.getParameters() : null,
                operation != null ? operation.getParameters() : null);
        List<Map<String, Object>> params = new ArrayList<>();
        for (Parameter p : mergedParams) {
            if (p == null) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("in", p.getIn());
            item.put("name", p.getName());
            if (Boolean.TRUE.equals(p.getRequired())) {
                item.put("required", true);
            }
            putIfText(item, "description", p.getDescription(), 500);
            Map<String, Object> schema = compactSchema(p.getSchema(), 0, maxDepth, maxProps, budget,
                    new IdentityHashMap<>());
            if (schema != null && !schema.isEmpty()) {
                item.put("schema", schema);
            }
            params.add(item);
        }
        if (!params.isEmpty()) {
            root.put("parameters", params);
        }

        RequestBody rb = operation != null ? operation.getRequestBody() : null;
        if (rb != null) {
            Map<String, Object> rbMap = new LinkedHashMap<>();
            if (Boolean.TRUE.equals(rb.getRequired())) {
                rbMap.put("required", true);
            }
            putIfText(rbMap, "description", rb.getDescription(), 500);
            Map.Entry<String, MediaType> selected = selectMediaType(rb.getContent());
            if (selected != null) {
                rbMap.put("contentType", selected.getKey());
                Map<String, Object> schema = compactSchema(selected.getValue() != null
                        ? selected.getValue().getSchema() : null, 0, maxDepth, maxProps, budget, new IdentityHashMap<>());
                if (schema != null && !schema.isEmpty()) {
                    rbMap.put("schema", schema);
                }
            }
            root.put("requestBody", rbMap);
        }

        List<Map<String, Object>> responses = new ArrayList<>();
        if (operation != null && operation.getResponses() != null) {
            for (Map.Entry<String, ApiResponse> entry : operation.getResponses().entrySet()) {
                ApiResponse resp = entry.getValue();
                if (resp == null) {
                    continue;
                }
                Map<String, Object> rMap = new LinkedHashMap<>();
                rMap.put("statusCode", entry.getKey());
                putIfText(rMap, "description", resp.getDescription(), 500);
                Map.Entry<String, MediaType> selected = selectMediaType(resp.getContent());
                if (selected != null) {
                    Map<String, Object> schema = compactSchema(selected.getValue() != null
                            ? selected.getValue().getSchema() : null, 0, maxDepth, maxProps, budget, new IdentityHashMap<>());
                    if (schema != null && !schema.isEmpty()) {
                        rMap.put("schema", schema);
                    }
                }
                responses.add(rMap);
            }
        }
        if (!responses.isEmpty()) {
            root.put("responses", responses);
        }
        return root;
    }

    private static List<Parameter> mergeParameters(List<Parameter> pathParams, List<Parameter> opParams) {
        List<Parameter> merged = new ArrayList<>();
        if (pathParams != null) {
            for (Parameter p : pathParams) {
                if (p != null) merged.add(p);
            }
        }
        if (opParams != null) {
            for (Parameter opParam : opParams) {
                if (opParam == null) {
                    continue;
                }
                merged.removeIf(p -> Objects.equals(p.getIn(), opParam.getIn())
                        && Objects.equals(p.getName(), opParam.getName()));
                merged.add(opParam);
            }
        }
        return merged;
    }

    private static Map.Entry<String, MediaType> selectMediaType(Map<String, MediaType> content) {
        if (content == null || content.isEmpty()) {
            return null;
        }
        for (String type : MEDIA_PRIORITY) {
            MediaType mt = content.get(type);
            if (mt != null) {
                return new java.util.AbstractMap.SimpleEntry<>(type, mt);
            }
        }
        return content.entrySet().iterator().next();
    }

    private static Map<String, Object> compactSchema(Schema<?> schema, int depth, int maxDepth, int maxProps,
                                                    int[] budget, IdentityHashMap<Schema<?>, Boolean> visiting) {
        if (schema == null) {
            return null;
        }
        if (depth > maxDepth || budget[0]-- <= 0 || visiting.containsKey(schema)) {
            Map<String, Object> limited = new LinkedHashMap<>();
            limited.put("_truncated", true);
            if (schema.getType() != null) limited.put("type", schema.getType());
            return limited;
        }
        visiting.put(schema, Boolean.TRUE);
        try {
            Map<String, Object> map = new LinkedHashMap<>();
            String type = schema.getType();
            if (StringUtils.isBlank(type) && schema.getProperties() != null && !schema.getProperties().isEmpty()) {
                type = "object";
            }
            if (type != null) map.put("type", type);
            putIfText(map, "format", schema.getFormat(), 100);
            if (Boolean.TRUE.equals(schema.getNullable())) map.put("nullable", true);
            if (schema.getEnum() != null && !schema.getEnum().isEmpty()) {
                List<Object> values = new ArrayList<>();
                for (Object v : schema.getEnum()) {
                    if (values.size() >= 30) break;
                    values.add(v);
                }
                map.put("enum", values);
            }
            if (schema.getDefault() != null) map.put("default", schema.getDefault());
            if (schema.getExample() != null) {
                Object ex = schema.getExample();
                if (!(ex instanceof String s) || s.length() <= 200) {
                    map.put("example", ex);
                }
            }
            if (schema.getMinimum() != null) map.put("minimum", schema.getMinimum());
            if (schema.getMaximum() != null) map.put("maximum", schema.getMaximum());
            if (Boolean.TRUE.equals(schema.getExclusiveMinimum())) map.put("exclusiveMinimum", true);
            if (Boolean.TRUE.equals(schema.getExclusiveMaximum())) map.put("exclusiveMaximum", true);
            if (schema.getMinLength() != null) map.put("minLength", schema.getMinLength());
            if (schema.getMaxLength() != null) map.put("maxLength", schema.getMaxLength());
            if (schema.getPattern() != null) putIfText(map, "pattern", schema.getPattern(), 300);
            if (schema.getMinItems() != null) map.put("minItems", schema.getMinItems());
            if (schema.getMaxItems() != null) map.put("maxItems", schema.getMaxItems());
            putIfText(map, "description", schema.getDescription(), 500);
            if (schema.getRequired() != null && !schema.getRequired().isEmpty()) {
                map.put("requiredFields", schema.getRequired().size() > 50
                        ? schema.getRequired().subList(0, 50) : schema.getRequired());
            }

            Map<String, Schema> props = schema.getProperties();
            if (props != null && !props.isEmpty()) {
                Map<String, Object> propMaps = new LinkedHashMap<>();
                int count = 0;
                for (Map.Entry<String, Schema> entry : props.entrySet()) {
                    if (count++ >= maxProps) {
                        propMaps.put("_truncatedProps", String.valueOf(props.size()));
                        break;
                    }
                    Map<String, Object> child = compactSchema(entry.getValue(), depth + 1, maxDepth, maxProps,
                            budget, visiting);
                    if (child != null) {
                        propMaps.put(entry.getKey(), child);
                    }
                }
                map.put("properties", propMaps);
            }
            if (schema.getItems() != null) {
                Map<String, Object> itemSchema = compactSchema(schema.getItems(), depth + 1, maxDepth, maxProps,
                        budget, visiting);
                if (itemSchema != null) {
                    map.put("items", itemSchema);
                }
            }
            return map;
        } finally {
            visiting.remove(schema);
        }
    }

    private static void putIfText(Map<String, Object> map, String key, String value, int maxLen) {
        if (StringUtils.isNotBlank(value)) {
            map.put(key, value.length() > maxLen ? value.substring(0, maxLen) : value);
        }
    }
}
