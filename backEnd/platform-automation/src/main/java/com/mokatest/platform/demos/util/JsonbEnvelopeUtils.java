package com.mokatest.platform.demos.util;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.util.Set;

/**
 * PG jsonb 信封归一化：历史数据可能被多层 {"null":false,"type":"jsonb","value":"<JSON字符串>"} 包裹，
 * 真实内容藏在最内层 value 里；规则与前端 src/utils/stepDetail.ts 的 normalizeStepDetail 保持一致。
 */
public final class JsonbEnvelopeUtils {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final int MAX_DEPTH = 10;
    private static final Set<String> ENVELOPE_KEYS = Set.of("null", "type", "value");
    private static final String JSONB = "jsonb";
    private static final String PG_OBJECT_CLASS = "org.postgresql.util.PGobject";

    private JsonbEnvelopeUtils() {
    }

    /**
     * 读库入口：JSON 文本 → 剥离信封后的 JsonNode。
     * 返回 JsonNode 是为了让既有 stepDetail.toString() 调用点仍能拿到合法 JSON。
     */
    public static Object fromDatabaseJson(String json) {
        if (json == null || json.trim().isEmpty()) {
            return null;
        }
        Object normalized = normalize(json);
        if (normalized instanceof JsonNode node && node.isNull()) {
            return null;
        }
        return normalized;
    }

    /**
     * 写库入口：任意形态（String / Map / JsonNode / PGobject / POJO）归一化后序列化为干净 JSON。
     * 解析失败时退回原字符串，保持旧的容错行为。
     */
    public static String toCleanJson(Object value) {
        Object normalized = normalize(value);
        if (normalized == null) {
            return null;
        }
        if (normalized instanceof JsonNode node) {
            return node.toString();
        }
        if (normalized instanceof String text) {
            return text;
        }
        try {
            return OBJECT_MAPPER.writeValueAsString(normalized);
        } catch (JacksonException e) {
            throw new RuntimeException("JSON serialization failed", e);
        }
    }

    /**
     * 归一化后转成 Java 结构（Map / List / 标量），供导出、导入等需要遍历字段的场景使用。
     */
    public static Object toJavaObject(Object value) {
        Object normalized = normalize(value);
        if (normalized instanceof JsonNode node) {
            if (node.isNull()) {
                return null;
            }
            return OBJECT_MAPPER.convertValue(node, Object.class);
        }
        return normalized;
    }

    /**
     * 归一化入口：解析 JSON 文本 / Map / Jackson 树 / PGobject，循环剥壳并清理“展开合并”残留。
     */
    public static Object normalize(Object value) {
        if (value == null) {
            return null;
        }
        if (PG_OBJECT_CLASS.equals(value.getClass().getName())) {
            value = value.toString();
        }
        JsonNode node;
        if (value instanceof JsonNode jsonNode) {
            node = jsonNode;
        } else if (value instanceof String text) {
            if (text.trim().isEmpty()) {
                return null;
            }
            try {
                node = OBJECT_MAPPER.readTree(text);
            } catch (JacksonException e) {
                return value;
            }
        } else {
            node = OBJECT_MAPPER.valueToTree(value);
        }
        return stripMergedEnvelope(unwrapEnvelopes(node));
    }

    /**
     * 逐层剥离纯信封和双重编码的 JSON 字符串；上限 10 层，解析失败即停并保留当前节点。
     */
    private static JsonNode unwrapEnvelopes(JsonNode node) {
        JsonNode current = node;
        for (int depth = 0; depth < MAX_DEPTH; depth++) {
            if (current.isTextual()) {
                String text = current.asText();
                if (text.isBlank()) {
                    return current;
                }
                try {
                    current = OBJECT_MAPPER.readTree(text);
                } catch (JacksonException e) {
                    return current;
                }
                continue;
            }
            if (isPureEnvelope(current)) {
                try {
                    current = OBJECT_MAPPER.readTree(current.get("value").asText());
                } catch (JacksonException e) {
                    return current;
                }
                continue;
            }
            break;
        }
        return current;
    }

    private static boolean isPureEnvelope(JsonNode node) {
        if (!node.isObject()) {
            return false;
        }
        JsonNode type = node.get("type");
        JsonNode value = node.get("value");
        if (type == null || !type.isTextual() || !JSONB.equals(type.asText())) {
            return false;
        }
        if (value == null || !value.isTextual()) {
            return false;
        }
        for (String name : node.propertyNames()) {
            if (!ENVELOPE_KEYS.contains(name)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 展开合并形态：真实字段与 null/type/value 并存，内层 value 里还有更深的详情。
     * 与前端一致：内层为底、外层覆盖，再删除信封键；内层非法时只删信封键。
     */
    private static JsonNode stripMergedEnvelope(JsonNode node) {
        if (!node.isObject() || isPureEnvelope(node)) {
            return node;
        }
        JsonNode type = node.get("type");
        JsonNode value = node.get("value");
        if (type == null || !type.isTextual() || !JSONB.equals(type.asText())) {
            return node;
        }
        if (value == null || !value.isTextual()) {
            return node;
        }
        ObjectNode outer = (ObjectNode) node;
        ObjectNode merged = outer.deepCopy();
        try {
            JsonNode inner = OBJECT_MAPPER.readTree(value.asText());
            if (inner != null && inner.isObject()) {
                merged = ((ObjectNode) inner).deepCopy();
                merged.setAll(outer);
            }
        } catch (JacksonException ignored) {
            // 内层不是合法 JSON 时保留已展开字段，仅清理信封键
        }
        merged.remove("null");
        merged.remove("type");
        merged.remove("value");
        return merged;
    }
}