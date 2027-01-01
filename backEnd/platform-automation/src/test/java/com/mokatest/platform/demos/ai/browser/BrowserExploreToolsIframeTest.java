package com.mokatest.platform.demos.ai.browser;

import com.mokatest.platform.demos.ai.browser.mcp.PlaywrightMcpSession;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BrowserExploreToolsIframeTest {

    @Test
    @SuppressWarnings("unchecked")
    void autoInsertsIframeSwitchAndExitAroundFrameScopedActions() {
        PlaywrightMcpSession session = mock(PlaywrightMcpSession.class);
        when(session.callTool(anyString(), anyMap())).thenAnswer(inv -> {
            String tool = inv.getArgument(0);
            Map<String, Object> args = inv.getArgument(1);
            if ("browser_generate_locator".equals(tool)) {
                String target = String.valueOf(args.get("target"));
                if ("e10".equals(target)) {
                    return new PlaywrightMcpSession.McpReply(false, "getByPlaceholder('主页面验证码')", 0);
                }
                return new PlaywrightMcpSession.McpReply(false,
                        "locator('#iframe_content').contentFrame().getByPlaceholder('手机号')", 0);
            }
            if ("browser_type".equals(tool)) {
                return new PlaywrightMcpSession.McpReply(false,
                        "### Result\nDone\n- Page URL: https://v1.chaoxing.test/login\n", 0);
            }
            return new PlaywrightMcpSession.McpReply(false, "Done\n- Page URL: https://v1.chaoxing.test/login\n", 0);
        });

        List<BrowserExploreModels.DraftStep> steps = new ArrayList<>();
        BrowserExploreTools tools = new BrowserExploreTools(session, steps, new ArrayList<>());
        tools.open_page("https://v1.chaoxing.test/login", false);
        tools.fill_input("e5", "18161775684", "手机号输入框");
        tools.fill_input("e6", "654321", "密码输入框");
        tools.fill_input("e10", "1234", "主页面验证码输入框");

        List<String> types = steps.stream().map(BrowserExploreModels.DraftStep::stepType).toList();
        assertEquals(List.of("OPEN_PAGE", "IFRAME", "KEYBOARD", "KEYBOARD", "IFRAME", "KEYBOARD"), types, "同 iframe 连续输入只切一次，回主页面时自动 EXIT");

        Map<String, Object> iframeDetail = steps.get(1).stepDetail();
        assertEquals("IFRAME", iframeDetail.get("stepType"));
        assertEquals("ELEMENT", iframeDetail.get("switchIframeType"));
        Map<String, Object> iframeEl = (Map<String, Object>) iframeDetail.get("element");
        assertEquals("#iframe_content", ((Map<String, Object>) iframeEl.get("customLocator")).get("locatorValue"));

        Map<String, Object> keyDetail = steps.get(2).stepDetail();
        Map<String, Object> keyEl = (Map<String, Object>) keyDetail.get("element");
        assertEquals("PLACEHOLDER", ((Map<String, Object>) keyEl.get("customLocator")).get("locatorType"));
        assertEquals("手机号", ((Map<String, Object>) keyEl.get("customLocator")).get("locatorValue"));
        assertEquals("18161775684", keyDetail.get("inputValue"), "输入值直接明文写入草稿，不做密码占位转换");
        assertNull(steps.get(2).stepDetail().get("isPassword"));

        assertEquals("EXIT", steps.get(4).stepDetail().get("switchIframeType"));
        assertEquals("custom:iframe_switch", steps.get(1).mcpTool());
        assertEquals("locator('#iframe_content').contentFrame().getByPlaceholder('手机号')",
                steps.get(2).mcpArguments().get("target"), "MCP 回放 target 保留完整链式表达式以跨 frame 定位");
    }

    @Test
    void queryParamChangeKeepsIframeContextAndWaitAndSpecialKeysPersisted() {
        PlaywrightMcpSession session = mock(PlaywrightMcpSession.class);
        when(session.callTool(anyString(), anyMap())).thenAnswer(inv -> {
            String tool = inv.getArgument(0);
            if ("browser_generate_locator".equals(tool)) {
                return new PlaywrightMcpSession.McpReply(false,
                        "locator('#iframeMenu').contentFrame().getByRole('button', { name: '确定' })", 0);
            }
            if ("browser_click".equals(tool)) {
                return new PlaywrightMcpSession.McpReply(false, "Done\n- Page URL: https://v1.chaoxing.test/manage?fid=2", 0);
            }
            return new PlaywrightMcpSession.McpReply(false, "Done\n- Page URL: https://v1.chaoxing.test/manage?ws=1", 0);
        });

        List<BrowserExploreModels.DraftStep> steps = new ArrayList<>();
        BrowserExploreTools tools = new BrowserExploreTools(session, steps, new ArrayList<>());
        tools.open_page("https://v1.chaoxing.test/manage?ws=1", false);
        tools.click_element("e1", "按钮1", false);
        tools.click_element("e2", "按钮2", false);
        tools.wait_for("加载完成", null, 3);
        tools.press_key("Escape");
        tools.press_key("Tab");

        List<String> types = steps.stream().map(BrowserExploreModels.DraftStep::stepType).toList();
        assertEquals(List.of("OPEN_PAGE", "IFRAME", "CLICK", "CLICK", "WAIT", "KEYBOARD", "KEYBOARD"), types,
                "同路径仅 query 参数变化不应清空 iframe 状态，同一 iframe 内只切一次");

        Map<String, Object> waitDetail = steps.get(4).stepDetail();
        assertEquals("TIME", waitDetail.get("waitType"));
        assertEquals(3, waitDetail.get("waitTime"));
        assertEquals("custom:wait_time", steps.get(4).mcpTool());

        assertEquals("ESCAPE", steps.get(5).stepDetail().get("keyboardKey"));
        assertEquals("Escape", steps.get(5).mcpArguments().get("key"));
        assertEquals("TAB", steps.get(6).stepDetail().get("keyboardKey"));
        assertEquals("Tab", steps.get(6).mcpArguments().get("key"));
    }

    @Test
    void verifyTextUsesFrameWhereMcpFoundTheText() {
        PlaywrightMcpSession session = mock(PlaywrightMcpSession.class);
        when(session.callTool(eq("browser_verify_text_visible"), anyMap())).thenReturn(new PlaywrightMcpSession.McpReply(false,
                "### Ran Playwright code\nawait expect(page.locator('#iframe_content').contentFrame().getByText('密码错误')).toBeVisible();\n- Page URL: https://x.test/\n", 0));

        List<BrowserExploreModels.DraftStep> steps = new ArrayList<>();
        BrowserExploreTools tools = new BrowserExploreTools(session, steps, new ArrayList<>());
        String r = tools.verify_text("密码错误");
        assertTrue(r.contains("断言通过"));
        assertEquals(2, steps.size());
        assertEquals("IFRAME", steps.get(0).stepType());
        assertEquals("ASSERT", steps.get(1).stepType());
    }
}
