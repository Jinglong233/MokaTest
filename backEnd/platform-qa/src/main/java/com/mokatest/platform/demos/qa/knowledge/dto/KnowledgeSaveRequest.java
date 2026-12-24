package com.mokatest.platform.demos.qa.knowledge.dto;

import lombok.Data;

/**
 * 知识库文档保存请求。
 */
@Data
public class KnowledgeSaveRequest {

    private Long id;

    private String title;

    private String docType;

    private String content;
}
