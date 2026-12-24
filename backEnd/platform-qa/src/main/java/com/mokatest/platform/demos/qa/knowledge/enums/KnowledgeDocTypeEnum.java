package com.mokatest.platform.demos.qa.knowledge.enums;

import java.util.Locale;

/**
 * 知识库文档类型：1=MD、2=TXT 已支持，3=PDF、4=DOCX 预留。
 */
public enum KnowledgeDocTypeEnum {

    MD(1, "MD", true),
    TXT(2, "TXT", true),
    PDF(3, "PDF", false),
    DOCX(4, "DOCX", false);

    private final int code;
    private final String label;
    private final boolean supported;

    KnowledgeDocTypeEnum(int code, String label, boolean supported) {
        this.code = code;
        this.label = label;
        this.supported = supported;
    }

    public int getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public boolean isSupported() {
        return supported;
    }

    public static KnowledgeDocTypeEnum fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (KnowledgeDocTypeEnum item : values()) {
            if (item.code == code) {
                return item;
            }
        }
        return null;
    }

    public static KnowledgeDocTypeEnum fromLabel(String label) {
        if (label == null) {
            return null;
        }
        String normalized = label.trim().toUpperCase(Locale.ROOT);
        for (KnowledgeDocTypeEnum item : values()) {
            if (item.label.equals(normalized)) {
                return item;
            }
        }
        return null;
    }

    public static KnowledgeDocTypeEnum fromFileName(String fileName) {
        String lower = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".md") || lower.endsWith(".markdown")) {
            return MD;
        }
        if (lower.endsWith(".txt")) {
            return TXT;
        }
        return null;
    }
}
