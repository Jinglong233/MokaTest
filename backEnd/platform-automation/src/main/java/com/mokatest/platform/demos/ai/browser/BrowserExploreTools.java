package com.mokatest.platform.demos.ai.browser;

import com.mokatest.platform.demos.ai.browser.mcp.PlaywrightMcpSession;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import static com.mokatest.platform.demos.ai.browser.BrowserExploreModels.*;
import static com.mokatest.platform.demos.ai.browser.LocatorParser.elementDto;
import static com.mokatest.platform.demos.ai.browser.LocatorParser.extractExpression;

public class BrowserExploreTools {

    private static final int SNAPSHOT_LIMIT = 7000;
    private static final Pattern FAILURE_HINT = Pattern.compile(
            "timed out|timeout|not visible|assertion failed|expect\\(received\\)", Pattern.CASE_INSENSITIVE);

    private final PlaywrightMcpSession session;
    private final List<DraftStep> steps;
    private final List<JournalEntry> journal;
    private int verifiedAssertions = 0;
    private int unverifiedActions = 0;
    private int secretSeq = 0;
    private int journalSeq = 0;
    private final List<String> activeIframeKeys = new ArrayList<>();
    private String lastBaseUrl = "";
    private boolean finished = false;
    private String finishSummary = "";

    public BrowserExploreTools(PlaywrightMcpSession session, List<DraftStep> steps,
                               List<JournalEntry> journal) {
        this.session = session;
        this.steps = steps;
        this.journal = journal;
    }

    public boolean isFinished() {
        return finished;
    }

    public int verifiedAssertions() {
        return verifiedAssertions;
    }

    public String finishSummary() {
        return finishSummary;
    }

    @Tool(description = "获取当前页面的可访问性结构快照，包含元素 ref（如 e12）以及当前 Page URL 和 Title。导航或点击后如看不到新元素就重新调用")
    public String observe_page(@ToolParam(description = "简短说明本次观察目的，可空", required = false) String reason) {
        McpReplySafe r = callMcp("browser_snapshot", mapOf(), "observe");
        String text = r.text();
        String out = text.length() > SNAPSHOT_LIMIT
                ? text.substring(0, SNAPSHOT_LIMIT) + "\n...（快照过长已截断，请使用 find_on_page 按关键词查找元素）"
                : text;
        journal("observe_page", reason == null ? "观察页面" : reason, !r.error(), out);
        return out;
    }

    @Tool(description = "在当前页面快照中按关键词查找元素，返回匹配节点及附近上下文和 ref，适合在大页面快速定位而不拉取全量快照")
    public String find_on_page(@ToolParam(description = "要找的元素文字或名称关键词") String text) {
        McpReplySafe r = callMcp("browser_find", mapOf("text", text, "maxResults", 8), "find");
        String out = r.text();
        if (out.length() > SNAPSHOT_LIMIT) out = out.substring(0, SNAPSHOT_LIMIT);
        journal("find_on_page", text, !r.error(), out);
        return out;
    }

    @Tool(description = "打开一个 http/https 网页地址，只用于跳转到新的业务流程入口或起始页")
    public String open_page(@ToolParam(description = "完整的 http/https URL") String url) {
        if (url == null || !(url.startsWith("http://") || url.startsWith("https://"))) {
            return "拒绝访问：仅允许 http/https URL";
        }
        McpReplySafe r = callMcp("browser_navigate", mapOf("url", url), "goto " + url);
        if (!r.error()) {
            activeIframeKeys.clear();
            lastBaseUrl = baseUrlOf(url);
            steps.add(openPage(url));
            unverifiedActions++;
        }
        journal("open_page", url, !r.error(), r.text());
        return r.error() ? "导航失败：" + compact(r.text()) : summarizeAction(r.text());
    }

    @Tool(description = "点击页面元素。target 优先传快照中的 ref（如 e15），系统会自动生成持久定位器并记录为草稿步骤")
    public String click_element(@ToolParam(description = "快照中的元素 ref，如 e15") String target,
                                @ToolParam(description = "元素的语义名称，如 创建项目按钮") String elementName,
                                @ToolParam(description = "是否双击，默认 false", required = false) Boolean doubleClick) {
        LocatorInfo loc = generateLocator(target, elementName);
        boolean dbl = Boolean.TRUE.equals(doubleClick);
        Map<String, Object> args = mapOf("target", target, "element", elementName);
        if (dbl) args.put("doubleClick", true);
        McpReplySafe r = callMcp("browser_click", args, "click " + elementName);
        if (!r.error()) {
            syncIframeContext(loc.iframeChain(), r.text());
            steps.add(new DraftStep("CLICK", (dbl ? "双击 " : "点击 ") + elementName,
                    mapOf("stepType", "CLICK", "clickType", dbl ? "DOUBLE_CLICK" : "SINGLE_CLICK",
                            "element", elementDto(loc.locator(), elementName, loc.innerJsExpr()), "setting", defaultSetting()),
                    "browser_click", mapOf("target", loc.jsLocator(), "element", elementName, "doubleClick", dbl)));
            unverifiedActions++;
        }
        journal("click_element", elementName, !r.error(), loc.jsLocator() + " -> " + r.text());
        return r.error() ? "点击失败：" + compact(r.text()) : summarizeAction(r.text());
    }

    @Tool(description = "在输入框中填写文本（覆盖原有值）")
    public String fill_input(@ToolParam(description = "快照中的输入框 ref，如 e5") String target,
                             @ToolParam(description = "要填写的值") String value,
                             @ToolParam(description = "输入框语义名称，如 项目名称输入框") String elementName) {
        LocatorInfo loc = generateLocator(target, elementName);
        McpReplySafe r = callMcp("browser_type", mapOf("target", target, "element", elementName, "text", value), "fill " + elementName);
        if (!r.error()) {
            syncIframeContext(loc.iframeChain(), r.text());
            steps.add(new DraftStep("KEYBOARD", "输入 " + elementName,
                    mapOf("stepType", "KEYBOARD", "inputType", "NORMAL", "element",
                            elementDto(loc.locator(), elementName, loc.innerJsExpr()),
                            "inputValue", value, "isAdditional", 0, "setting", defaultSetting()),
                    "browser_type", mapOf("target", loc.jsLocator(), "element", elementName, "text", value)));
            unverifiedActions++;
        }
        journal("fill_input", elementName, !r.error(), loc.jsLocator() + " value=" + value);
        return r.error() ? "输入失败：" + compact(r.text()) : summarizeAction(r.text());
    }

    @Tool(description = "在原生下拉框 select 中选择指定值")
    public String select_option(@ToolParam(description = "下拉框 ref") String target,
                                @ToolParam(description = "要选择的 option 值") String optionValue,
                                @ToolParam(description = "下拉框语义名称") String elementName) {
        LocatorInfo loc = generateLocator(target, elementName);
        McpReplySafe r = callMcp("browser_select_option",
                mapOf("target", target, "element", elementName, "values", List.of(optionValue)), "select " + elementName);
        if (!r.error()) {
            syncIframeContext(loc.iframeChain(), r.text());
            steps.add(new DraftStep("CLICK", "选择 " + elementName,
                    mapOf("stepType", "CLICK", "clickType", "SELECT", "element",
                            elementDto(loc.locator(), elementName, loc.innerJsExpr()),
                            "optionValue", optionValue, "setting", defaultSetting()),
                    "browser_select_option", mapOf("target", loc.jsLocator(), "element", elementName, "values", List.of(optionValue))));
            unverifiedActions++;
        }
        journal("select_option", elementName, !r.error(), optionValue);
        return r.error() ? "选择失败：" + compact(r.text()) : summarizeAction(r.text());
    }

    @Tool(description = "按键盘按键（如 Enter、Escape）。只有 Enter/Delete/Space/Backspace 会写入草稿，其他辅助键仅在探索期生效")
    public String press_key(@ToolParam(description = "Playwright 键名，如 Enter、Escape") String key) {
        McpReplySafe r = callMcp("browser_press_key", mapOf("key", key), "press " + key);
        if (!r.error()) {
            String enumKey = mapKeyboardEnum(key);
            String playwrightKey = mapPlaywrightKey(key);
            if (enumKey != null) {
                steps.add(new DraftStep("KEYBOARD", "按下 " + enumKey,
                        mapOf("stepType", "KEYBOARD", "inputType", "KEYBOARD", "keyboardKey", enumKey, "setting", defaultSetting()),
                        "browser_press_key", mapOf("key", playwrightKey)));
                unverifiedActions++;
            }
        }
        journal("press_key", key, !r.error(), r.text());
        if (r.error()) return "按键失败：" + compact(r.text());
        if (mapKeyboardEnum(key) == null) return "已在探索会话按下 " + key + "（该辅助键不单独写入脚本草稿，请尽量用明确的点击/选择步骤替代关键动作）";
        return summarizeAction(r.text());
    }

    @Tool(description = "等待指定文本出现或消失（也可短时等待），避免在页面还没加载出来时盲目点击。不要用来代替最终断言")
    public String wait_for(@ToolParam(description = "等待出现的文本，可空", required = false) String text,
                           @ToolParam(description = "等待消失的文本，可空", required = false) String textGone,
                           @ToolParam(description = "最长等待秒数（1~10），可空", required = false) Integer timeSeconds) {
        Map<String, Object> args = mapOf();
        if (text != null && !text.isBlank()) args.put("text", text);
        if (textGone != null && !textGone.isBlank()) args.put("textGone", textGone);
        if (timeSeconds != null) args.put("time", Math.max(1, Math.min(10, timeSeconds)));
        McpReplySafe r = callMcp("browser_wait_for", args, "wait " + (text != null ? text : textGone));
        journal("wait_for", text != null ? text : textGone, !r.error(), r.text());
        return r.error() ? "等待超时或失败：" + compact(r.text()) : "等待完成\n" + summarizeAction(r.text());
    }

    @Tool(description = "验证指定文字当前在页面上可见。只有真实验证通过才会作为 ASSERT 断言步骤写入草稿")
    public String verify_text(@ToolParam(description = "预期页面上可见的文本，如 创建成功") String expectedText) {
        McpReplySafe r = callMcp("browser_verify_text_visible", mapOf("text", expectedText), "verify text " + expectedText);
        boolean ok = verifyPassed(!r.error(), r.text());
        if (ok) {
            // MCP verify_text_visible 遍历所有 frame 找首个匹配文本，从回放代码表达式还原它所在的 iframe 链
            List<LocatorParser.PlatformLocator> textFrames = r.text().contains("expect(")
                    ? LocatorParser.parseWithFrames(r.text()).iframeChain() : List.of();
            syncIframeContext(textFrames, r.text());
            steps.add(new DraftStep("ASSERT", "断言文本可见：" + abbreviate(expectedText, 20),
                    mapOf("stepType", "ASSERT", "assertType", "TEXT_EXIST", "assertText", expectedText, "setting", defaultSetting()),
                    "browser_verify_text_visible", mapOf("text", expectedText)));
            markVerified("verify_text", expectedText, r.text());
        } else {
            journal("verify_text", expectedText, false, r.text());
        }
        return ok ? "断言通过：已看到文本「" + expectedText + "」，并已加入草稿断言"
                : "断言未通过：当前页面未出现预期文本「" + expectedText + "」。请重新 observe_page 查看页面真实状态（注意是测试未满足还是产品异常）";
    }

    @Tool(description = "验证输入框当前的值等于预期值。只有真实验证通过才会写入草稿断言")
    public String verify_value(@ToolParam(description = "输入框 ref") String target,
                               @ToolParam(description = "输入框语义名称") String elementName,
                               @ToolParam(description = "预期输入值") String expectedValue) {
        LocatorInfo loc = generateLocator(target, elementName);
        McpReplySafe r = callMcp("browser_verify_value",
                mapOf("type", "textbox", "element", elementName, "target", target, "value", expectedValue), "verify value " + elementName);
        boolean ok = verifyPassed(!r.error(), r.text());
        if (ok) {
            syncIframeContext(loc.iframeChain(), r.text());
            steps.add(new DraftStep("ASSERT", "断言输入值：" + elementName,
                    mapOf("stepType", "ASSERT", "assertType", "ELEMENT_ARRTRIBUTE",
                            "element", elementDto(loc.locator(), elementName, loc.innerJsExpr()),
                            "elementAttribute", "value", "assertRelationship", "EQUALS", "exceptValue", expectedValue,
                            "setting", defaultSetting()),
                    "browser_verify_value", mapOf("type", "textbox", "element", elementName,
                            "target", loc.jsLocator(), "value", expectedValue)));
            markVerified("verify_value", elementName, r.text());
        } else {
            journal("verify_value", elementName, false, r.text());
        }
        return ok ? "断言通过：输入值符合预期，已加入草稿"
                : "断言未通过：输入框值不等于预期（可能是输入未生效或页面已重置）。返回信息：" + compact(r.text());
    }

    @Tool(description = "验证当前页面 URL 包含指定片段（例如 /projects 或 created=1）。真实匹配才写入草稿断言")
    public String verify_url(@ToolParam(description = "URL 中预期包含的路径或参数片段，如 /dashboard") String urlFragment) {
        McpReplySafe r = callMcp("browser_snapshot", mapOf(), "verify url");
        String pageUrl = extractPageUrl(r.text());
        boolean ok = !r.error() && pageUrl.contains(urlFragment);
        if (ok) {
            steps.add(new DraftStep("ASSERT", "断言 URL 包含 " + urlFragment,
                    mapOf("stepType", "ASSERT", "assertType", "PAGE_ARRTRIBUTE", "pageAttribute", "PAGE_URL",
                            "assertRelationship", "CONTAINS", "exceptValue", urlFragment, "setting", defaultSetting()),
                    "custom:verify_url", mapOf("fragment", urlFragment)));
            markVerified("verify_url", pageUrl, "URL=" + pageUrl);
        } else {
            journal("verify_url", urlFragment, false, "当前 URL=" + pageUrl);
        }
        return ok ? "断言通过：当前 URL（" + pageUrl + "）包含「" + urlFragment + "」，已加入草稿"
                : "断言未通过：当前 URL 是「" + pageUrl + "」，不包含「" + urlFragment + "」";
    }

    @Tool(returnDirect = true, description = "当目标业务流程已走完且关键业务结果已通过 verify_* 断言时调用，声明探索完成。声明后系统会把草稿放到全新浏览器会话中独立回放验证")
    public String finish_exploration(@ToolParam(description = "总结本次验证了什么业务流程和结果") String summary) {
        if (verifiedAssertions == 0) {
            return "不能结束探索：还没有任何通过的断言。请先调用 verify_text / verify_value / verify_url 对业务结果做真实验证。";
        }
        if (unverifiedActions > 0) {
            return "不能结束探索：最后一次断言通过之后又执行了 " + unverifiedActions + " 个新动作但还没验证结果。请先观察并调用 verify_* 验证这些动作的结果。";
        }
        finished = true;
        finishSummary = summary == null ? "" : summary;
        journal("finish_exploration", summary, true, "探索完成，进入干净回放");
        return "已记录探索完成，系统将开始生成草稿并在全新隔离会话中回放验证。";
    }

    private LocatorInfo generateLocator(String target, String elementName) {
        McpReplySafe r = callMcp("browser_generate_locator", mapOf("target", target, "element", elementName), "gen locator");
        String js = r.error() ? target : extractExpression(r.text());
        if (js.isBlank() || (js.startsWith("e") && js.matches("e[0-9]+"))) js = target;
        LocatorParser.FrameChainLocator fc = LocatorParser.parseWithFrames(js);
        return new LocatorInfo(js, fc.innerExpression(), fc.locator(), fc.iframeChain());
    }

    /**
     * 按目标元素所在的 iframe 链与当前草稿所在 iframe 上下文求差，在草稿中补齐 IFRAME 切入 / EXIT 步骤，
     * 使后续 KEYBOARD/CLICK/ASSERT 的平台 Java 回放都在正确的 Frame 上执行。
     */
    private void syncIframeContext(List<LocatorParser.PlatformLocator> targetChain, String replyText) {
        String pageUrl = extractPageUrl(replyText);
        if (!pageUrl.isEmpty()) {
            String base = baseUrlOf(pageUrl);
            if (!lastBaseUrl.isEmpty() && !base.equals(lastBaseUrl)) activeIframeKeys.clear();
            if (!base.isEmpty()) lastBaseUrl = base;
        }
        List<String> targetKeys = new ArrayList<>();
        for (LocatorParser.PlatformLocator f : targetChain) targetKeys.add(f.type() + "::" + f.value());

        int common = 0;
        while (common < activeIframeKeys.size() && common < targetKeys.size()
                && activeIframeKeys.get(common).equals(targetKeys.get(common))) {
            common++;
        }
        for (int i = 0; i < activeIframeKeys.size() - common; i++) {
            steps.add(new DraftStep("IFRAME", "退出 iframe 框架",
                    mapOf("stepType", "IFRAME", "switchIframeType", "EXIT", "setting", defaultSetting()),
                    "custom:iframe_switch", mapOf("exit", true)));
        }
        for (int i = common; i < targetChain.size(); i++) {
            LocatorParser.PlatformLocator frameLoc = targetChain.get(i);
            steps.add(new DraftStep("IFRAME", "切换到 iframe 框架",
                    mapOf("stepType", "IFRAME", "switchIframeType", "ELEMENT",
                            "element", elementDto(frameLoc, "iframe框架", null), "setting", defaultSetting()),
                    "custom:iframe_switch", mapOf("exit", false, "selector", frameLoc.value())));
        }
        activeIframeKeys.clear();
        activeIframeKeys.addAll(targetKeys);
    }

    private static String baseUrlOf(String url) {
        if (url == null) return "";
        int hash = url.indexOf('#');
        return hash >= 0 ? url.substring(0, hash) : url;
    }

    private McpReplySafe callMcp(String tool, Map<String, Object> args, String debugTag) {
        PlaywrightMcpSession.McpReply reply = session.callTool(tool, args);
        return new McpReplySafe(reply.error(), reply.text() == null ? "" : reply.text());
    }

    private void markVerified(String tool, String intent, String rawSummary) {
        verifiedAssertions++;
        unverifiedActions = 0;
        journal(tool, intent, true, rawSummary);
    }

    private void journal(String tool, String intent, boolean success, String summary) {
        journal.add(new JournalEntry(++journalSeq, tool, abbreviate(intent, 200),
                success, abbreviate(summary, 400)));
    }

    static boolean verifyPassed(boolean mcpNoError, String text) {
        if (!mcpNoError) return false;
        if (text == null || text.isBlank()) return false;
        return !FAILURE_HINT.matcher(text).find();
    }

    private static String summarizeAction(String text) {
        if (text == null) return "";
        StringBuilder sb = new StringBuilder();
        for (String line : text.split("\n")) {
            String t = line.trim();
            if (t.startsWith("- Page URL:") || t.startsWith("- Page Title:") || t.startsWith("### Modal") || t.startsWith("- Dialog")) {
                if (sb.length() < 1200) sb.append(line).append("\n");
            }
        }
        if (sb.isEmpty()) sb.append(abbreviate(text, 1200));
        return sb.toString().trim();
    }

    static String extractPageUrl(String snapshotText) {
        if (snapshotText != null) {
            for (String line : snapshotText.split("\n")) {
                String t = line.trim();
                if (t.startsWith("- Page URL:")) return t.substring("- Page URL:".length()).trim();
            }
        }
        return "";
    }

    private static String compact(String text) {
        return abbreviate(redactStatic(text), 600);
    }

    private static String redactStatic(String s) {
        return s == null ? "" : s.replaceAll("\\s+", " ").trim();
    }

    private static String mapKeyboardEnum(String key) {
        if (key == null) return null;
        return switch (key.toLowerCase(Locale.ROOT)) {
            case "enter" -> "ENTER";
            case "delete" -> "DELETE";
            case "space", " " -> "SPACE";
            case "backspace" -> "BACKSPACE";
            default -> null;
        };
    }

    private static String mapPlaywrightKey(String key) {
        String e = mapKeyboardEnum(key);
        if (e == null) return key;
        return switch (e) {
            case "ENTER" -> "Enter";
            case "DELETE" -> "Delete";
            case "SPACE" -> "Space";
            case "BACKSPACE" -> "Backspace";
            default -> key;
        };
    }

    private record LocatorInfo(String jsLocator, String innerJsExpr, LocatorParser.PlatformLocator locator,
                               List<LocatorParser.PlatformLocator> iframeChain) {
    }

    private record McpReplySafe(boolean error, String text) {
    }
}
