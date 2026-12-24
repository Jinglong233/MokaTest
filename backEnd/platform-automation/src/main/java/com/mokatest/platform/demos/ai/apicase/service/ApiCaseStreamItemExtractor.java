package com.mokatest.platform.demos.ai.apicase.service;

import com.alibaba.fastjson.JSON;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * 模型流式输出增量扫描器：从根 JSON 的 add / update 数组里，按完整 JSON 对象闭合边界逐条提取元素。
 * 不依赖文本分块对齐，块边界落在任意字符（包括字符串转义符、嵌套括号内）都能正确切出完整单条 JSON。
 */
public class ApiCaseStreamItemExtractor {

    public record ExtractedItem(String arrayKey, String rawJson) {
    }

    private final Deque<Character> stack = new ArrayDeque<>();

    private boolean inString;
    private boolean escaped;
    private int stringStart = -1;
    private boolean pendingKeyCheck;
    private int closedStringEnd = -1;
    private String lastRootKey;

    private int targetArrayDepth = -1;
    private String activeArrayKey;

    private int itemStart = -1;
    private int itemDepth = -1;

    /** 传入当前已累计的模型全文（可反复调用，内部游标只前进） */
    public List<ExtractedItem> poll(String text) {
        List<ExtractedItem> result = new ArrayList<>();
        if (text == null) {
            return result;
        }

        // 处理上次因 chunk 末尾刚好停在字符串闭合引号后、尚未确认是否为 key 的情况
        if (pendingKeyCheck) {
            int next = peekNonWs(text, closedStringEnd);
            if (next < 0) {
                return result;
            }
            classifyClosedString(text, next);
            pendingKeyCheck = false;
        }

        while (scanPos < text.length()) {
            int idx = scanPos;
            char c = text.charAt(idx);
            scanPos++;

            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    inString = false;
                    closedStringEnd = idx + 1;
                    int next = peekNonWs(text, closedStringEnd);
                    if (next < 0) {
                        pendingKeyCheck = true;
                        return result;
                    }
                    classifyClosedString(text, next);
                }
                continue;
            }

            if (Character.isWhitespace(c)) {
                continue;
            }

            switch (c) {
                case '"' -> {
                    inString = true;
                    stringStart = idx;
                }
                case '{' -> {
                    stack.push('{');
                    if (activeArrayKey != null && stack.size() == targetArrayDepth + 1 && itemStart < 0) {
                        itemStart = idx;
                        itemDepth = stack.size();
                    }
                }
                case '[' -> {
                    stack.push('[');
                    if (stack.size() == 2 && activeArrayKey == null
                            && ("add".equals(lastRootKey) || "update".equals(lastRootKey))) {
                        targetArrayDepth = stack.size();
                        activeArrayKey = lastRootKey;
                        itemStart = -1;
                        itemDepth = -1;
                    }
                }
                case '}', ']' -> {
                    char expected = c == '}' ? '{' : '[';
                    if (c == '}' && itemStart >= 0 && stack.size() == itemDepth) {
                        String raw = text.substring(itemStart, idx + 1);
                        result.add(new ExtractedItem(activeArrayKey, raw));
                        itemStart = -1;
                        itemDepth = -1;
                    }
                    if (!stack.isEmpty() && stack.peek() == expected) {
                        stack.pop();
                    }
                    if (targetArrayDepth > 0 && stack.size() < targetArrayDepth) {
                        activeArrayKey = null;
                        targetArrayDepth = -1;
                        itemStart = -1;
                        itemDepth = -1;
                    }
                }
                default -> {
                    // 其它标量符号忽略，只关心结构与根数组 key
                }
            }
        }
        return result;
    }

    private int scanPos = 0;

    private void classifyClosedString(String text, int nextCharIndex) {
        if (nextCharIndex >= text.length() || text.charAt(nextCharIndex) != ':') {
            return;
        }
        if (stack.size() == 1 && stack.peek() == '{') {
            String token = text.substring(stringStart, closedStringEnd);
            try {
                lastRootKey = JSON.parseObject("{" + token + ":1}").keySet().iterator().next();
            } catch (Exception e) {
                lastRootKey = token.substring(1, token.length() - 1);
            }
        }
    }

    private int peekNonWs(String text, int from) {
        for (int i = from; i < text.length(); i++) {
            if (!Character.isWhitespace(text.charAt(i))) {
                return i;
            }
        }
        return -1;
    }
}
