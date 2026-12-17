package com.mokatest.platform.demos.qa.ai.common;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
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
import java.util.Map;
import java.util.Objects;

/**
 * 需求 AI 任务（用例生成、需求评审）共用的上下文快照构造与需求指纹计算。
 */
@Component
@RequiredArgsConstructor
public class RequirementContextSnapshotService {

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
        List<Map<String, Object>> knowledge = knowledgeRetrievalService.retrieveForRequirement(
                projectId, requirement.getTitle(), requirement.getDescription());
        snapshot.put("knowledge", knowledge == null ? new ArrayList<>() : knowledge);
        snapshot.put("requirementFingerprint", fingerprint(requirement));
        snapshot.put("capturedAt", Instant.now().toString());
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
