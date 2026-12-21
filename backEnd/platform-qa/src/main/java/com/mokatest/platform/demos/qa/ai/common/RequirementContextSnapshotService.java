package com.mokatest.platform.demos.qa.ai.common;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.mokatest.platform.demos.exception.BusinessException;
import com.mokatest.platform.demos.qa.common.KeywordTerms;
import com.mokatest.platform.demos.qa.common.RichText;
import com.mokatest.platform.demos.qa.domain.Requirement;
import com.mokatest.platform.demos.qa.knowledge.service.KnowledgeRetrievalService;
import com.mokatest.platform.demos.qa.mapper.RequirementMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * 需求 AI 任务（用例生成、需求评审）共用的上下文快照构造与需求指纹计算。
 */
@Component
@RequiredArgsConstructor
public class RequirementContextSnapshotService {

    private static final int MAX_REFERENCE_REQUIREMENTS = 5;
    private static final int MAX_SIBLING_CANDIDATES = 200;
    private static final int MAX_SNAPSHOT_CHARS = 50_000;

    private final RequirementMapper requirementMapper;
    private final KnowledgeRetrievalService knowledgeRetrievalService;

    public Map<String, Object> buildSnapshot(Integer projectId, Requirement requirement) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        Map<String, Object> reqMap = new LinkedHashMap<>();
        reqMap.put("id", requirement.getId());
        reqMap.put("reqCode", requirement.getReqCode());
        reqMap.put("title", requirement.getTitle());
        reqMap.put("description", requirement.getDescription());
        reqMap.put("priority", requirement.getPriority());
        reqMap.put("version", requirement.getVersion());
        snapshot.put("requirement", reqMap);

        List<Map<String, Object>> related = new ArrayList<>();
        Integer parentId = requirement.getParentId();
        if (parentId != null && parentId > 0 && !parentId.equals(requirement.getId())) {
            Requirement parent = requirementMapper.selectById(parentId);
            if (parent != null && Objects.equals(parent.getProjectId(), projectId)) {
                related.add(relatedRequirement(parent, "PARENT"));
            }
        }
        List<Requirement> children = requirementMapper.selectList(new QueryWrapper<Requirement>()
                .eq("project_id", projectId)
                .eq("parent_id", requirement.getId())
                .ne("id", requirement.getId())
                .orderByAsc("id")
                .last("LIMIT 10"));
        if (children != null) {
            for (Requirement child : children) {
                if (related.size() >= 10) {
                    break;
                }
                related.add(relatedRequirement(child, "CHILD"));
            }
        }
        snapshot.put("relatedRequirements", related);
        snapshot.put("referenceRequirements", referenceRequirements(projectId, requirement));
        List<Map<String, Object>> knowledge = knowledgeRetrievalService.retrieveForRequirement(
                projectId, requirement.getTitle(), requirement.getDescription());
        snapshot.put("knowledge", knowledge == null ? new ArrayList<>() : knowledge);
        snapshot.put("requirementFingerprint", fingerprint(requirement));
        snapshot.put("capturedAt", Instant.now().toString());
        checkSnapshotBudget(snapshot);
        return snapshot;
    }

    public boolean isRequirementChanged(Map<String, Object> snapshot, Integer projectId, Integer requirementId) {
        if (requirementId == null || snapshot == null) {
            return true;
        }
        Object saved = snapshot.get("requirementFingerprint");
        String savedFingerprint = saved == null ? null : String.valueOf(saved);
        Requirement current = requirementMapper.selectById(requirementId);
        if (current == null || !Objects.equals(current.getProjectId(), projectId)) {
            return true;
        }
        return !Objects.equals(savedFingerprint, fingerprint(current));
    }

    public String fingerprint(Requirement requirement) {
        String content = safe(requirement.getTitle()) + "\n" + safe(requirement.getDescription()) + "\n"
                + safe(requirement.getPriority());
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(content.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (Exception e) {
            throw new IllegalStateException("计算需求指纹失败", e);
        }
    }

    /** 兄弟需求作为参考材料：同项目同父，按与主需求的关键词重合度取前 5 条 */
    private List<Map<String, Object>> referenceRequirements(Integer projectId, Requirement requirement) {
        Integer parentId = requirement.getParentId();
        if (parentId == null || parentId <= 0) {
            return new ArrayList<>();
        }
        List<String> terms = KeywordTerms.of(safe(requirement.getTitle()) + " "
                + RichText.plainText(requirement.getDescription()));
        if (terms.isEmpty()) {
            return new ArrayList<>();
        }
        List<Requirement> candidates = requirementMapper.selectList(new QueryWrapper<Requirement>()
                .eq("project_id", projectId)
                .eq("parent_id", parentId)
                .ne("id", requirement.getId())
                .orderByAsc("id")
                .last("LIMIT " + MAX_SIBLING_CANDIDATES));
        if (candidates == null || candidates.isEmpty()) {
            return new ArrayList<>();
        }
        List<ScoredRequirement> scored = new ArrayList<>();
        for (Requirement candidate : candidates) {
            int score = keywordScore(candidate, terms);
            if (score > 0) {
                scored.add(new ScoredRequirement(candidate, score));
            }
        }
        scored.sort((a, b) -> {
            int byScore = Integer.compare(b.score(), a.score());
            return byScore != 0 ? byScore : Integer.compare(a.requirement().getId(), b.requirement().getId());
        });
        List<Map<String, Object>> result = new ArrayList<>();
        for (ScoredRequirement item : scored) {
            if (result.size() >= MAX_REFERENCE_REQUIREMENTS) {
                break;
            }
            result.add(relatedRequirement(item.requirement(), "SIBLING"));
        }
        return result;
    }

    private int keywordScore(Requirement candidate, List<String> terms) {
        String text = (safe(candidate.getTitle()) + " " + RichText.plainText(candidate.getDescription()))
                .toLowerCase(Locale.ROOT);
        int score = 0;
        for (String term : terms) {
            if (text.contains(term)) {
                score++;
            }
        }
        return score;
    }

    private void checkSnapshotBudget(Map<String, Object> snapshot) {
        int total = 0;
        if (snapshot.get("requirement") instanceof Map<?, ?> requirement) {
            total += textLength(requirement.get("title")) + textLength(requirement.get("description"));
        }
        total += listTextLength(snapshot.get("relatedRequirements"));
        total += listTextLength(snapshot.get("referenceRequirements"));
        if (snapshot.get("knowledge") instanceof List<?> knowledge) {
            for (Object item : knowledge) {
                if (item instanceof Map<?, ?> hit) {
                    total += textLength(hit.get("chunkText"));
                }
            }
        }
        if (total > MAX_SNAPSHOT_CHARS) {
            throw new BusinessException("需求及关联内容合计约 " + total + " 字，超过单次 AI 生成上限 "
                    + MAX_SNAPSHOT_CHARS + " 字符，请拆分需求或精简正文后重试");
        }
    }

    private static int listTextLength(Object value) {
        if (!(value instanceof List<?> list)) {
            return 0;
        }
        int total = 0;
        for (Object item : list) {
            if (item instanceof Map<?, ?> map) {
                total += textLength(map.get("title")) + textLength(map.get("description"));
            }
        }
        return total;
    }

    private static int textLength(Object value) {
        return value == null ? 0 : String.valueOf(value).length();
    }

    private record ScoredRequirement(Requirement requirement, int score) {
    }

    private Map<String, Object> relatedRequirement(Requirement requirement, String relation) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", requirement.getId());
        item.put("reqCode", requirement.getReqCode());
        item.put("title", requirement.getTitle());
        item.put("description", requirement.getDescription());
        item.put("priority", requirement.getPriority());
        item.put("version", requirement.getVersion());
        item.put("relation", relation);
        return item;
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
