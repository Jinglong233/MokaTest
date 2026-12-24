package com.mokatest.platform.demos.qa.common;

import java.util.ArrayList;
import java.util.List;

/**
 * 富文本处理：转纯文本、按段落切分、匹配归一化，供知识检索、快照组装和模型输入共用。
 */
public final class RichText {

    private RichText() {
    }

    /** 富文本转单行纯文本：去标签与常见实体，空白压成一个空格 */
    public static String plainText(String html) {
        return rawText(html).replace('\u3000', ' ').replaceAll("\\s+", " ").trim();
    }

    /** 富文本按段落切分：块级标签与换行视为段落边界，返回非空段落 */
    public static List<String> paragraphs(String html) {
        List<String> paragraphs = new ArrayList<>();
        for (String line : rawText(html).split("\n")) {
            String trimmed = line.replace('\u3000', ' ').replaceAll("\\s+", " ").trim();
            if (!trimmed.isEmpty()) {
                paragraphs.add(trimmed);
            }
        }
        return paragraphs;
    }

    /** 原文摘录比对用的归一化：两侧都去掉全部空白，不动标点，容忍换行与空格差异 */
    public static String normalizeForMatch(String text) {
        return plainText(text).replaceAll("\\s+", "");
    }

    /** 去掉模型给摘录加的成对引号或书名号 */
    public static String stripQuoteWrappers(String text) {
        if (text == null) {
            return "";
        }
        String value = text.trim();
        boolean stripped = true;
        while (stripped && value.length() >= 2) {
            stripped = false;
            for (String[] pair : new String[][]{{"《", "》"}, {"“", "”"}, {"\"", "\""},
                    {"‘", "’"}, {"'", "'"}, {"「", "」"}, {"【", "】"}}) {
                if (value.startsWith(pair[0]) && value.endsWith(pair[1])) {
                    value = value.substring(pair[0].length(), value.length() - pair[1].length()).trim();
                    stripped = true;
                    break;
                }
            }
        }
        return value;
    }

    private static String rawText(String html) {
        if (html == null) {
            return "";
        }
        return html
                .replaceAll("(?i)<img[^>]*>", "[图片]")
                .replaceAll("(?i)<br\\s*/?>", "\n")
                .replaceAll("(?i)</(p|li|h[1-6]|div|tr)>", "\n")
                .replaceAll("<[^>]+>", "")
                .replace("&nbsp;", " ")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&amp;", "&");
    }
}