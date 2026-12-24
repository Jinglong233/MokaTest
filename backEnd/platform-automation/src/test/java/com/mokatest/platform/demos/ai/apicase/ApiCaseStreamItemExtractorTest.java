package com.mokatest.platform.demos.ai.apicase;

import com.alibaba.fastjson.JSON;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mokatest.platform.demos.ai.apicase.service.ApiCaseStreamItemExtractor;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ApiCaseStreamItemExtractorTest {

    @Test
    void extractsOneItemPerClosedObjectEvenWhenSplitIntoSingleCharacters() throws Exception {
        String trickyNote = "里面有 \"add\": [{x:1}] 大括号 } 与转义 \" 和反斜杠 \\ 结尾";
        String bodyJsonA = JSON.toJSONString(Map.of("note", trickyNote));

        Map<String, Object> itemA = new LinkedHashMap<>();
        itemA.put("apiName", "A");
        itemA.put("overrides", Map.of("bodyJson", bodyJsonA));
        Map<String, Object> itemB = new LinkedHashMap<>();
        itemB.put("apiName", "B");
        itemB.put("overrides", Map.of("setQuery", List.of(Map.of("name", "x", "value", "{[}]"))));
        Map<String, Object> upd = new LinkedHashMap<>();
        upd.put("draftId", "d_1");
        upd.put("overrides", Map.of("bodyJson", "{\"k\":\"v\"}"));

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("reply", "生成了");
        root.put("add", List.of(itemA, itemB));
        root.put("update", List.of(upd));
        root.put("uncertainties", List.of("提示{含}括号"));

        String json = new ObjectMapper().writerWithDefaultPrettyPrinter().writeValueAsString(root);
        String full = "```json\n" + json + "\n```";

        // 每次只喂 1 个字符
        ApiCaseStreamItemExtractor ex1 = new ApiCaseStreamItemExtractor();
        List<ApiCaseStreamItemExtractor.ExtractedItem> out1 = new ArrayList<>();
        for (int i = 1; i <= full.length(); i++) {
            out1.addAll(ex1.poll(full.substring(0, i)));
        }

        assertEquals(3, out1.size());
        assertEquals("add", out1.get(0).arrayKey());
        assertEquals("update", out1.get(2).arrayKey());
        assertEquals("A", JSON.parseObject(out1.get(0).rawJson()).getString("apiName"));
        assertEquals("B", JSON.parseObject(out1.get(1).rawJson()).getString("apiName"));
        assertEquals("d_1", JSON.parseObject(out1.get(2).rawJson()).getString("draftId"));
        // 嵌套 bodyJson 字符串完整解析无破坏
        String extractedBody = JSON.parseObject(out1.get(0).rawJson())
                .getJSONObject("overrides").getString("bodyJson");
        assertEquals(trickyNote, JSON.parseObject(extractedBody).getString("note"));

        // 重复 poll 同样全文不重复吐条目
        assertTrue(ex1.poll(full).isEmpty());
    }

    @Test
    void ignoresNonTargetArraysLikeUncertainties() {
        String full = "{\"add\":[{\"apiName\":\"X\"}],\"uncertainties\":[{\"tip\":\"not case\"}],\"update\":[]}";
        ApiCaseStreamItemExtractor ex = new ApiCaseStreamItemExtractor();
        List<ApiCaseStreamItemExtractor.ExtractedItem> items = ex.poll(full);
        assertEquals(1, items.size());
        assertEquals("X", JSON.parseObject(items.get(0).rawJson()).getString("apiName"));
    }
}
