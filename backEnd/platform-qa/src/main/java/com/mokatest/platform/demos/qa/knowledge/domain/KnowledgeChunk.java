package com.mokatest.platform.demos.qa.knowledge.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 知识库文档切片。
 */
@TableName("knowledge_chunk")
@Data
public class KnowledgeChunk {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long docId;

    private Integer projectId;

    private Integer chunkIndex;

    private String chunkText;

    private Integer tokenCount;

    private String embeddingModel;
}
