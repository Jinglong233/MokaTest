package com.mokatest.platform.demos.qa.knowledge.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.mokatest.platform.demos.ai.config.ModelManager;
import com.mokatest.platform.demos.qa.knowledge.domain.KnowledgeChunk;
import com.mokatest.platform.demos.qa.knowledge.domain.KnowledgeDoc;
import com.mokatest.platform.demos.qa.knowledge.enums.KnowledgeDocTypeEnum;
import com.mokatest.platform.demos.qa.knowledge.enums.KnowledgeIndexStatusEnum;
import com.mokatest.platform.demos.qa.knowledge.mapper.KnowledgeChunkMapper;
import com.mokatest.platform.demos.qa.knowledge.mapper.KnowledgeDocMapper;
import com.pgvector.PGvector;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 知识库切片索引与向量检索。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeIndexService {

    private static final int CHUNK_SIZE = 800;
    private static final int CHUNK_OVERLAP = 100;
    private static final int DEFAULT_TOP_K = 5;
    private static final double MIN_SIMILARITY = 0.2;
    private static final int MAX_KEYWORD_TERMS = 32;

    private final KnowledgeDocMapper docMapper;
    private final KnowledgeChunkMapper chunkMapper;
    private final ModelManager modelManager;
    private final JdbcTemplate jdbcTemplate;

    /**
     * 异步重建文档切片与向量；向量模型不可用或调用失败时保留无向量切片，文档仍可关键词检索。
     */
    @Async
    public synchronized void indexDoc(Long docId, Integer projectId) {
        KnowledgeDoc doc = docMapper.selectOne(new QueryWrapper<KnowledgeDoc>()
                .eq("id", docId).eq("project_id", projectId));
        if (doc == null) {
            return;
        }
        updateStatus(docId, KnowledgeIndexStatusEnum.INDEXING, null);
        try {
            List<String> chunks = split(doc.getContent());
            String modelName = null;
            List<float[]> vectors = null;
            if (!chunks.isEmpty()) {
                try {
                    String resolvedName = modelManager.getEmbeddingModelName(projectId);
                    List<float[]> embedded = modelManager.getEmbeddingModel(projectId).embed(chunks);
                    if (embedded != null && embedded.size() == chunks.size()) {
                        modelName = resolvedName;
                        vectors = embedded;
                    } else {
                        log.warn("知识库向量数量与切片数不一致，降级关键词索引 docId={}", docId);
                    }
                } catch (Exception e) {
                    log.warn("知识库向量化不可用，降级关键词索引 docId={}: {}", docId, e.getMessage());
                }
            }
            deleteChunks(docId);
            if (!chunks.isEmpty()) {
                if (vectors != null) {
                    List<Object[]> args = new ArrayList<>(chunks.size());
                    for (int i = 0; i < chunks.size(); i++) {
                        String text = chunks.get(i);
                        args.add(new Object[]{docId, projectId, i, text, text.length(),
                                new PGvector(vectors.get(i)), modelName});
                    }
                    jdbcTemplate.batchUpdate(
                            "insert into knowledge_chunk (doc_id, project_id, chunk_index, chunk_text, token_count, embedding, embedding_model) "
                                    + "values (?, ?, ?, ?, ?, cast(? as vector), ?)", args);
                } else {
                    List<Object[]> args = new ArrayList<>(chunks.size());
                    for (int i = 0; i < chunks.size(); i++) {
                        String text = chunks.get(i);
                        args.add(new Object[]{docId, projectId, i, text, text.length()});
                    }
                    jdbcTemplate.batchUpdate(
                            "insert into knowledge_chunk (doc_id, project_id, chunk_index, chunk_text, token_count) "
                                    + "values (?, ?, ?, ?, ?)", args);
                }
            }
            if (docMapper.selectCount(new QueryWrapper<KnowledgeDoc>().eq("id", docId)) == 0) {
                deleteChunks(docId);
                return;
            }
            updateStatus(docId, KnowledgeIndexStatusEnum.READY, null);
        } catch (Exception e) {
            log.warn("知识库索引失败 docId={}: {}", docId, e.getMessage());
            deleteChunks(docId);
            String message = e.getMessage() == null ? "索引构建失败" : e.getMessage();
            updateStatus(docId, KnowledgeIndexStatusEnum.FAILED,
                    message.length() > 1000 ? message.substring(0, 1000) : message);
        }
    }

    /**
     * 在当前项目知识库内检索，向量不可用或检索失败时降级为关键词匹配，只命中已就绪文档且不跨项目。
     */
    public List<Map<String, Object>> search(Integer projectId, String query, int topK) {
        if (projectId == null || !StringUtils.hasText(query)) {
            return List.of();
        }
        int limit = topK <= 0 ? DEFAULT_TOP_K : Math.min(topK, 10);
        String trimmed = query.trim();
        String modelName = null;
        float[] queryVector = null;
        try {
            modelName = modelManager.getEmbeddingModelName(projectId);
            float[] embedded = modelManager.getEmbeddingModel(projectId).embed(trimmed);
            if (embedded != null && embedded.length > 0) {
                queryVector = embedded;
            }
        } catch (Exception e) {
            log.warn("知识库向量检索不可用，降级关键词检索 projectId={}: {}", projectId, e.getMessage());
        }
        List<Map<String, Object>> hits = queryVector == null
                ? keywordSearch(projectId, trimmed, limit)
                : vectorSearch(projectId, queryVector, modelName, limit);
        if (queryVector != null && hits.isEmpty()) {
            hits = keywordSearch(projectId, trimmed, limit);
        }
        incrementCiteCount(hits);
        return hits;
    }

    private List<Map<String, Object>> vectorSearch(Integer projectId, float[] queryVector, String modelName, int limit) {
        String sql = "select kc.id as chunk_id, kc.doc_id, kd.title, kd.doc_type, kc.chunk_index, kc.chunk_text, "
                + "kc.embedding <=> cast(? as vector) as distance "
                + "from knowledge_chunk kc "
                + "join knowledge_doc kd on kd.id = kc.doc_id and kd.project_id = kc.project_id "
                + "where kc.project_id = ? and kd.is_deleted = 0 and kd.index_status = ? "
                + "and kc.embedding is not null and kc.embedding_model = ? "
                + "order by distance limit ?";
        List<Map<String, Object>> hits = jdbcTemplate.query(sql, ps -> {
            ps.setObject(1, new PGvector(queryVector));
            ps.setInt(2, projectId);
            ps.setInt(3, KnowledgeIndexStatusEnum.READY.getCode());
            ps.setString(4, modelName);
            ps.setInt(5, limit);
        }, (rs, rowNum) -> {
            double similarity = 1 - rs.getDouble("distance");
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("chunkId", rs.getLong("chunk_id"));
            row.put("docId", rs.getLong("doc_id"));
            row.put("title", rs.getString("title"));
            row.put("docType", docTypeLabel(rs.getInt("doc_type")));
            row.put("chunkIndex", rs.getInt("chunk_index"));
            row.put("chunkText", rs.getString("chunk_text"));
            row.put("similarity", Math.round(similarity * 10000.0) / 10000.0);
            return row;
        });
        if (hits == null) {
            return List.of();
        }
        return hits.stream()
                .filter(hit -> ((Double) hit.get("similarity")) >= MIN_SIMILARITY)
                .toList();
    }

    private List<Map<String, Object>> keywordSearch(Integer projectId, String query, int limit) {
        List<String> terms = keywordTerms(query);
        if (terms.isEmpty()) {
            return List.of();
        }
        StringBuilder score = new StringBuilder();
        List<String> patterns = new ArrayList<>(terms.size() * 2);
        for (int i = 0; i < terms.size(); i++) {
            if (i > 0) {
                score.append(" + ");
            }
            score.append("(case when lower(kc.chunk_text) like ? or lower(kd.title) like ? then 1 else 0 end)");
            String pattern = "%" + terms.get(i) + "%";
            patterns.add(pattern);
            patterns.add(pattern);
        }
        String sql = "select * from ("
                + "select kc.id as chunk_id, kc.doc_id, kd.title, kd.doc_type, kc.chunk_index, kc.chunk_text, "
                + "(" + score + ") as kw_score "
                + "from knowledge_chunk kc "
                + "join knowledge_doc kd on kd.id = kc.doc_id and kd.project_id = kc.project_id "
                + "where kc.project_id = ? and kd.is_deleted = 0 and kd.index_status = ?"
                + ") t where kw_score > 0 "
                + "order by kw_score desc, doc_id, chunk_index limit ?";
        List<Map<String, Object>> hits = jdbcTemplate.query(sql, ps -> {
            int index = 1;
            for (String pattern : patterns) {
                ps.setString(index++, pattern);
            }
            ps.setInt(index++, projectId);
            ps.setInt(index++, KnowledgeIndexStatusEnum.READY.getCode());
            ps.setInt(index, limit);
        }, (rs, rowNum) -> {
            double similarity = rs.getInt("kw_score") / (double) terms.size();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("chunkId", rs.getLong("chunk_id"));
            row.put("docId", rs.getLong("doc_id"));
            row.put("title", rs.getString("title"));
            row.put("docType", docTypeLabel(rs.getInt("doc_type")));
            row.put("chunkIndex", rs.getInt("chunk_index"));
            row.put("chunkText", rs.getString("chunk_text"));
            row.put("similarity", Math.round(similarity * 10000.0) / 10000.0);
            return row;
        });
        return hits == null ? List.of() : hits;
    }

    private void incrementCiteCount(List<Map<String, Object>> hits) {
        if (hits.isEmpty()) {
            return;
        }
        List<Long> docIds = hits.stream()
                .map(hit -> (Long) hit.get("docId"))
                .distinct()
                .toList();
        docMapper.update(null, new UpdateWrapper<KnowledgeDoc>()
                .in("id", docIds)
                .setSql("cite_count = cite_count + 1"));
    }

    /** 中文按相邻两字切词、英文和数字按连续串切词，用于关键词降级检索 */
    static List<String> keywordTerms(String query) {
        if (!StringUtils.hasText(query)) {
            return List.of();
        }
        Set<String> terms = new LinkedHashSet<>();
        StringBuilder han = new StringBuilder();
        StringBuilder word = new StringBuilder();
        String text = query.trim().toLowerCase(Locale.ROOT);
        int i = 0;
        while (i < text.length()) {
            int codePoint = text.codePointAt(i);
            i += Character.charCount(codePoint);
            if (Character.UnicodeScript.of(codePoint) == Character.UnicodeScript.HAN) {
                flushWord(word, terms);
                han.appendCodePoint(codePoint);
            } else if (Character.isLetterOrDigit(codePoint)) {
                flushHan(han, terms);
                word.appendCodePoint(codePoint);
            } else {
                flushWord(word, terms);
                flushHan(han, terms);
            }
        }
        flushWord(word, terms);
        flushHan(han, terms);
        return terms.size() > MAX_KEYWORD_TERMS
                ? new ArrayList<>(terms).subList(0, MAX_KEYWORD_TERMS)
                : new ArrayList<>(terms);
    }

    private static void flushHan(StringBuilder han, Set<String> terms) {
        if (han.length() == 0) {
            return;
        }
        if (han.length() == 1) {
            terms.add(han.toString());
        } else {
            for (int i = 0; i + 1 < han.length(); i++) {
                terms.add(han.substring(i, i + 2));
            }
        }
        han.setLength(0);
    }

    private static void flushWord(StringBuilder word, Set<String> terms) {
        if (word.length() >= 2) {
            terms.add(word.toString());
        }
        word.setLength(0);
    }

    /** 按固定长度与重叠字符切分文本 */
    static List<String> split(String content) {
        List<String> chunks = new ArrayList<>();
        if (!StringUtils.hasText(content)) {
            return chunks;
        }
        String text = content.replace("\r\n", "\n").trim();
        int step = CHUNK_SIZE - CHUNK_OVERLAP;
        for (int start = 0; start < text.length(); start += step) {
            int end = Math.min(start + CHUNK_SIZE, text.length());
            String part = text.substring(start, end).trim();
            if (!part.isEmpty()) {
                chunks.add(part);
            }
            if (end == text.length()) {
                break;
            }
        }
        return chunks;
    }

    private void updateStatus(Long docId, KnowledgeIndexStatusEnum status, String error) {
        docMapper.update(null, new UpdateWrapper<KnowledgeDoc>()
                .eq("id", docId)
                .set("index_status", status.getCode())
                .set("index_error", error));
    }

    private void deleteChunks(Long docId) {
        chunkMapper.delete(new QueryWrapper<KnowledgeChunk>().eq("doc_id", docId));
    }

    private static String docTypeLabel(Integer code) {
        KnowledgeDocTypeEnum type = KnowledgeDocTypeEnum.fromCode(code);
        return type == null ? null : type.getLabel();
    }
}
