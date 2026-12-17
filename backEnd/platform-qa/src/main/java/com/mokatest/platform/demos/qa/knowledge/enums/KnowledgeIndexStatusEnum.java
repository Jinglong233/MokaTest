package com.mokatest.platform.demos.qa.knowledge.enums;

/**
 * 知识库文档索引状态：1=PENDING、2=INDEXING、3=READY、4=FAILED。
 */
public enum KnowledgeIndexStatusEnum {

    PENDING(1),
    INDEXING(2),
    READY(3),
    FAILED(4);

    private final int code;

    KnowledgeIndexStatusEnum(int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    public static KnowledgeIndexStatusEnum fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (KnowledgeIndexStatusEnum item : values()) {
            if (item.code == code) {
                return item;
            }
        }
        return null;
    }

    public static String labelOf(Integer code) {
        KnowledgeIndexStatusEnum item = fromCode(code);
        return item == null ? null : item.name();
    }
}
