package com.mokatest.platform.demos.qa.common;

import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 关键词降级检索的切词规则：中文按相邻两字、英文数字按连续串，最多保留前 32 个词。
 */
public final class KeywordTerms {

    private static final int MAX_TERMS = 32;

    private KeywordTerms() {
    }

    public static List<String> of(String query) {
        if (!StringUtils.hasText(query)) {
            return List.of();
        }
        Set<String> terms = new LinkedHashSet<>();
        StringBuilder han = new StringBuilder();
        StringBuilder word = new StringBuilder();
        String text = query.trim().toLowerCase(Locale.ROOT);
        int i = 0;
        while (i < text.length()) {
            int codePoint = text.codePointAt(i);
            i += Character.charCount(codePoint);
            if (Character.UnicodeScript.of(codePoint) == Character.UnicodeScript.HAN) {
                flushWord(word, terms);
                han.appendCodePoint(codePoint);
            } else if (Character.isLetterOrDigit(codePoint)) {
                flushHan(han, terms);
                word.appendCodePoint(codePoint);
            } else {
                flushWord(word, terms);
                flushHan(han, terms);
            }
        }
        flushWord(word, terms);
        flushHan(han, terms);
        return terms.size() > MAX_TERMS
                ? new ArrayList<>(terms).subList(0, MAX_TERMS)
                : new ArrayList<>(terms);
    }

    private static void flushHan(StringBuilder han, Set<String> terms) {
        if (han.length() == 0) {
            return;
        }
        if (han.length() == 1) {
            terms.add(han.toString());
        } else {
            for (int i = 0; i + 1 < han.length(); i++) {
                terms.add(han.substring(i, i + 2));
            }
        }
        han.setLength(0);
    }

    private static void flushWord(StringBuilder word, Set<String> terms) {
        if (word.length() >= 2) {
            terms.add(word.toString());
        }
        word.setLength(0);
    }
}