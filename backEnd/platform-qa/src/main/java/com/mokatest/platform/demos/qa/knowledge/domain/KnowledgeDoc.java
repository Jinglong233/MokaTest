package com.mokatest.platform.demos.qa.knowledge.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.util.Date;

/**
 * 知识库文档（项目级）。
 */
@TableName("knowledge_doc")
@Data
public class KnowledgeDoc {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Integer projectId;

    private String title;

    /** 文档类型，见 KnowledgeDocTypeEnum */
    private Integer docType;

    private String content;

    /** 索引状态，见 KnowledgeIndexStatusEnum */
    private Integer indexStatus;

    private String indexError;

    private Integer citeCount;

    private Integer createUserId;

    private Integer updateUserId;

    private Date createTime;

    private Date updateTime;

    @TableLogic
    private Integer isDeleted;

    private Date deletedAt;
}
