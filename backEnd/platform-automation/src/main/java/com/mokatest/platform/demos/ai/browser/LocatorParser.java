package com.mokatest.platform.demos.ai.browser;

import com.mokatest.platform.demos.domain.ui.uiEnum.element.ElementLocatorRoleType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class LocatorParser {

    private static final Pattern QUOTED = Pattern.compile("'((?:\\\\.|[^'\\\\])*)'|\"((?:\\\\.|[^\"\\\\])*)\"");

    private LocatorParser() {
    }

    public record PlatformLocator(String type, String value) {
    }

    /**
     * 带 iframe 层级的定位解析结果：iframeChain 为从外到内需要依次切入的 iframe 定位（相对当前 frame），
     * locator 为最内层目标元素相对所在 frame 的定位，innerExpression 为去除 iframe 前缀后的内部表达式。
     */
    public record FrameChainLocator(List<PlatformLocator> iframeChain, PlatformLocator locator, String innerExpression) {
    }

    public static FrameChainLocator parseWithFrames(String raw) {
        String expr = cleanCodePrefix(raw);
        int expectIdx = expr.indexOf("expect(");
        if (expectIdx >= 0) {
            String inside = extractCallFirstArg(expr.substring(expectIdx), "expect");
            if (inside != null && !inside.isBlank()) {
                expr = cleanCodePrefix(inside);
            }
        }
        List<PlatformLocator> frames = new ArrayList<>();
        String rest = expr;
        while (true) {
            String[] segment = consumeIframeSegment(rest);
            if (segment == null) break;
            String selector = segment[0];
            PlatformLocator frameLoc = parse("locator(\"" + selector.replace("\\", "\\\\").replace("\"", "\\\"") + "\")");
            if ("CSS".equals(frameLoc.type()) && selector.startsWith("xpath=")) {
                frameLoc = new PlatformLocator("XPATH", selector.substring(6));
            }
            frames.add(frameLoc);
            rest = segment[1];
        }
        String innerExpr = rest.isBlank() ? expr : rest;
        return new FrameChainLocator(frames, parse(innerExpr), innerExpr);
    }

    private static String cleanCodePrefix(String raw) {
        if (raw == null || raw.isBlank()) return "";
        String s = raw.trim();
        while (s.startsWith("//")) s = s.substring(2).trim();
        if (s.startsWith("await ")) s = s.substring(6).trim();
        if (s.startsWith("page.")) s = s.substring(5).trim();
        return s;
    }

    private static String[] consumeIframeSegment(String expr) {
        if (expr == null || expr.isBlank()) return null;
        if (expr.startsWith("locator(")) {
            int close = matchingParen(expr, expr.indexOf('('));
            if (close < 0) return null;
            String after = expr.substring(close + 1);
            if (!after.startsWith(".contentFrame()")) return null;
            String arg = firstQuotedArg(expr.substring(0, close + 1));
            if (arg == null || arg.isBlank()) return null;
            String rest = after.substring(".contentFrame()".length()).trim();
            if (rest.startsWith(".")) rest = rest.substring(1).trim();
            return new String[]{arg, rest};
        }
        if (expr.startsWith("frameLocator(")) {
            int close = matchingParen(expr, expr.indexOf('('));
            if (close < 0) return null;
            String after = expr.substring(close + 1).trim();
            String arg = firstQuotedArg(expr.substring(0, close + 1));
            if (arg == null || arg.isBlank() || !after.startsWith(".")) return null;
            return new String[]{arg, after.substring(1).trim()};
        }
        return null;
    }

    private static int matchingParen(String text, int openIdx) {
        int depth = 0;
        char quote = 0;
        for (int i = openIdx; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quote != 0) {
                if (c == '\\') i++;
                else if (c == quote) quote = 0;
                continue;
            }
            if (c == '\'' || c == '"') quote = c;
            else if (c == '(') depth++;
            else if (c == ')' && --depth == 0) return i;
        }
        return -1;
    }

    private static String extractCallFirstArg(String callExpr, String method) {
        int openIdx = callExpr.indexOf(method + "(");
        if (openIdx < 0) return null;
        int close = matchingParen(callExpr, callExpr.indexOf('(', openIdx));
        if (close < 0) return null;
        return callExpr.substring(callExpr.indexOf('(', openIdx) + 1, close).trim();
    }

    private static String firstQuotedArg(String callExpr) {
        List<String> args = quotedArgs(callExpr);
        return args.isEmpty() ? null : args.get(0);
    }

    public static String extractExpression(String replyText) {
        if (replyText == null) {
            return "";
        }
        for (String rawLine : replyText.replace("```", "\n").split("\n")) {
            String s = rawLine.trim();
            for (String prefix : List.of("await page.", "page.", "")) {
                if (s.startsWith(prefix) && s.length() > prefix.length()
                        && (s.substring(prefix.length()).startsWith("getBy")
                        || s.substring(prefix.length()).startsWith("locator("))) {
                    String expr = s.substring(prefix.length());
                    int semicolon = expr.indexOf(';');
                    return semicolon > 0 ? expr.substring(0, semicolon).trim() : expr.trim();
                }
            }
        }
        return replyText.trim();
    }

    public static PlatformLocator parse(String expression) {
        if (expression == null || expression.isBlank()) {
            return new PlatformLocator("CSS", "body");
        }
        String expr = expression.trim();
        if (expr.startsWith("await ")) expr = expr.substring(6).trim();
        if (expr.startsWith("page.")) expr = expr.substring(5).trim();
        if (expr.startsWith("getByTestId(")) {
            List<String> args = quotedArgs(expr);
            if (!args.isEmpty()) return new PlatformLocator("TEST_ID", args.get(0));
        }
        if (expr.startsWith("getByRole(")) {
            List<String> args = quotedArgs(expr);
            String role = args.isEmpty() ? "" : args.get(0).toLowerCase();
            String name = roleNameOption(expr, args);
            if (!role.isBlank() && !name.isBlank() && isSupportedRole(role)) {
                return new PlatformLocator("ROLE", role + "::" + name);
            }
        }
        if (expr.startsWith("getByPlaceholder(")) {
            List<String> args = quotedArgs(expr);
            if (!args.isEmpty()) return new PlatformLocator("PLACEHOLDER", args.get(0));
        }
        if (expr.startsWith("getByLabel(")) {
            List<String> args = quotedArgs(expr);
            if (!args.isEmpty()) return new PlatformLocator("LABEL", args.get(0));
        }
        if (expr.startsWith("getByTitle(")) {
            List<String> args = quotedArgs(expr);
            if (!args.isEmpty()) return new PlatformLocator("TITLE", args.get(0));
        }
        if (expr.startsWith("getByAltText(")) {
            List<String> args = quotedArgs(expr);
            if (!args.isEmpty()) return new PlatformLocator("ALT", args.get(0));
        }
        if (expr.startsWith("getByText(")) {
            List<String> args = quotedArgs(expr);
            if (!args.isEmpty()) {
                String text = args.get(0);
                return new PlatformLocator(text.length() <= 30 ? "TEXT" : "TEXT_CONTAINS", text);
            }
        }
        int locIdx = expr.indexOf("locator(");
        if (locIdx >= 0) {
            String tail = expr.substring(locIdx);
            List<String> args = quotedArgs(tail);
            if (!args.isEmpty()) {
                String selector = args.get(0);
                if (selector.startsWith("xpath=")) return new PlatformLocator("XPATH", selector.substring(6));
                if (selector.startsWith("css=")) selector = selector.substring(4);
                return new PlatformLocator("CSS", selector);
            }
        }
        if (expr.startsWith("xpath=")) return new PlatformLocator("XPATH", expr.substring(6));
        if (!expr.startsWith("getBy")) return new PlatformLocator("CSS", expr);
        return new PlatformLocator("CSS", fallbackCss(expr));
    }

    public static Map<String, Object> elementDto(PlatformLocator locator, String elementName, String generatedJsLocator) {
        List<Map<String, Object>> chain = new ArrayList<>();
        chain.add(locatorCandidate(locator.type(), locator.value(), 95));
        String cssFallback = cssFallback(generatedJsLocator);
        if (cssFallback != null && !cssFallback.equals(locator.value())) {
            chain.add(locatorCandidate("CSS", cssFallback, 50));
        }
        Map<String, Object> custom = BrowserExploreModels.mapOf(
                "elementName", elementName == null ? "AI 元素" : elementName,
                "locatorType", locator.type(),
                "locatorValue", locator.value(),
                "locatorChain", chain);
        return BrowserExploreModels.mapOf(
                "locatorSource", "CUSTOM",
                "customLocator", custom,
                "locator", new LinkedHashMap<String, Object>());
    }

    private static Map<String, Object> locatorCandidate(String type, String value, int score) {
        return BrowserExploreModels.mapOf("type", type, "value", value, "score", score);
    }

    private static String cssFallback(String jsExpr) {
        String css = lastCssArg(jsExpr);
        return css != null && !css.equals("body") ? css : null;
    }

    private static String fallbackCss(String expr) {
        String css = lastCssArg(expr);
        return css != null ? css : "body";
    }

    private static String lastCssArg(String jsExpr) {
        if (jsExpr == null) return null;
        String found = null;
        int idx = 0;
        while ((idx = jsExpr.indexOf("locator(", idx)) >= 0) {
            List<String> args = quotedArgs(jsExpr.substring(idx));
            if (!args.isEmpty()) {
                String arg = args.get(0);
                if (!arg.startsWith("internal:") && !arg.startsWith("xpath=") && !arg.contains("contentFrame")) {
                    found = arg.startsWith("css=") ? arg.substring(4) : arg;
                }
            }
            idx += "locator(".length();
        }
        return found;
    }

    private static boolean isSupportedRole(String role) {
        try {
            ElementLocatorRoleType.parseRoleType(role);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static String roleNameOption(String expr, List<String> positionalArgs) {
        Matcher m = Pattern.compile("name\\s*:\\s*('(?:\\\\.|[^'\\\\])*'|\"(?:\\\\.|[^\"\\\\])*\")").matcher(expr);
        if (m.find()) {
            List<String> values = quotedArgs(m.group(1));
            return values.isEmpty() ? "" : values.get(0);
        }
        return positionalArgs.size() > 1 ? positionalArgs.get(1) : "";
    }

    private static List<String> quotedArgs(String text) {
        List<String> result = new ArrayList<>();
        Matcher m = QUOTED.matcher(text);
        while (m.find()) {
            String raw = m.group(1) != null ? m.group(1) : m.group(2);
            result.add(unescape(raw));
        }
        return result;
    }

    private static String unescape(String s) {
        return s.replace("\\'", "'").replace("\\\"", "\"").replace("\\\\", "\\");
    }
}
