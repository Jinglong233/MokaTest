package com.mokatest.platform.demos.qa.knowledge.service;

import com.mokatest.platform.demos.qa.common.RichText;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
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
    private static final int MERGED_TOP_K = 8;
    private static final int TARGET_QUERY_COUNT = 8;
    private static final int MIN_SEGMENT_LENGTH = 300;
    private static final int MAX_SEGMENT_LENGTH = 800;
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
     * 按需求检索知识库：标题一路加正文分段多路查询，命中按片段合并去重。
     * 单路失败跳过，不阻塞其他查询；全部失败或无命中返回空列表。
     *
     * @param projectId 当前项目ID
     * @param title 需求标题
     * @param description 需求正文，可为富文本
     * @return 合并后的命中片段列表，相似度倒序
     */
    public List<Map<String, Object>> retrieveForRequirement(Integer projectId, String title, String description) {
        if (projectId == null) {
            return List.of();
        }
        List<String> queries = buildRequirementQueries(title, description);
        if (queries.isEmpty()) {
            return List.of();
        }
        Map<Object, Map<String, Object>> merged = new LinkedHashMap<>();
        for (String query : queries) {
            try {
                List<Map<String, Object>> hits = search(projectId, query, TASK_TOP_K);
                for (Map<String, Object> hit : hits) {
                    if (hit == null) {
                        continue;
                    }
                    Object key = hit.get("chunkId");
                    if (key == null) {
                        key = hit.get("docId") + "#" + hit.get("chunkIndex");
                    }
                    Map<String, Object> existing = merged.get(key);
                    if (existing == null || similarity(hit) > similarity(existing)) {
                        merged.put(key, hit);
                    }
                }
            } catch (Exception e) {
                log.warn("需求知识检索单路失败 projectId={} query={}: {}",
                        projectId, abbreviate(query), e.getMessage());
            }
        }
        return merged.values().stream()
                .sorted((a, b) -> Double.compare(similarity(b), similarity(a)))
                .limit(MERGED_TOP_K)
                .toList();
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

    /** 富文本转纯文本，去掉标签与常见实体，保留换行转空格后的可检索文本 */
    static String plainText(String html) {
        return RichText.plainText(html);
    }

    /** 需求检索的多路查询：标题一路，正文按段落合成至目标长度后逐段一路 */
    static List<String> buildRequirementQueries(String title, String description) {
        String cleanTitle = title == null ? "" : title.trim();
        List<String> queries = new ArrayList<>();
        if (!cleanTitle.isEmpty()) {
            queries.add(cleanTitle);
        }
        List<String> paragraphs = RichText.paragraphs(description);
        if (paragraphs.isEmpty()) {
            return queries;
        }
        for (String segment : segment(paragraphs)) {
            queries.add(cleanTitle.isEmpty() ? segment : cleanTitle + " " + segment);
        }
        return queries;
    }

    private static List<String> segment(List<String> paragraphs) {
        int total = 0;
        for (String paragraph : paragraphs) {
            total += paragraph.length();
        }
        int target = Math.max(MIN_SEGMENT_LENGTH,
                Math.min(MAX_SEGMENT_LENGTH, (int) Math.ceil(total / (double) TARGET_QUERY_COUNT)));
        List<String> segments = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String paragraph : paragraphs) {
            String remaining = paragraph;
            while (remaining.length() > target) {
                if (current.length() > 0) {
                    segments.add(current.toString());
                    current.setLength(0);
                }
                segments.add(remaining.substring(0, target));
                remaining = remaining.substring(target).trim();
            }
            if (remaining.isEmpty()) {
                continue;
            }
            if (current.length() > 0 && current.length() + 1 + remaining.length() > target) {
                segments.add(current.toString());
                current.setLength(0);
            }
            if (current.length() > 0) {
                current.append(' ');
            }
            current.append(remaining);
        }
        if (current.length() > 0) {
            segments.add(current.toString());
        }
        return segments;
    }

    private static double similarity(Map<String, Object> hit) {
        Object value = hit.get("similarity");
        return value instanceof Number number ? number.doubleValue() : 0D;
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

    private static String abbreviate(String query) {
        return query.length() <= 30 ? query : query.substring(0, 30) + "...";
    }
}