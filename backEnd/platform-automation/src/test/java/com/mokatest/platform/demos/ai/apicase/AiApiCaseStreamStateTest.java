package com.mokatest.platform.demos.ai.apicase;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.mokatest.platform.demos.ai.apicase.stream.AiApiCaseStreamState;
import org.junit.jupiter.api.Test;
import org.springframework.http.codec.ServerSentEvent;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AiApiCaseStreamStateTest {

    @Test
    void emitsVercelDataFramesWithSingleCasesAndReplaysThemInOrderWithoutTextDelta() {
        AiApiCaseStreamState state = new AiApiCaseStreamState("acg_1", 1, 2, 3, 1);

        Map<String, Object> case1 = Map.of("apiName", "用例1", "requestMethod", "POST");
        Map<String, Object> case2 = Map.of("apiName", "用例2", "requestMethod", "POST");
        state.emitData("data-case", Map.of("recordNo", "acg_1", "action", "ADD", "case", case1));
        state.emitData("data-case", Map.of("recordNo", "acg_1", "action", "ADD", "case", case2));

        var flux = state.flux(true);
        state.finishResult(Map.of("recordNo", "acg_1", "addedCount", 2, "reply", "已生成 2 条"));

        List<ServerSentEvent<String>> events = flux.collectList().block(Duration.ofSeconds(5));
        assertNotNull(events);
        assertFalse(events.isEmpty());

        for (ServerSentEvent<String> e : events) {
            assertNull(e.event());
            assertNotNull(e.data());
            assertFalse(e.data().contains("\"type\":\"text-delta\""));
        }
        assertEquals("[DONE]", events.get(events.size() - 1).data());

        JSONObject start = JSON.parseObject(events.get(0).data());
        assertEquals("start", start.getString("type"));
        assertEquals(Boolean.TRUE, start.getJSONObject("messageMetadata").getBoolean("resumed"));

        List<JSONObject> caseEvents = events.stream()
                .filter(e -> !"[DONE]".equals(e.data()))
                .map(e -> JSON.parseObject(e.data()))
                .filter(o -> "data-case".equals(o.getString("type")))
                .toList();
        assertEquals(2, caseEvents.size());
        assertEquals("用例1", caseEvents.get(0).getJSONObject("data").getJSONObject("case").getString("apiName"));
        assertEquals("用例2", caseEvents.get(1).getJSONObject("data").getJSONObject("case").getString("apiName"));

        // 终态 data-result 只含汇总计数，不携带整批 drafts 数组
        List<JSONObject> results = events.stream()
                .filter(e -> !"[DONE]".equals(e.data()))
                .map(e -> JSON.parseObject(e.data()))
                .filter(o -> "data-result".equals(o.getString("type")))
                .toList();
        assertEquals(1, results.size());
        assertEquals(2, results.get(0).getJSONObject("data").getIntValue("addedCount"));
        assertFalse(results.get(0).getJSONObject("data").containsKey("drafts"));
    }
}
