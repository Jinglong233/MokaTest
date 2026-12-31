package com.mokatest.platform.demos.ai.browser;

import com.mokatest.platform.demos.domain.ui.uiEnum.element.ElementLocatorRoleType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class LocatorParser {

    private static final Pattern QUOTED = Pattern.compile("'((?:\\\\.|[^'\\\\])*)'|\"((?:\\\\.|[^\"\\\\])*)\"");

    private LocatorParser() {
    }

    public record PlatformLocator(String type, String value) {
    }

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
            PlatformLocator frameLoc;
            if (selector.startsWith("xpath=")) {
                frameLoc = new PlatformLocator("XPATH", selector.substring(6));
            } else {
                frameLoc = new PlatformLocator("CSS", selector.startsWith("css=") ? selector.substring(4) : selector);
            }
            frames.add(frameLoc);
            rest = segment[1];
        }
        String innerExpr = rest.isBlank() ? expr : rest;
        PlatformLocator inner = parse(innerExpr);
        if (inner == null || inner.value() == null || inner.value().isBlank()) {
            String cssChain = extractCssChain(innerExpr);
            inner = new PlatformLocator("CSS", cssChain != null ? cssChain : "*");
        }
        return new FrameChainLocator(frames, inner, innerExpr);
    }

    private static String cleanCodePrefix(String raw) {
        if (raw == null || raw.isBlank()) return "";
        String s = raw.replace("```javascript", " ").replace("```js", " ").replace("```", " ")
                .replaceAll("\\s+", " ").trim();
        while (s.startsWith("//")) s = s.substring(2).trim();
        if (s.startsWith("await ")) s = s.substring(6).trim();
        if (s.startsWith("expect(")) return s;
        if (s.startsWith("page.")) s = s.substring(5).trim();
        return s;
    }

    private static String[] consumeIframeSegment(String expr) {
        if (expr == null || expr.isBlank()) return null;
        if (expr.startsWith("locator(")) {
            int close = matchingParen(expr, expr.indexOf('('));
            if (close < 0) return null;
            String after = expr.substring(close + 1).trim();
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

    private static String firstCallSegment(String expr, String method) {
        int idx = expr.indexOf(method + "(");
        if (idx < 0) return expr;
        String sub = expr.substring(idx);
        int close = matchingParen(sub, sub.indexOf('('));
        return close >= 0 ? sub.substring(0, close + 1) : sub;
    }

    private static String firstQuotedArg(String callExpr) {
        List<String> args = quotedArgs(callExpr);
        return args.isEmpty() ? null : args.get(0);
    }

    public static String extractExpression(String replyText) {
        if (replyText == null) return "";
        StringBuilder codeLines = new StringBuilder();
        for (String line : replyText.replace("```javascript", "").replace("```js", "").replace("```", "").split("\\r?\\n")) {
            String t = line.trim();
            if (t.isEmpty() || t.startsWith("#") || t.startsWith("- ")) continue;
            if (codeLines.length() > 0) codeLines.append(' ');
            codeLines.append(t);
        }
        String flat = codeLines.toString().replaceAll("\\s+", " ").trim();
        int expectIdx = flat.indexOf("expect(");
        if (expectIdx >= 0) {
            int parenIdx = flat.indexOf('(', expectIdx);
            int close = matchingParen(flat, parenIdx);
            if (close > parenIdx) flat = flat.substring(parenIdx + 1, close).trim();
        }
        Matcher m = Pattern.compile("(?:^|\\s)(?:await\\s+)?page\\b").matcher(flat);
        if (m.find()) {
            String sub = flat.substring(m.start()).trim();
            if (sub.startsWith("await ")) sub = sub.substring(6).trim();
            if (sub.startsWith("page")) sub = sub.substring(4).trim();
            flat = sub;
        } else if (flat.startsWith("await ")) {
            flat = flat.substring(6).trim();
        }
        String chained = normalizeChainWhitespace(trimToChainExpression(flat));
        if (chained.startsWith(".")) chained = chained.substring(1).trim();
        return chained;
    }

    private static String trimToChainExpression(String expr) {
        int depth = 0;
        char quote = 0;
        int lastCallEnd = -1;
        for (int i = 0; i < expr.length(); i++) {
            char c = expr.charAt(i);
            if (quote != 0) {
                if (c == '\\') i++;
                else if (c == quote) quote = 0;
                continue;
            }
            if (c == '\'' || c == '"') quote = c;
            else if (c == '(') depth++;
            else if (c == ')') {
                depth--;
                if (depth == 0) lastCallEnd = i + 1;
            } else if (c == ';' && depth == 0) {
                return expr.substring(0, i).trim();
            }
        }
        return lastCallEnd > 0 ? expr.substring(0, lastCallEnd).trim() : expr.trim();
    }

    private static String normalizeChainWhitespace(String expr) {
        StringBuilder sb = new StringBuilder();
        char quote = 0;
        for (int i = 0; i < expr.length(); i++) {
            char c = expr.charAt(i);
            if (quote != 0) {
                sb.append(c);
                if (c == '\\' && i + 1 < expr.length()) sb.append(expr.charAt(++i));
                else if (c == quote) quote = 0;
                continue;
            }
            if (c == '\'' || c == '"') {
                quote = c;
                sb.append(c);
            } else if (c == '.') {
                while (sb.length() > 0 && Character.isWhitespace(sb.charAt(sb.length() - 1))) {
                    sb.deleteCharAt(sb.length() - 1);
                }
                sb.append(c);
            } else if (Character.isWhitespace(c)) {
                int j = i + 1;
                while (j < expr.length() && Character.isWhitespace(expr.charAt(j))) j++;
                if (j < expr.length() && expr.charAt(j) != '.') sb.append(' ');
            } else {
                sb.append(c);
            }
        }
        return sb.toString().trim();
    }

    public static PlatformLocator parse(String expression) {
        if (expression == null || expression.isBlank()) return null;
        String expr = expression.trim();
        if (expr.startsWith("await ")) expr = expr.substring(6).trim();
        if (expr.startsWith("page.")) expr = expr.substring(5).trim();

        if (expr.startsWith("getByTestId(")) {
            List<String> args = quotedArgs(firstCallSegment(expr, "getByTestId"));
            if (!args.isEmpty()) return new PlatformLocator("TEST_ID", args.get(0));
        }
        if (expr.startsWith("getByRole(")) {
            String call = firstCallSegment(expr, "getByRole");
            List<String> args = quotedArgs(call);
            String role = args.isEmpty() ? "" : args.get(0).toLowerCase(Locale.ROOT);
            String name = roleNameOption(call, args);
            if (!role.isBlank() && isSupportedRole(role)) {
                return name.isBlank()
                        ? new PlatformLocator("ROLE", role)
                        : new PlatformLocator("ROLE", role + "::" + name);
            }
            if (!role.isBlank()) {
                String safeRole = role.replace("\\", "").replace("\"", "");
                if (!safeRole.isBlank()) return new PlatformLocator("CSS", "[role=\"" + safeRole + "\"]");
            }
        }
        if (expr.startsWith("getByPlaceholder(")) {
            List<String> args = quotedArgs(firstCallSegment(expr, "getByPlaceholder"));
            if (!args.isEmpty()) return new PlatformLocator("PLACEHOLDER", args.get(0));
        }
        if (expr.startsWith("getByLabel(")) {
            List<String> args = quotedArgs(firstCallSegment(expr, "getByLabel"));
            if (!args.isEmpty()) return new PlatformLocator("LABEL", args.get(0));
        }
        if (expr.startsWith("getByTitle(")) {
            List<String> args = quotedArgs(firstCallSegment(expr, "getByTitle"));
            if (!args.isEmpty()) return new PlatformLocator("TITLE", args.get(0));
        }
        if (expr.startsWith("getByAltText(")) {
            List<String> args = quotedArgs(firstCallSegment(expr, "getByAltText"));
            if (!args.isEmpty()) return new PlatformLocator("ALT", args.get(0));
        }
        if (expr.startsWith("getByText(")) {
            List<String> args = quotedArgs(firstCallSegment(expr, "getByText"));
            if (!args.isEmpty()) {
                String text = args.get(0);
                return new PlatformLocator(text.length() <= 30 ? "TEXT" : "TEXT_CONTAINS", text);
            }
        }
        String cssChain = extractCssChain(expr);
        if (cssChain != null && !cssChain.isBlank()) {
            if (cssChain.startsWith("xpath=")) return new PlatformLocator("XPATH", cssChain.substring(6));
            if (cssChain.startsWith("css=")) cssChain = cssChain.substring(4);
            return new PlatformLocator("CSS", cssChain);
        }
        if (expr.startsWith("xpath=")) return new PlatformLocator("XPATH", expr.substring(6));
        if (!expr.startsWith("getBy")) return new PlatformLocator("CSS", expr);
        return null;
    }

    private static String extractCssChain(String expr) {
        if (expr == null || expr.isBlank()) return null;
        List<String> parts = new ArrayList<>();
        int idx = 0;
        while ((idx = expr.indexOf("locator(", idx)) >= 0) {
            int close = matchingParen(expr, expr.indexOf('(', idx));
            if (close < 0) break;
            List<String> args = quotedArgs(expr.substring(idx, close + 1));
            if (!args.isEmpty()) {
                String arg = args.get(0);
                if (!arg.startsWith("internal:") && !arg.contains("contentFrame")) {
                    parts.add(arg);
                }
            }
            idx = close + 1;
        }
        if (parts.isEmpty()) return null;
        return String.join(" ", parts);
    }

    public static Map<String, Object> elementDto(PlatformLocator locator, String elementName, String generatedJsLocator) {
        String cssFallback = cssFallback(generatedJsLocator);
        PlatformLocator effective = locator;
        if (effective == null || effective.value() == null || effective.value().isBlank()
                || "body".equals(effective.value())) {
            effective = new PlatformLocator("CSS", cssFallback != null ? cssFallback : "*");
        }
        List<Map<String, Object>> chain = new ArrayList<>();
        chain.add(locatorCandidate(effective.type(), effective.value(), 95));
        if (cssFallback != null && !cssFallback.equals(effective.value())) {
            chain.add(locatorCandidate("CSS", cssFallback, 50));
        }
        Map<String, Object> custom = BrowserExploreModels.mapOf(
                "elementName", elementName == null ? "AI 元素" : elementName,
                "locatorType", effective.type(),
                "locatorValue", effective.value(),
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
        if (jsExpr == null || jsExpr.isBlank()) return null;
        int locIdx = jsExpr.indexOf("locator(");
        if (locIdx < 0) return null;
        String tail = jsExpr.substring(locIdx);
        List<String> args = quotedArgs(firstCallSegment(tail, "locator"));
        if (args.isEmpty()) return null;
        String arg = args.get(0);
        if (arg.startsWith("xpath=") || arg.startsWith("internal:") || "body".equals(arg)) return null;
        if (arg.startsWith("css=")) arg = arg.substring(4);
        return arg.isBlank() ? null : arg;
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
