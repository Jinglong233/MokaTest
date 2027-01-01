package com.mokatest.platform.demos.ai.browser;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LocatorParserTest {

    @Test
    void parsesSemanticLocatorsAndRoleName() {
        assertEquals(new LocatorParser.PlatformLocator("ROLE", "textbox::项目名称"),
                LocatorParser.parse("getByRole('textbox', { name: '项目名称', exact: true })"));
        assertEquals(new LocatorParser.PlatformLocator("ROLE", "button::保存\"并\"提交"),
                LocatorParser.parse("page.getByRole(\"button\", { name: '保存\"并\"提交' })"));
        assertEquals(new LocatorParser.PlatformLocator("PLACEHOLDER", "请输入客户姓名"),
                LocatorParser.parse("getByPlaceholder('请输入客户姓名')"));
        assertEquals(new LocatorParser.PlatformLocator("TEST_ID", "submit-btn"),
                LocatorParser.parse("getByTestId('submit-btn')"));
        assertEquals(new LocatorParser.PlatformLocator("LABEL", "客户等级"),
                LocatorParser.parse("getByLabel('客户等级')"));
        assertEquals(new LocatorParser.PlatformLocator("CSS", "div.item > button"),
                LocatorParser.parse("locator('div.item > button')"));
        assertEquals(new LocatorParser.PlatformLocator("XPATH", "//button[1]"),
                LocatorParser.parse("locator('xpath=//button[1]')"));
    }

    @Test
    void unsupportedRoleFallsBackWithoutThrowing() {
        LocatorParser.PlatformLocator loc = LocatorParser.parse("getByRole('progressbar-custom', { name: 'x' })");
        assertNotNull(loc.type());
        assertFalse(loc.value().isBlank());
        assertNotEquals("body", loc.value(), "解析兜底不能退化成无意义的 body 定位");
    }

    @Test
    void handlesRoleOnlyNthAndChainedLocatorArgsWithoutBodyFallback() {
        assertEquals(new LocatorParser.PlatformLocator("ROLE", "textbox"), LocatorParser.parse("getByRole('textbox')"));
        assertEquals(new LocatorParser.PlatformLocator("ROLE", "textbox::Search"),
                LocatorParser.parse("page.getByRole('textbox', { name: 'Search' }).nth(1)"));
        assertEquals(new LocatorParser.PlatformLocator("CSS", "form div.item input[type=\"text\"]"),
                LocatorParser.parse("page.locator('form').locator('div.item').locator('input[type=\"text\"]')"));
        Map<String, Object> bodyFallbackDto = LocatorParser.elementDto(
                new LocatorParser.PlatformLocator("CSS", "body"), "输入框", "getByRole('textbox')");
        assertNotEquals("body", ((Map<?, ?>) bodyFallbackDto.get("customLocator")).get("locatorValue"));
    }

    @Test
    void extractsMultilineLocatorAndIframeChainExpressions() {
        String reply = "### Ran Playwright code\n```js\nawait page\n  .locator('#iframe_content')\n  .contentFrame()\n  .getByRole('button', { name: '登录' });\n```\n- Page URL: https://x.test/";
        String expr = LocatorParser.extractExpression(reply);
        assertEquals("locator('#iframe_content').contentFrame().getByRole('button', { name: '登录' })", expr);
        LocatorParser.FrameChainLocator fc = LocatorParser.parseWithFrames(expr);
        assertEquals(1, fc.iframeChain().size(), "完整链式表达式保留外层 iframe 前缀");
        assertEquals(new LocatorParser.PlatformLocator("ROLE", "button::登录"), fc.locator());
        LocatorParser.FrameChainLocator full = LocatorParser.parseWithFrames("await page.locator('#iframe_content')\n .contentFrame()\n .getByRole('button', { name: '登录' })");
        assertEquals(1, full.iframeChain().size());
        assertEquals("#iframe_content", full.iframeChain().get(0).value());
        assertEquals(new LocatorParser.PlatformLocator("ROLE", "button::登录"), full.locator());
    }

    @Test
    void buildsPlatformElementDtoShapeWithLocatorChain() {
        Map<String, Object> dto = LocatorParser.elementDto(
                new LocatorParser.PlatformLocator("ROLE", "button::创建项目"),
                "创建项目按钮", "getByRole('button', { name: '创建项目' })");
        assertEquals("CUSTOM", dto.get("locatorSource"));
        Map<String, Object> custom = (Map<String, Object>) dto.get("customLocator");
        assertEquals("ROLE", custom.get("locatorType"));
        assertEquals("button::创建项目", custom.get("locatorValue"));
        List<Map<String, Object>> chain = (List<Map<String, Object>>) custom.get("locatorChain");
        assertFalse(chain.isEmpty());
        assertEquals("button::创建项目", chain.get(0).get("value"));
        assertNotNull(dto.get("locator"));
    }

    @Test
    void parsesIframeChainedLocatorIntoFrameChainAndInnerLocator() {
        LocatorParser.FrameChainLocator fc = LocatorParser.parseWithFrames(
                "locator('#iframe_content').contentFrame().getByRole('textbox', { name: '手机号/超星号' })");
        assertEquals(1, fc.iframeChain().size());
        assertEquals("CSS", fc.iframeChain().get(0).type());
        assertEquals("#iframe_content", fc.iframeChain().get(0).value());
        assertEquals(new LocatorParser.PlatformLocator("ROLE", "textbox::手机号/超星号"), fc.locator());
    }

    @Test
    void iframeInnerElementDtoDoesNotLeakOuterIframeCssFallback() {
        LocatorParser.FrameChainLocator fc = LocatorParser.parseWithFrames(
                "page.locator('#iframe_content').contentFrame().getByPlaceholder('手机号')");
        Map<String, Object> dto = LocatorParser.elementDto(fc.locator(), "手机号输入框", fc.innerExpression());
        Map<String, Object> custom = (Map<String, Object>) dto.get("customLocator");
        assertEquals("PLACEHOLDER", custom.get("locatorType"));
        assertEquals("手机号", custom.get("locatorValue"));
        List<Map<String, Object>> chain = (List<Map<String, Object>>) custom.get("locatorChain");
        for (Map<String, Object> item : chain) {
            assertNotEquals("#iframe_content", item.get("value"), "内部元素定位链不得包含外层 iframe 选择器");
        }

        LocatorParser.FrameChainLocator cssInner = LocatorParser.parseWithFrames(
                "locator('#iframe_content').contentFrame().locator('#phone-input')");
        assertEquals(new LocatorParser.PlatformLocator("CSS", "#phone-input"), cssInner.locator());
    }

    @Test
    void parsesExpectWrappedIframeTextLocator() {
        LocatorParser.FrameChainLocator fc = LocatorParser.parseWithFrames(
                "await expect(page.locator('#iframe_content').contentFrame().getByText('密码错误')).toBeVisible();");
        assertEquals(1, fc.iframeChain().size());
        assertEquals("#iframe_content", fc.iframeChain().get(0).value());
        assertEquals(new LocatorParser.PlatformLocator("TEXT", "密码错误"), fc.locator());
    }
}
