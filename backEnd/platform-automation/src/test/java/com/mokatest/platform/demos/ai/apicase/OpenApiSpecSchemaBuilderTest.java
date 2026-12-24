package com.mokatest.platform.demos.ai.apicase;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.mokatest.platform.demos.api.util.OpenApiSpecSchemaBuilder;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.parameters.RequestBody;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class OpenApiSpecSchemaBuilderTest {

    @Test
    void extractsRequiredEnumBoundsAndBodyConstraints() {
        StringSchema status = new StringSchema();
        status.setEnum(List.of("NEW", "DONE"));
        Parameter statusParam = new Parameter().name("status").in("query").required(true)
                .description("状态").schema(status);

        IntegerSchema pageSize = new IntegerSchema();
        pageSize.setMinimum(BigDecimal.ONE);
        pageSize.setMaximum(BigDecimal.valueOf(100));
        Parameter sizeParam = new Parameter().name("size").in("query").schema(pageSize);

        ObjectSchema bodySchema = new ObjectSchema();
        StringSchema name = new StringSchema();
        name.setMinLength(2);
        name.setMaxLength(20);
        name.setPattern("^[a-z]+$");
        bodySchema.addProperty("name", name);
        bodySchema.setRequired(List.of("name"));

        Operation op = new Operation();
        op.setSummary("分页查询");
        op.setParameters(List.of(statusParam, sizeParam));
        op.setRequestBody(new RequestBody().required(true).content(
                new Content().addMediaType("application/json", new MediaType().schema(bodySchema))));

        String json = OpenApiSpecSchemaBuilder.build(new PathItem(), op);
        JSONObject root = JSON.parseObject(json);

        List<Map<String, Object>> params = (List<Map<String, Object>>) (List<?>) root.getJSONArray("parameters");
        assertEquals(2, params.size());
        assertEquals(Boolean.TRUE, params.get(0).get("required"));
        Map<String, Object> statusSchema = (Map<String, Object>) params.get(0).get("schema");
        assertEquals(List.of("NEW", "DONE"), ((List<Object>) statusSchema.get("enum")).stream().map(String::valueOf).toList());
        Map<String, Object> sizeSchema = (Map<String, Object>) params.get(1).get("schema");
        assertNotNull(sizeSchema.get("minimum"));
        assertNotNull(sizeSchema.get("maximum"));

        JSONObject rb = root.getJSONObject("requestBody");
        assertEquals(Boolean.TRUE, rb.getBoolean("required"));
        JSONObject bodyProp = rb.getJSONObject("schema").getJSONObject("properties").getJSONObject("name");
        assertEquals(Integer.valueOf(2), bodyProp.getInteger("minLength"));
        assertEquals(Integer.valueOf(20), bodyProp.getInteger("maxLength"));
        assertEquals("^[a-z]+$", bodyProp.getString("pattern"));
    }

    @Test
    void selfRecursiveSchemaDoesNotStackOverflow() {
        ObjectSchema node = new ObjectSchema();
        node.addProperty("self", node);
        Operation op = new Operation();
        op.setRequestBody(new RequestBody().content(
                new Content().addMediaType("application/json", new MediaType().schema(node))));

        String json = OpenApiSpecSchemaBuilder.build(new PathItem(), op);
        assertNotNull(json);
        assertTrue(json.contains("_truncated"));
        assertTrue(json.length() < 32_100);
    }
}
