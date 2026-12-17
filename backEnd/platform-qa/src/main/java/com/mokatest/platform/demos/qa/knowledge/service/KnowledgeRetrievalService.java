package com.mokatest.platform.demos.qa.knowledge.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;

/**
 * 知识库检索封装：为固定任务组装检索问题，并统一处理空问题、无结果与检索异常。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeRetrievalService {

    private static final int TASK_TOP_K = 5;
    private static final int TASK_QUERY_MAX_LENGTH = 800;

    private final KnowledgeIndexService knowledgeIndexService;

    /**
     * 原样检索当前项目知识库，供模型主动检索工具使用，异常由调用方处理。
     *
     * @param projectId 当前项目ID
     * @param query 检索问题或关键词
     * @param topK 返回条数上限
     * @return 命中片段列表
     */
    public List<Map<String, Object>> search(Integer projectId, String query, int topK) {
        if (projectId == null || !StringUtils.hasText(query)) {
            return List.of();
        }
        List<Map<String, Object>> hits = knowledgeIndexService.search(projectId, query.trim(), topK);
        return hits == null ? List.of() : hits;
    }

    /**
     * 按需求标题与正文预检索知识库；无命中或检索异常时返回空列表，不阻塞主流程。
     *
     * @param projectId 当前项目ID
     * @param title 需求标题
     * @param description 需求正文，可为富文本
     * @return 命中片段列表
     */
    public List<Map<String, Object>> retrieveForRequirement(Integer projectId, String title, String description) {
        String query = joinQuery(title, plainText(description));
        return retrieveSafely(projectId, query);
    }

    /**
     * 按接口名称、请求方法与路径预检索知识库；无命中或检索异常时返回空列表，不阻塞主流程。
     *
     * @param projectId 当前项目ID
     * @param apiName 接口名称
     * @param method 请求方法
     * @param path 请求路径
     * @return 命中片段列表
     */
    public List<Map<String, Object>> retrieveForApi(Integer projectId, String apiName, String method, String path) {
        String query = joinQuery(apiName, method, path);
        return retrieveSafely(projectId, query);
    }

    private List<Map<String, Object>> retrieveSafely(Integer projectId, String query) {
        if (projectId == null || !StringUtils.hasText(query)) {
            return List.of();
        }
        try {
            return search(projectId, query, TASK_TOP_K);
        } catch (Exception e) {
            log.warn("固定任务知识库预检索失败 projectId={}: {}", projectId, e.getMessage());
            return List.of();
        }
    }

    /** 富文本转纯文本，去掉标签与常见实体，保留换行转空格后的可检索文本 */
    static String plainText(String html) {
        if (!StringUtils.hasText(html)) {
            return "";
        }
        String text = html
                .replaceAll("(?i)<img[^>]*>", "[图片]")
                .replaceAll("(?i)<br\\s*/?>", "\n")
                .replaceAll("(?i)</(p|li|h[1-6]|div|tr)>", "\n")
                .replaceAll("<[^>]+>", "")
                .replace("&nbsp;", " ")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&amp;", "&");
        return text.replaceAll("\\s+", " ").trim();
    }

    private static String joinQuery(String... parts) {
        StringBuilder query = new StringBuilder();
        if (parts != null) {
            for (String part : parts) {
                if (!StringUtils.hasText(part)) {
                    continue;
                }
                String normalized = part.replaceAll("\\s+", " ").trim();
                if (normalized.isEmpty()) {
                    continue;
                }
                if (query.length() > 0) {
                    query.append(' ');
                }
                query.append(normalized);
            }
        }
        if (query.length() <= TASK_QUERY_MAX_LENGTH) {
            return query.toString();
        }
        return query.substring(0, TASK_QUERY_MAX_LENGTH).trim();
    }
}
