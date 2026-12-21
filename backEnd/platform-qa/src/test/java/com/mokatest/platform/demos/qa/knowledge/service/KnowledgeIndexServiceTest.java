package com.mokatest.platform.demos.qa.knowledge.service;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.mokatest.platform.demos.ai.config.ModelManager;
import com.mokatest.platform.demos.qa.knowledge.domain.KnowledgeDoc;
import com.mokatest.platform.demos.qa.knowledge.enums.KnowledgeDocTypeEnum;
import com.mokatest.platform.demos.qa.knowledge.enums.KnowledgeIndexStatusEnum;
import com.mokatest.platform.demos.qa.knowledge.mapper.KnowledgeChunkMapper;
import com.mokatest.platform.demos.qa.knowledge.mapper.KnowledgeDocMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementSetter;
import org.springframework.jdbc.core.RowMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KnowledgeIndexServiceTest {

    @Test
    void docTypeMapsCodesAndReservesUnsupportedTypes() {
        assertThat(KnowledgeDocTypeEnum.fromCode(1)).isEqualTo(KnowledgeDocTypeEnum.MD);
        assertThat(KnowledgeDocTypeEnum.fromCode(2)).isEqualTo(KnowledgeDocTypeEnum.TXT);
        assertThat(KnowledgeDocTypeEnum.fromCode(3).isSupported()).isFalse();
        assertThat(KnowledgeDocTypeEnum.fromCode(4).isSupported()).isFalse();
        assertThat(KnowledgeDocTypeEnum.fromLabel("MD")).isEqualTo(KnowledgeDocTypeEnum.MD);
        assertThat(KnowledgeDocTypeEnum.fromFileName("说明.MARKDOWN")).isEqualTo(KnowledgeDocTypeEnum.MD);
        assertThat(KnowledgeDocTypeEnum.fromFileName("readme.txt")).isEqualTo(KnowledgeDocTypeEnum.TXT);
        assertThat(KnowledgeDocTypeEnum.fromFileName("manual.pdf")).isNull();
    }

    @Test
    void indexStatusMapsLabel() {
        assertThat(KnowledgeIndexStatusEnum.labelOf(1)).isEqualTo("PENDING");
        assertThat(KnowledgeIndexStatusEnum.labelOf(2)).isEqualTo("INDEXING");
        assertThat(KnowledgeIndexStatusEnum.labelOf(3)).isEqualTo("READY");
        assertThat(KnowledgeIndexStatusEnum.labelOf(4)).isEqualTo("FAILED");
    }

    @Test
    void splitChunksWithOverlap() {
        String content = "a".repeat(1000);

        List<String> chunks = KnowledgeIndexService.split(content);

        assertThat(chunks).hasSize(2);
        assertThat(chunks.get(0)).hasSize(800);
        assertThat(chunks.get(1)).hasSize(300);
    }

    @Test
    void splitSkipsBlankContent() {
        assertThat(KnowledgeIndexService.split(" \r\n ")).isEmpty();
    }

    @Test
    void keywordTermsSplitsChineseBigramsAndLatinWords() {
        assertThat(KnowledgeIndexService.keywordTerms("支付系统 API 回调"))
                .containsExactly("支付", "付系", "系统", "api", "回调");
        assertThat(KnowledgeIndexService.keywordTerms("！？...")).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void indexEmbedsChunksInBatches() {
        KnowledgeDocMapper docMapper = mock(KnowledgeDocMapper.class);
        KnowledgeChunkMapper chunkMapper = mock(KnowledgeChunkMapper.class);
        ModelManager modelManager = mock(ModelManager.class);
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        EmbeddingModel embeddingModel = mock(EmbeddingModel.class);
        KnowledgeDoc doc = new KnowledgeDoc();
        doc.setId(2L);
        doc.setContent("a".repeat(14_800));
        when(docMapper.selectOne(any())).thenReturn(doc);
        when(docMapper.selectCount(any())).thenReturn(1L);
        when(modelManager.getEmbeddingModelName(1)).thenReturn("test-model");
        when(modelManager.getEmbeddingModel(1)).thenReturn(embeddingModel);
        when(embeddingModel.embed(anyList())).thenAnswer(invocation -> {
            List<String> input = invocation.getArgument(0);
            List<float[]> vectors = new ArrayList<>();
            for (int i = 0; i < input.size(); i++) {
                vectors.add(new float[]{0.1f});
            }
            return vectors;
        });
        KnowledgeIndexService service = new KnowledgeIndexService(docMapper, chunkMapper, modelManager, jdbcTemplate);

        service.indexDoc(2L, 1);

        ArgumentCaptor<List<String>> batchCaptor = ArgumentCaptor.forClass(List.class);
        verify(embeddingModel, times(3)).embed(batchCaptor.capture());
        assertThat(batchCaptor.getAllValues()).extracting(List::size).containsExactly(10, 10, 1);
        ArgumentCaptor<List<Object[]>> argsCaptor = ArgumentCaptor.forClass(List.class);
        verify(jdbcTemplate).batchUpdate(anyString(), argsCaptor.capture());
        assertThat(argsCaptor.getValue()).hasSize(21);
        assertThat(argsCaptor.getValue().get(0)[6]).isEqualTo("test-model");
    }

    @Test
    void indexFallsBackToKeywordChunksWhenEmbeddingUnavailable() {
        KnowledgeDocMapper docMapper = mock(KnowledgeDocMapper.class);
        KnowledgeChunkMapper chunkMapper = mock(KnowledgeChunkMapper.class);
        ModelManager modelManager = mock(ModelManager.class);
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        KnowledgeDoc doc = new KnowledgeDoc();
        doc.setId(1L);
        doc.setContent("支付回调规则");
        when(docMapper.selectOne(any())).thenReturn(doc);
        when(docMapper.selectCount(any())).thenReturn(1L);
        when(modelManager.getEmbeddingModelName(7)).thenThrow(new RuntimeException("401: Token is invalid."));
        KnowledgeIndexService service = new KnowledgeIndexService(docMapper, chunkMapper, modelManager, jdbcTemplate);

        service.indexDoc(1L, 7);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<List<Object[]>> argsCaptor = ArgumentCaptor.forClass(List.class);
        verify(jdbcTemplate).batchUpdate(sqlCaptor.capture(), argsCaptor.capture());
        assertThat(sqlCaptor.getValue()).doesNotContain("embedding,");
        assertThat(argsCaptor.getValue()).hasSize(1);
        assertThat(argsCaptor.getValue().get(0)[3]).isEqualTo("支付回调规则");
        verify(modelManager, never()).getEmbeddingModel(7);
        ArgumentCaptor<UpdateWrapper<KnowledgeDoc>> statusCaptor = ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(docMapper, times(2)).update(isNull(), statusCaptor.capture());
        assertThat(statusCaptor.getAllValues().get(1).getParamNameValuePairs().values())
                .anyMatch(value -> String.valueOf(value).contains("向量化失败，已降级关键词索引"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchFallsBackToKeywordQueryWhenEmbeddingUnavailable() {
        KnowledgeDocMapper docMapper = mock(KnowledgeDocMapper.class);
        KnowledgeChunkMapper chunkMapper = mock(KnowledgeChunkMapper.class);
        ModelManager modelManager = mock(ModelManager.class);
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        when(modelManager.getEmbeddingModelName(7)).thenThrow(new RuntimeException("401: Token is invalid."));
        Map<String, Object> hit = Map.of(
                "chunkId", 1L, "docId", 2L, "title", "支付说明",
                "chunkIndex", 0, "chunkText", "支付回调规则", "similarity", 0.5);
        when(jdbcTemplate.query(anyString(), any(PreparedStatementSetter.class),
                any(RowMapper.class))).thenReturn(List.of(hit));
        KnowledgeIndexService service = new KnowledgeIndexService(docMapper, chunkMapper, modelManager, jdbcTemplate);

        List<Map<String, Object>> hits = service.search(7, "支付回调", 5);

        assertThat(hits).hasSize(1);
        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).query(sqlCaptor.capture(), any(PreparedStatementSetter.class), any(RowMapper.class));
        assertThat(sqlCaptor.getValue()).contains("kw_score");
        verify(docMapper).update(isNull(), any(UpdateWrapper.class));
    }
}
