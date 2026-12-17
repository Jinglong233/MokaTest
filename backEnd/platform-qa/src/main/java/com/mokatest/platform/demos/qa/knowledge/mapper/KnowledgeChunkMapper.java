package com.mokatest.platform.demos.qa.knowledge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mokatest.platform.demos.qa.knowledge.domain.KnowledgeChunk;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

@Mapper
public interface KnowledgeChunkMapper extends BaseMapper<KnowledgeChunk> {

    /** 切片预览：不读取 embedding 列，只返回是否已生成向量 */
    @Select("select id, chunk_index as \"chunkIndex\", chunk_text as \"chunkText\", "
            + "token_count as \"tokenCount\", (embedding is not null) as \"hasEmbedding\" "
            + "from knowledge_chunk where doc_id = #{docId} and project_id = #{projectId} "
            + "order by chunk_index")
    List<Map<String, Object>> selectViews(@Param("docId") Long docId, @Param("projectId") Integer projectId);
}
