package com.mokatest.platform.demos.element;

import com.mokatest.platform.demos.domain.ui.TestStep;
import com.mokatest.platform.demos.manager.DebugSessionManager;
import com.mokatest.platform.demos.mapper.TestStepMapper;
import com.mokatest.platform.demos.service.impl.TestStepServiceImpl;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

class ElementChainNormalizeTest {

    @Test
    @SuppressWarnings("unchecked")
    void mismatchedPrimaryCollapsesChainToCurrentPrimaryOnly() {
        String stepDetailJson = """
                {
                  "element": {
                    "locatorSource": "CUSTOM",
                    "customLocator": {
                      "elementName": "登录按钮",
                      "locatorType": "TITLE",
                      "locatorValue": "1212312313",
                      "locatorChain": [{"type": "ROLE", "value": "button::登录", "score": 95}]
                    },
                    "locator": {
                      "locatorType": "CSS", "locatorValue": "#old",
                      "locatorChain": [{"type": "CSS", "value": "#other"}]
                    }
                  }
                }
                """;
        Object normalized = ElementProcessor.normalizeStepDetailElementChains(stepDetailJson);
        assertInstanceOf(Map.class, normalized);
        Map<String, Object> detail = (Map<String, Object>) normalized;
        Map<String, Object> dto = (Map<String, Object>) detail.get("element");
        Map<String, Object> custom = (Map<String, Object>) dto.get("customLocator");

        assertEquals("TITLE", custom.get("locatorType"));
        assertEquals("1212312313", custom.get("locatorValue"));
        List<Map<String, Object>> chain = (List<Map<String, Object>>) custom.get("locatorChain");
        assertEquals(1, chain.size(), "方式1：手动改主定位后链收敛为单元素链");
        assertEquals("TITLE", chain.get(0).get("type"));
        assertEquals("1212312313", chain.get(0).get("value"));

        Map<String, Object> libSnapshot = (Map<String, Object>) dto.get("locator");
        List<Map<String, Object>> libChain = (List<Map<String, Object>>) libSnapshot.get("locatorChain");
        assertEquals(1, libChain.size());
        assertEquals("#old", libChain.get(0).get("value"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void consistentMultiCandidateChainAndEmptyLegacyChainArePreserved() {
        Map<String, Object> multiChainCustom = Map.of(
                "locatorType", "ROLE", "locatorValue", "button::保存",
                "locatorChain", List.of(
                        Map.of("type", "ROLE", "value", "button::保存"),
                        Map.of("type", "CSS", "value", ".save-btn")));
        Map<String, Object> legacyEmptyChainCustom = Map.of(
                "locatorType", "TEXT", "locatorValue", "提交");
        Map<String, Object> detail = Map.of("element", Map.of(
                "locatorSource", "CUSTOM",
                "customLocator", multiChainCustom));

        Map<String, Object> norm = (Map<String, Object>) ElementProcessor.normalizeStepDetailElementChains(detail);
        Map<String, Object> dto = (Map<String, Object>) norm.get("element");
        List<?> chain = (List<?>) ((Map<String, Object>) dto.get("customLocator")).get("locatorChain");
        assertEquals(2, chain.size(), "主字段与链首一致的多候选链保持不变");

        Map<String, Object> emptyChainDto = Map.of("element", Map.of("customLocator", legacyEmptyChainCustom));
        Map<String, Object> norm2 = (Map<String, Object>) ElementProcessor.normalizeStepDetailElementChains(emptyChainDto);
        Map<String, Object> custom2 = (Map<String, Object>) ((Map<String, Object>) norm2.get("element")).get("customLocator");
        assertFalse(custom2.containsKey("locatorChain"), "空链不被填充，保留历史 TEXT 空链兼容判断");
    }

    @Test
    @SuppressWarnings("unchecked")
    void updateStepAndAddStepNormalizeBeforeMapperWrite() {
        TestStepMapper mapper = mock(TestStepMapper.class);
        DebugSessionManager debugManager = mock(DebugSessionManager.class);
        TestStepServiceImpl service = new TestStepServiceImpl();
        ReflectionTestUtils.setField(service, "testStepMapper", mapper);
        ReflectionTestUtils.setField(service, "debugSessionManager", debugManager);
        when(debugManager.getDebugStateBySceneId(anyInt())).thenReturn(null);

        String dirtyJson = "{\"element\":{\"locatorSource\":\"CUSTOM\",\"customLocator\":{"
                + "\"locatorType\":\"TITLE\",\"locatorValue\":\"1212312313\","
                + "\"locatorChain\":[{\"type\":\"ROLE\",\"value\":\"button::登录\"}]}}}";

        TestStep dbRow = new TestStep();
        dbRow.setId(17);
        dbRow.setScenarioId("12");
        when(mapper.selectById(17)).thenReturn(dbRow);
        when(mapper.updateById(any(TestStep.class))).thenReturn(1);

        TestStep incoming = new TestStep();
        incoming.setId(17);
        incoming.setStepDetail(dirtyJson);
        assertTrue(service.updateStep(incoming));

        ArgumentCaptor<TestStep> captor = ArgumentCaptor.forClass(TestStep.class);
        verify(mapper).updateById(captor.capture());
        Map<String, Object> saved = (Map<String, Object>) captor.getValue().getStepDetail();
        Map<String, Object> custom = (Map<String, Object>) ((Map<String, Object>) saved.get("element")).get("customLocator");
        List<Map<String, Object>> chain = (List<Map<String, Object>>) custom.get("locatorChain");
        assertEquals(1, chain.size());
        assertEquals("TITLE", chain.get(0).get("type"));
        assertEquals("1212312313", chain.get(0).get("value"));

        when(mapper.selectList(any())).thenReturn(List.of());
        when(mapper.insert(any(TestStep.class))).thenReturn(1);
        TestStep addRow = new TestStep();
        addRow.setScenarioId("12");
        addRow.setParentId(0);
        addRow.setStepDetail(dirtyJson);
        assertTrue(service.addStep(addRow));
        verify(mapper).insert(argThat((TestStep s) -> s.getStepDetail() instanceof Map<?, ?>));
    }
}
