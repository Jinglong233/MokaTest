package com.mokatest.platform.demos.qa.knowledge.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class KnowledgeRetrievalServiceTest {

    private KnowledgeIndexService knowledgeIndexService;
    private KnowledgeRetrievalService retrievalService;

    @BeforeEach
    void setUp() {
        knowledgeIndexService = mock(KnowledgeIndexService.class);
        retrievalService = new KnowledgeRetrievalService(knowledgeIndexService);
    }

    @Test
    void plainTextStripsHtmlTagsEntitiesAndCollapsesWhitespace() {
        assertThat(KnowledgeRetrievalService.plainText(
                "<p>支持身份证&nbsp;<b>OCR</b>识别</p><p>校验 &lt;规则&gt; &amp; 提示<img src=\"a.png\"></p>"))
                .isEqualTo("支持身份证 OCR识别 校验 <规则> & 提示[图片]");
    }

    @Test
    void buildRequirementQueriesAddsTitleAndSegmentQueries() {
        List<String> queries = KnowledgeRetrievalService.buildRequirementQueries(
                "支付需求", "<p>支持身份证识别</p>");

        assertThat(queries).containsExactly("支付需求", "支付需求 支持身份证识别");
    }

    @Test
    void buildRequirementQueriesKeepsWholeTextWithoutDroppingCharacters() {
        String paragraph = "规".repeat(400);
        String description = "<p>" + paragraph + "</p><p>" + paragraph + "</p><p>" + paragraph + "</p>";
        String allText = "规".repeat(1200);

        List<String> queries = KnowledgeRetrievalService.buildRequirementQueries("需求", description);

        assertThat(queries.size()).isGreaterThan(2);
        StringBuilder covered = new StringBuilder();
        for (int i = 1; i < queries.size(); i++) {
            covered.append(queries.get(i).substring("需求 ".length()));
        }
        assertThat(covered.toString().replace(" ", "")).isEqualTo(allText);
    }

    @Test
    void retrieveForRequirementMergesQueriesAndKeepsMaxSimilarity() {
        Map<String, Object> first = hit(2L, 0.3D);
        Map<String, Object> second = hit(3L, 0.6D);
        when(knowledgeIndexService.search(7, "支付需求", 5)).thenReturn(List.of(first));
        when(knowledgeIndexService.search(7, "支付需求 支持身份证识别", 5)).thenReturn(List.of(second, first));

        List<Map<String, Object>> hits =
                retrievalService.retrieveForRequirement(7, "支付需求", "<p>支持身份证识别</p>");

        assertThat(hits).hasSize(2);
        assertThat(hits.get(0).get("chunkId")).isEqualTo(3L);
        assertThat(hits.get(1).get("similarity")).isEqualTo(0.3D);
        verify(knowledgeIndexService).search(7, "支付需求", 5);
        verify(knowledgeIndexService).search(7, "支付需求 支持身份证识别", 5);
    }

    @Test
    void retrieveForRequirementSkipsFailedQueryAndKeepsOthers() {
        Map<String, Object> hit = hit(2L, 0.4D);
        when(knowledgeIndexService.search(7, "支付需求", 5)).thenThrow(new RuntimeException("超时"));
        when(knowledgeIndexService.search(7, "支付需求 支持身份证识别", 5)).thenReturn(List.of(hit));

        List<Map<String, Object>> hits =
                retrievalService.retrieveForRequirement(7, "支付需求", "<p>支持身份证识别</p>");

        assertThat(hits).containsExactly(hit);
    }

    @Test
    void retrieveForApiBuildsQueryFromNameMethodAndPath() {
        when(knowledgeIndexService.search(7, "登录接口 POST /api/login", 5)).thenReturn(List.of());

        assertThat(retrievalService.retrieveForApi(7, "登录接口", "POST", "/api/login")).isEmpty();
        verify(knowledgeIndexService).search(7, "登录接口 POST /api/login", 5);
    }

    @Test
    void retrieveSkipsBlankQueryAndProject() {
        assertThat(retrievalService.retrieveForRequirement(null, "支付需求", "正文")).isEmpty();
        assertThat(retrievalService.retrieveForRequirement(7, " ", null)).isEmpty();
        assertThat(retrievalService.retrieveForApi(7, null, null, " ")).isEmpty();
        verifyNoInteractions(knowledgeIndexService);
    }

    @Test
    void retrieveReturnsEmptyWhenAllQueriesFail() {
        when(knowledgeIndexService.search(anyInt(), anyString(), anyInt()))
                .thenThrow(new RuntimeException("数据库不可用"));

        assertThat(retrievalService.retrieveForRequirement(7, "支付需求", "正文")).isEmpty();
        verify(knowledgeIndexService, org.mockito.Mockito.atLeastOnce()).search(eq(7), anyString(), eq(5));
    }

    private static Map<String, Object> hit(Long chunkId, double similarity) {
        return Map.of("chunkId", chunkId, "docId", 2L, "title", "业务规则",
                "chunkIndex", 0, "chunkText", "规则内容", "similarity", similarity);
    }
}