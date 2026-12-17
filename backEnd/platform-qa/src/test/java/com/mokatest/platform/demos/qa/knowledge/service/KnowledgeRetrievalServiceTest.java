package com.mokatest.platform.demos.qa.knowledge.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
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
    void retrieveForRequirementBuildsQueryFromTitleAndDescription() {
        Map<String, Object> hit = Map.of("docId", 2L, "title", "业务规则");
        when(knowledgeIndexService.search(7, "支付需求 支持身份证识别", 5)).thenReturn(List.of(hit));

        List<Map<String, Object>> hits =
                retrievalService.retrieveForRequirement(7, "支付需求", "<p>支持身份证识别</p>");

        assertThat(hits).containsExactly(hit);
        verify(knowledgeIndexService).search(7, "支付需求 支持身份证识别", 5);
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
    void retrieveTruncatesLongQuery() {
        when(knowledgeIndexService.search(7, "a".repeat(800), 5)).thenReturn(List.of());

        assertThat(retrievalService.retrieveForRequirement(7, "a".repeat(900), null)).isEmpty();
        verify(knowledgeIndexService).search(7, "a".repeat(800), 5);
    }

    @Test
    void retrieveSwallowsSearchFailure() {
        when(knowledgeIndexService.search(anyInt(), anyString(), anyInt()))
                .thenThrow(new RuntimeException("数据库不可用"));

        assertThat(retrievalService.retrieveForRequirement(7, "支付需求", "正文")).isEmpty();
    }
}
