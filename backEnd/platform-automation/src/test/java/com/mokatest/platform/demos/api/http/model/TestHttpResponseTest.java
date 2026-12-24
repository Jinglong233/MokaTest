package com.mokatest.platform.demos.api.http.model;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class TestHttpResponseTest {

    @Test
    void requestBodyAsStringExposesPlainTextAlongsideBase64() throws Exception {
        String json = "{\"username\":\"person\"}";
        TestHttpResponse resp = TestHttpResponse.builder()
                .uuid("u1")
                .status("success")
                .requestHeaders(Map.of("Content-Type", "application/json"))
                .requestBody(json.getBytes(StandardCharsets.UTF_8))
                .build();

        assertEquals(json, resp.getRequestBodyAsString());
        JsonNode node = new ObjectMapper().valueToTree(resp);
        assertEquals(json, node.get("requestBodyAsString").asText());
        assertEquals(json, new String(java.util.Base64.getDecoder().decode(node.get("requestBody").asText()), StandardCharsets.UTF_8));
    }

    @Test
    void requestBodyAsStringReturnsNullWhenEmpty() {
        assertNull(TestHttpResponse.builder().requestBody(null).build().getRequestBodyAsString());
        assertNull(TestHttpResponse.builder().requestBody(new byte[0]).build().getRequestBodyAsString());
    }
}
