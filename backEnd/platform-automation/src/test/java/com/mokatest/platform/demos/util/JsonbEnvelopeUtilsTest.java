package com.mokatest.platform.demos.util;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.mock.http.MockHttpOutputMessage;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JsonbEnvelopeUtilsTest {

    @Test
    void unwrapsNestedEnvelopes() {
        String json = "{\"stepName\":\"打开页面\",\"setting\":{\"timeout\":5},\"assertList\":[]}";
        for (int i = 0; i < 7; i++) {
            json = wrap(json);
        }

        JsonNode node = assertInstanceOf(JsonNode.class, JsonbEnvelopeUtils.normalize(json));
        assertEquals("打开页面", node.get("stepName").asText());
        assertEquals(5, node.get("setting").get("timeout").asInt());
        assertEquals(0, node.get("assertList").size());
        assertFalse(node.has("type"));
        assertFalse(node.has("value"));
        assertFalse(node.has("null"));
    }

    @Test
    void mergesExpandedEnvelopeResidue() {
        String inner = "{\"stepName\":\"inner\",\"closePageMode\":\"CURRENT\",\"setting\":{\"timeout\":1}}";
        String outer = "{\"stepName\":\"outer\",\"null\":false,\"type\":\"jsonb\",\"value\":" + quote(inner) + "}";

        JsonNode node = assertInstanceOf(JsonNode.class, JsonbEnvelopeUtils.normalize(outer));
        assertEquals("outer", node.get("stepName").asText());
        assertEquals("CURRENT", node.get("closePageMode").asText());
        assertEquals(1, node.get("setting").get("timeout").asInt());
        assertFalse(node.has("type"));
        assertFalse(node.has("value"));
    }

    @Test
    void parsesDoubleEncodedString() {
        String twiceEncoded = quote(wrap("{\"stepName\":\"x\"}"));

        JsonNode node = assertInstanceOf(JsonNode.class, JsonbEnvelopeUtils.normalize(twiceEncoded));
        assertEquals("x", node.get("stepName").asText());
    }

    @Test
    void keepsNonEnvelopeTypeAndValue() {
        String json = "{\"stepName\":\"x\",\"type\":\"CLICK\",\"value\":\"#id\"}";

        JsonNode node = assertInstanceOf(JsonNode.class, JsonbEnvelopeUtils.normalize(json));
        assertEquals("CLICK", node.get("type").asText());
        assertEquals("#id", node.get("value").asText());
    }

    @Test
    void writePathStripsEnvelopeMap() {
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("null", false);
        envelope.put("type", "jsonb");
        envelope.put("value", "{\"stepName\":\"x\"}");

        assertEquals("{\"stepName\":\"x\"}", JsonbEnvelopeUtils.toCleanJson(envelope));
    }

    @Test
    void toJavaObjectKeepsJavaTypes() {
        Map<?, ?> java = assertInstanceOf(Map.class,
                JsonbEnvelopeUtils.toJavaObject(wrap("{\"timeout\":5,\"stepName\":\"x\"}")));
        assertEquals(5, java.get("timeout"));
        assertEquals("x", java.get("stepName"));
    }

    @Test
    void fromDatabaseJsonFallsBackToRawString() {
        assertNull(JsonbEnvelopeUtils.fromDatabaseJson(null));
        assertNull(JsonbEnvelopeUtils.fromDatabaseJson("  "));
        assertEquals("not-json", JsonbEnvelopeUtils.fromDatabaseJson("not-json"));
    }

    @Test
    void malformedEnvelopeKeepsValue() {
        String broken = "{\"null\":false,\"type\":\"jsonb\",\"value\":\"not-json\"}";

        JsonNode node = assertInstanceOf(JsonNode.class, JsonbEnvelopeUtils.normalize(broken));
        assertEquals("not-json", node.get("value").asText());
    }

    @Test
    void normalizationIsIdempotent() {
        JsonNode once = assertInstanceOf(JsonNode.class,
                JsonbEnvelopeUtils.normalize(wrap("{\"stepName\":\"x\"}")));

        assertEquals(once, JsonbEnvelopeUtils.normalize(once));
    }

    @Test
    void springMvcSerializesNormalizedDetailAsJsonObject() throws Exception {
        JacksonJsonHttpMessageConverter converter = new JacksonJsonHttpMessageConverter(JsonMapper.builder().build());
        MockHttpOutputMessage message = new MockHttpOutputMessage();

        converter.write(JsonbEnvelopeUtils.normalize(wrap("{\"stepName\":\"x\",\"setting\":{\"timeout\":1}}")),
                MediaType.APPLICATION_JSON, message);

        JsonNode body = JsonMapper.builder().build().readTree(message.getBodyAsString());
        assertEquals("x", body.get("stepName").asText());
        assertEquals(1, body.get("setting").get("timeout").asInt());
        assertFalse(body.has("type"));
        assertFalse(body.has("nodeType"));
        assertFalse(body.has("array"));
    }

    private static String wrap(String json) {
        return "{\"null\":false,\"type\":\"jsonb\",\"value\":" + quote(json) + "}";
    }

    private static String quote(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}