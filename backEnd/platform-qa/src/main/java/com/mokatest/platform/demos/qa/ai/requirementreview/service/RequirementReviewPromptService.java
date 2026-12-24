package com.mokatest.platform.demos.qa.ai.requirementreview.service;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.mokatest.platform.demos.qa.ai.requirementreview.dto.RequirementReviewFinding;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 需求评审固定任务的提示词加载、输入组装和模型输出解析。
 */
@Component
public class RequirementReviewPromptService {

    private static final Set<String> SEVERITIES = Set.of("BLOCKER", "MAJOR", "MINOR");
    private static final Set<String> SUGGESTION_TYPES = Set.of("REWRITE", "CONFIRM");

    private static final String REVIEW_PROMPT = loadResource("prompts/requirement-review/review.md");

    public String systemPrompt() {
        return REVIEW_PROMPT;
    }

    public String buildInput(Map<String, Object> snapshot, List<RequirementReviewFinding> previousFindings) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("需求快照", snapshot);
        if (previousFindings != null && !previousFindings.isEmpty()) {
            List<Map<String, Object>> previous = new ArrayList<>();
            for (RequirementReviewFinding finding : previousFindings) {
                if (finding == null) {
                    continue;
                }
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("findingId", finding.getFindingId());
                item.put("category", finding.getCategory());
                item.put("severity", finding.getSeverity());
                item.put("field", finding.getField());
                item.put("quote", finding.getQuote());
                item.put("description", finding.getDescription());
                item.put("status", finding.getStatus());
                previous.add(item);
            }
            payload.put("上一轮问题", previous);
        }
        return JSON.toJSONString(payload);
    }

    /**
     * 解析评审输出；格式不合法时抛 IllegalArgumentException，由调用方决定重试或置为失败。
     */
    public List<RequirementReviewFinding> parseFindings(String raw, List<RequirementReviewFinding> previousFindings) {
        try {
            return doParseFindings(raw, previousFindings);
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("模型输出格式不正确");
        }
    }

    private List<RequirementReviewFinding> doParseFindings(String raw, List<RequirementReviewFinding> previousFindings) {
        JSONObject root = parseJsonObject(raw);
        JSONArray array = root.getJSONArray("findings");
        if (array == null) {
            throw new IllegalArgumentException("模型输出缺少 findings");
        }
        Set<String> previousIds = new LinkedHashSet<>();
        if (previousFindings != null) {
            for (RequirementReviewFinding previous : previousFindings) {
                if (previous != null && StringUtils.hasText(previous.getFindingId())) {
                    previousIds.add(previous.getFindingId());
                }
            }
        }
        List<RequirementReviewFinding> findings = new ArrayList<>();
        for (int i = 0; i < array.size(); i++) {
            JSONObject item = array.getJSONObject(i);
            if (item == null) {
                continue;
            }
            String description = trimToNull(item.getString("description"));
            if (description == null) {
                throw new IllegalArgumentException("问题描述不能为空");
            }
            RequirementReviewFinding finding = new RequirementReviewFinding();
            finding.setFindingId(newId("rf_"));
            String category = trimToNull(item.getString("category"));
            finding.setCategory(category == null ? "其他" : category);
            finding.setSeverity(normalizeSeverity(item.getString("severity")));
            finding.setField(normalizeField(item.getString("field")));
            String quote = item.getString("quote");
            finding.setQuote(quote == null ? "" : quote.trim());
            finding.setDescription(description);
            String risk = item.getString("risk");
            finding.setRisk(risk == null ? "" : risk.trim());
            String suggestedText = trimToNull(item.getString("suggestedText"));
            String question = trimToNull(item.getString("question"));
            String suggestionType = normalizeSuggestionType(item.getString("suggestionType"));
            if ("REWRITE".equals(suggestionType) && suggestedText == null) {
                suggestionType = "CONFIRM";
            }
            finding.setSuggestionType(suggestionType);
            finding.setSuggestedText(suggestedText);
            finding.setQuestion(question);
            finding.setSourceRefs(toStringList(item.getJSONArray("sourceRefs")));
            String previousFindingId = trimToNull(item.getString("previousFindingId"));
            finding.setPreviousFindingId(previousFindingId != null && previousIds.contains(previousFindingId)
                    ? previousFindingId : null);
            finding.setStatus("OPEN");
            finding.setConfirmAnswer(null);
            finding.setHandledUserId(null);
            finding.setHandledTime(null);
            findings.add(finding);
        }
        return findings;
    }

    private static JSONObject parseJsonObject(String raw) {
        if (!StringUtils.hasText(raw)) {
            throw new IllegalArgumentException("模型输出为空");
        }
        String text = stripCodeFence(raw.trim());
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw new IllegalArgumentException("模型输出不是合法 JSON");
        }
        try {
            JSONObject object = JSON.parseObject(text.substring(start, end + 1));
            if (object == null) {
                throw new IllegalArgumentException("模型输出不是合法 JSON");
            }
            return object;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("模型输出不是合法 JSON");
        }
    }

    private static String stripCodeFence(String text) {
        if (!text.startsWith("```")) {
            return text;
        }
        int firstNewline = text.indexOf('\n');
        if (firstNewline < 0) {
            return text;
        }
        String body = text.substring(firstNewline + 1);
        int endFence = body.lastIndexOf("```");
        return endFence >= 0 ? body.substring(0, endFence) : body;
    }

    private static String normalizeSeverity(String severity) {
        String value = trimToNull(severity);
        if (value == null) {
            return "MAJOR";
        }
        String upper = value.toUpperCase(Locale.ROOT);
        if ("阻断".equals(value)) {
            return "BLOCKER";
        }
        if ("重要".equals(value)) {
            return "MAJOR";
        }
        if ("提示".equals(value)) {
            return "MINOR";
        }
        return SEVERITIES.contains(upper) ? upper : "MAJOR";
    }

    private static String normalizeSuggestionType(String suggestionType) {
        String value = trimToNull(suggestionType);
        if (value == null) {
            return "CONFIRM";
        }
        String upper = value.toUpperCase(Locale.ROOT);
        return SUGGESTION_TYPES.contains(upper) ? upper : "CONFIRM";
    }

    private static String normalizeField(String field) {
        String value = trimToNull(field);
        if (value == null) {
            return "description";
        }
        String lower = value.toLowerCase(Locale.ROOT);
        if ("title".equals(lower) || "标题".equals(value) || "需求标题".equals(value)) {
            return "title";
        }
        return "description";
    }

    private static List<String> toStringList(JSONArray array) {
        List<String> values = new ArrayList<>();
        if (array == null) {
            return values;
        }
        Set<String> seen = new LinkedHashSet<>();
        for (int i = 0; i < array.size(); i++) {
            Object item = array.get(i);
            if (item == null) {
                continue;
            }
            String value = String.valueOf(item).trim();
            if (!value.isEmpty() && seen.add(value)) {
                values.add(value);
            }
        }
        return values;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String newId(String prefix) {
        return prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }

    private static String loadResource(String path) {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("加载需求评审提示词失败: " + path, e);
        }
    }
}
