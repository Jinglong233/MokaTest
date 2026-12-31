package com.mokatest.platform.demos.ai.browser;

import com.mokatest.platform.demos.ai.browser.BrowserExploreModels.DraftStep;
import com.mokatest.platform.demos.ai.browser.BrowserExploreTools.FrameLevelInfo;
import com.mokatest.platform.demos.ai.browser.mcp.PlaywrightMcpSession;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class FrameCurrentContextConversionTest {

    private static FrameLevelInfo level(String key, String cssValue) {
        Map<String, Object> custom = new LinkedHashMap<>();
        custom.put("elementName", "iframe框架");
        custom.put("locatorType", "CSS");
        custom.put("locatorValue", cssValue);
        custom.put("locatorChain", List.of(Map.of("type", "CSS", "value", cssValue, "score", 95)));
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("locatorSource", "CUSTOM");
        dto.put("customLocator", custom);
        dto.put("locator", Map.of());
        return new FrameLevelInfo(key, dto);
    }

    @Test
    void lcaTransitionsUseRealFrameIdentityAndMinimizeSwitches() {
        FrameLevelInfo a1 = level("ID::A", "#outer");
        FrameLevelInfo a2DifferentCss = level("ID::A", "iframe[id=\"outer\"]");
        FrameLevelInfo b = level("ID::B", "#innerB");
        FrameLevelInfo c = level("ID::C", "#innerC");

        assertEquals(2, BrowserExploreTools.buildFrameTransitions(List.of(), List.of(a1, b)).size(),
                "主页面到两层嵌套 A/B：2 个 ENTER");
        List<DraftStep> backToOuter = BrowserExploreTools.buildFrameTransitions(List.of(a1, b), List.of(a2DifferentCss));
        assertEquals(1, backToOuter.size(), "从 B 回外层 A 只需 1 个 EXIT（同一 identityKey 即使 CSS 写法不同）");
        assertEquals("EXIT", backToOuter.get(0).stepDetail().get("switchIframeType"));

        List<DraftStep> sibling = BrowserExploreTools.buildFrameTransitions(List.of(a1, b), List.of(a2DifferentCss, c));
        assertEquals(2, sibling.size(), "兄弟内嵌 B→C 只退 1 层到 A 再进 C");
        assertEquals("EXIT", sibling.get(0).stepDetail().get("switchIframeType"));
        assertEquals("ELEMENT", sibling.get(1).stepDetail().get("switchIframeType"));

        assertEquals(2, BrowserExploreTools.buildFrameTransitions(List.of(a1, b), List.of()).size(),
                "从两层嵌套回主页面退 2 个 EXIT");
        assertTrue(BrowserExploreTools.buildFrameTransitions(List.of(a1, b), List.of(a2DifferentCss, b)).isEmpty(),
                "同一 Frame 连续操作零穿插");
    }

    @Test
    @SuppressWarnings("unchecked")
    void endToEndDraftTrajectoryMatchesRealCurrentFrameStack() {
        PlaywrightMcpSession session = mock(PlaywrightMcpSession.class);
        when(session.callTool(anyString(), anyMap())).thenAnswer(inv -> {
            String tool = inv.getArgument(0);
            Map<String, Object> args = inv.getArgument(1);
            String target = String.valueOf(args.get("target"));
            if ("browser_generate_locator".equals(tool)) {
                if ("eInner".equals(target)) {
                    return new PlaywrightMcpSession.McpReply(false,
                            "locator('#outerA').contentFrame().locator('#innerB').contentFrame().getByRole('button', { name: '内层按钮' })", 0);
                }
                if ("eOuter".equals(target)) {
                    return new PlaywrightMcpSession.McpReply(false,
                            "locator('#outerA').contentFrame().getByRole('button', { name: '外层按钮' })", 0);
                }
                return new PlaywrightMcpSession.McpReply(false, "getByRole('button', { name: '首页按钮' })", 0);
            }
            if ("browser_evaluate".equals(tool)) {
                if ("eInner".equals(target)) {
                    return new PlaywrightMcpSession.McpReply(false,
                            "### Result\n[{\"id\":\"outerA\",\"name\":\"\",\"src\":\"\",\"title\":\"\",\"index\":0,\"frameUrl\":\"https://x.test/outer\"},"
                                    + "{\"id\":\"innerB\",\"name\":\"\",\"src\":\"\",\"title\":\"\",\"index\":0,\"frameUrl\":\"https://x.test/inner\"}]", 0);
                }
                if ("eOuter".equals(target)) {
                    return new PlaywrightMcpSession.McpReply(false,
                            "### Result\n[{\"id\":\"outerA\",\"name\":\"\",\"src\":\"\",\"title\":\"\",\"index\":0,\"frameUrl\":\"https://x.test/outer\"}]", 0);
                }
                return new PlaywrightMcpSession.McpReply(false, "### Result\n[]", 0);
            }
            if ("browser_tabs".equals(tool)) {
                return new PlaywrightMcpSession.McpReply(false, "- 0: (current) [P](https://x.test/)", 0);
            }
            return new PlaywrightMcpSession.McpReply(false, "Done\n- Page URL: https://x.test/", 0);
        });

        List<DraftStep> steps = new ArrayList<>();
        BrowserExploreTools tools = new BrowserExploreTools(session, steps, new ArrayList<>());
        tools.open_page("https://x.test/", false);
        tools.click_element("eInner", "内层按钮", false);
        tools.click_element("eOuter", "外层按钮", false);
        tools.click_element("eMain", "首页按钮", false);

        List<String> expectedStepKinds = List.of(
                "OPEN_PAGE",
                "IFRAME:ELEMENT", "IFRAME:ELEMENT", "CLICK",
                "IFRAME:EXIT", "CLICK",
                "IFRAME:EXIT", "CLICK");
        List<String> actualKinds = steps.stream().map(s -> "IFRAME".equals(s.stepType())
                ? "IFRAME:" + s.stepDetail().get("switchIframeType") : s.stepType()).toList();
        assertEquals(expectedStepKinds, actualKinds,
                "同层只保留公共父级：A/B→A 只退1层，A→主页面再退1层，不乱插切换");

        List<String> simulatedStack = new ArrayList<>();
        List<List<String>> expectedStacksAtClick = List.of(
                List.of("ID::outerA", "ID::innerB"),
                List.of("ID::outerA"),
                List.of());
        int clickIndex = 0;
        for (DraftStep s : steps) {
            if ("IFRAME".equals(s.stepType())) {
                if ("EXIT".equals(s.stepDetail().get("switchIframeType"))) simulatedStack.remove(simulatedStack.size() - 1);
                else simulatedStack.add(String.valueOf(s.mcpArguments().get("identityKey")));
            } else if ("CLICK".equals(s.stepType())) {
                assertEquals(expectedStacksAtClick.get(clickIndex++), simulatedStack,
                        "模拟平台 IFRAME 迁移后每个 CLICK 执行时的 currentFrame 链必须等于目标真实 Frame 链");
            }
        }

        Map<String, Object> enterEl = (Map<String, Object>) steps.get(1).stepDetail().get("element");
        Map<String, Object> enterCustom = (Map<String, Object>) enterEl.get("customLocator");
        assertTrue(((List<?>) enterCustom.get("locatorChain")).size() >= 2, "容器切入元素带多候选定位链");
    }

    @Test
    void targetBlankClickSwitchesMcpTabAndSwitchTabToolWritesDraftStep() {
        PlaywrightMcpSession session = mock(PlaywrightMcpSession.class);
        AtomicInteger listCalls = new AtomicInteger();
        when(session.callTool(anyString(), anyMap())).thenAnswer(inv -> {
            String tool = inv.getArgument(0);
            Map<String, Object> args = inv.getArgument(1);
            if ("browser_tabs".equals(tool)) {
                String action = String.valueOf(args.get("action"));
                if ("list".equals(action)) {
                    int call = listCalls.getAndIncrement();
                    if (call == 0) return new PlaywrightMcpSession.McpReply(false, "- 0: (current) [Old](https://x.test/a)", 0);
                    return new PlaywrightMcpSession.McpReply(false, "- 0: [Old](https://x.test/a)\n- 1: (current) [New](https://x.test/b)", 0);
                }
                return new PlaywrightMcpSession.McpReply(false, "switched", 0);
            }
            if ("browser_generate_locator".equals(tool)) {
                return new PlaywrightMcpSession.McpReply(false, "getByRole('link', { name: '打开详情' })", 0);
            }
            if ("browser_evaluate".equals(tool)) {
                return new PlaywrightMcpSession.McpReply(false, "### Result\n[]", 0);
            }
            return new PlaywrightMcpSession.McpReply(false, "Done\n- Page URL: https://x.test/b", 0);
        });

        List<DraftStep> steps = new ArrayList<>();
        BrowserExploreTools tools = new BrowserExploreTools(session, steps, new ArrayList<>());
        String msg = tools.click_element("e9", "打开详情", false);
        assertTrue(msg.contains("已自动切换到新标签页"), "点击触发新 tab 时返回明确提示让模型直接在新页继续");
        assertFalse(steps.stream().anyMatch(s -> "SWITCH_TAB".equals(s.stepType())),
                "自动切到新 tab 由 CLICK 的 onPopup 负责，不重复生成 SWITCH_TAB");
        verify(session).callTool(eq("browser_tabs"), argThat(m -> "select".equals(m.get("action")) && Integer.valueOf(1).equals(m.get("index"))));

        tools.switch_tab("select", 0);
        assertEquals("SWITCH_TAB", steps.get(steps.size() - 1).stepType());
        assertEquals("CUSTOM_INDEX", steps.get(steps.size() - 1).stepDetail().get("switchTabMode"));
        assertEquals(0, steps.get(steps.size() - 1).stepDetail().get("customIndex"));

        org.springframework.ai.tool.ToolCallback[] callbacks =
                org.springframework.ai.support.ToolCallbacks.from(tools);
        org.springframework.ai.tool.ToolCallback switchCallback = java.util.Arrays.stream(callbacks)
                .filter(cb -> "switch_tab".equals(cb.getToolDefinition().name())).findFirst().orElseThrow();
        assertTrue(switchCallback.getToolDefinition().description().contains("index=N-1"),
                "工具描述必须明确第 N 个页面换算为 index=N-1 且禁止用 open_page 替代");

        tools.switch_tab("select", 1);
        assertEquals(1, steps.get(steps.size() - 1).stepDetail().get("customIndex"), "平台 CUSTOM_INDEX 直接保留 0 起始下标");

        tools.open_page("https://x.test/direct", true);
        DraftStep openNew = steps.get(steps.size() - 1);
        assertEquals("OPEN_PAGE", openNew.stepType());
        assertEquals(0, openNew.stepDetail().get("recover"), "显式新标签页打开地址映射平台 OpenPageStep recover=0");
    }
}
