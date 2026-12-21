package com.mokatest.platform.demos.qa.ai.casegen.service;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.mokatest.platform.demos.qa.ai.casegen.dto.CaseGenCaseDraft;
import com.mokatest.platform.demos.qa.ai.casegen.dto.CaseGenTestPoint;
import com.mokatest.platform.demos.qa.common.RichText;
import com.mokatest.platform.demos.qa.domain.TestCase;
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
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 用例生成固定任务的提示词加载、输入组装和模型输出解析。
 */
@Component
public class AiCaseGenPromptService {

    private static final Set<String> PRIORITIES = Set.of("P0", "P1", "P2");
    private static final int MAX_STEPS = 50;
    private static final int MIN_QUOTE_LENGTH = 2;
    private static final int MAX_SOURCE_REFS = 5;
    private static final int MAX_CONSTRAINT_ERROR = 500;

    private static final String TEST_POINTS_PROMPT = loadResource("prompts/casegen/test-points.md");
    private static final String CASES_PROMPT = loadResource("prompts/casegen/cases.md");

    public String testPointsSystemPrompt() {
        return TEST_POINTS_PROMPT;
    }

    public String casesSystemPrompt() {
        return CASES_PROMPT;
    }

    public String buildTestPointsInput(Map<String, Object> snapshot, List<CaseGenTestPoint> currentPoints,
                                       String instruction, String constraintError) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("需求快照", promptSnapshot(snapshot));
        if (currentPoints != null && !currentPoints.isEmpty()) {
            payload.put("当前测试点", currentPoints);
        }
        if (StringUtils.hasText(instruction)) {
            payload.put("调整指令", instruction.trim());
        }
        if (StringUtils.hasText(constraintError)) {
            payload.put("上次校验错误", truncate(constraintError, MAX_CONSTRAINT_ERROR));
        }
        return JSON.toJSONString(payload);
    }

    public String buildCasesInput(Map<String, Object> snapshot, CaseGenTestPoint point,
                                  List<CaseGenCaseDraft> currentDrafts,
                                  List<Map<String, Object>> generatedCases,
                                  String instruction, String constraintError) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("需求快照", promptSnapshot(snapshot));
        payload.put("测试点", point);
        if (currentDrafts != null && !currentDrafts.isEmpty()) {
            List<Map<String, Object>> drafts = new ArrayList<>();
            for (CaseGenCaseDraft draft : currentDrafts) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("draftId", draft.getDraftId());
                item.put("caseName", draft.getCaseName());
                item.put("preCondition", draft.getPreCondition());
                item.put("testSteps", draft.getTestSteps());
                item.put("priority", draft.getPriority());
                item.put("caseType", draft.getCaseType());
                item.put("tags", draft.getTags());
                drafts.add(item);
            }
            payload.put("当前草稿", drafts);
        }
        if (generatedCases != null && !generatedCases.isEmpty()) {
            payload.put("已生成用例", generatedCases);
        }
        if (StringUtils.hasText(instruction)) {
            payload.put("调整指令", instruction.trim());
        }
        if (StringUtils.hasText(constraintError)) {
            payload.put("上次校验错误", truncate(constraintError, MAX_CONSTRAINT_ERROR));
        }
        return JSON.toJSONString(payload);
    }

    /**
     * 校验测试点的原文摘录并反查来源：摘录必须逐字出现在需求快照中，
     * 命中后按来源标题回填 sourceRefs；失败抛出 IllegalArgumentException 供回炉重试。
     */
    public void validateTestPoints(List<CaseGenTestPoint> points, Map<String, Object> snapshot) {
        List<SourceEntry> sources = buildSourceEntries(snapshot);
        for (CaseGenTestPoint point : points) {
            String title = point.getTitle() == null ? "" : point.getTitle();
            List<String> quotes = normalizeQuotes(point.getQuotes());
            if (quotes.isEmpty()) {
                throw new IllegalArgumentException("测试点「" + title + "」缺少原文摘录，必须逐字摘录需求或知识原文");
            }
            Set<String> refs = new LinkedHashSet<>();
            for (String quote : quotes) {
                String normalized = RichText.normalizeForMatch(quote);
                if (normalized.length() < MIN_QUOTE_LENGTH) {
                    throw new IllegalArgumentException("测试点「" + title + "」的原文摘录过短：「"
                            + truncate(quote, 30) + "」");
                }
                boolean matched = false;
                for (SourceEntry source : sources) {
                    if (source.text().contains(normalized)) {
                        matched = true;
                        refs.add(source.title());
                    }
                }
                if (!matched) {
                    throw new IllegalArgumentException("测试点「" + title + "」的原文摘录在需求与知识内容中不存在：「"
                            + truncate(quote, 60) + "」，只能逐字摘录快照中的原文");
                }
            }
            point.setQuotes(quotes);
            List<String> sourceRefs = new ArrayList<>();
            for (String ref : refs) {
                if (sourceRefs.size() >= MAX_SOURCE_REFS) {
                    break;
                }
                if (!sourceRefs.contains(ref)) {
                    sourceRefs.add(ref);
                }
            }
            point.setSourceRefs(sourceRefs);
        }
    }

    /** 模型输入用的快照副本：正文转纯文本，保证模型复制的内容与摘录校验同一口径 */
    static Map<String, Object> promptSnapshot(Map<String, Object> snapshot) {
        Map<String, Object> copy = new LinkedHashMap<>();
        if (snapshot == null) {
            return copy;
        }
        copy.putAll(snapshot);
        if (snapshot.get("requirement") instanceof Map<?, ?> requirement) {
            copy.put("requirement", plainDescription(requirement));
        }
        copy.put("relatedRequirements", plainDescriptions(snapshot.get("relatedRequirements")));
        copy.put("referenceRequirements", plainDescriptions(snapshot.get("referenceRequirements")));
        return copy;
    }

    private static List<Map<String, Object>> plainDescriptions(Object value) {
        List<Map<String, Object>> result = new ArrayList<>();
        if (value instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> map) {
                    result.add(plainDescription(map));
                }
            }
        }
        return result;
    }

    private static Map<String, Object> plainDescription(Map<?, ?> source) {
        Map<String, Object> copy = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : source.entrySet()) {
            copy.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        Object description = copy.get("description");
        if (description != null) {
            copy.put("description", RichText.plainText(String.valueOf(description)));
        }
        return copy;
    }

    private static List<String> normalizeQuotes(List<String> quotes) {
        List<String> result = new ArrayList<>();
        if (quotes == null) {
            return result;
        }
        for (String quote : quotes) {
            String value = RichText.stripQuoteWrappers(quote);
            if (!value.isEmpty()) {
                result.add(value);
            }
        }
        return result;
    }

    private static List<SourceEntry> buildSourceEntries(Map<String, Object> snapshot) {
        List<SourceEntry> sources = new ArrayList<>();
        if (snapshot == null) {
            return sources;
        }
        addSourceFromMap(sources, snapshot.get("requirement"));
        addSourceList(sources, snapshot.get("relatedRequirements"));
        addSourceList(sources, snapshot.get("referenceRequirements"));
        if (snapshot.get("knowledge") instanceof List<?> knowledge) {
            for (Object item : knowledge) {
                if (item instanceof Map<?, ?> map) {
                    addSource(sources, map.get("title"), map.get("chunkText"));
                }
            }
        }
        return sources;
    }

    private static void addSourceList(List<SourceEntry> sources, Object value) {
        if (value instanceof List<?> list) {
            for (Object item : list) {
                addSourceFromMap(sources, item);
            }
        }
    }

    private static void addSourceFromMap(List<SourceEntry> sources, Object value) {
        if (value instanceof Map<?, ?> map) {
            addSource(sources, map.get("title"), map.get("description"));
        }
    }

    private static void addSource(List<SourceEntry> sources, Object title, Object text) {
        String sourceTitle = title == null ? "" : String.valueOf(title);
        String plainText = RichText.normalizeForMatch(text == null ? null : String.valueOf(text));
        if (!plainText.isEmpty()) {
            sources.add(new SourceEntry(sourceTitle, plainText));
        }
        String plainTitle = RichText.normalizeForMatch(sourceTitle);
        if (!plainTitle.isEmpty()) {
            sources.add(new SourceEntry(sourceTitle, plainTitle));
        }
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max) + "…";
    }

    private record SourceEntry(String title, String text) {
    }

    /**
     * 解析测试点输出；格式不合法时抛 IllegalArgumentException，由调用方决定重试或保留旧草稿。
     */
    public List<CaseGenTestPoint> parseTestPoints(String raw) {
        try {
            return doParseTestPoints(raw);
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("模型输出格式不正确");
        }
    }

    private List<CaseGenTestPoint> doParseTestPoints(String raw) {
        JSONObject root = parseJsonObject(raw);
        JSONArray array = root.getJSONArray("testPoints");
        if (array == null) {
            throw new IllegalArgumentException("模型输出缺少 testPoints");
        }
        List<CaseGenTestPoint> points = new ArrayList<>();
        Set<String> usedIds = new LinkedHashSet<>();
        for (int i = 0; i < array.size(); i++) {
            JSONObject item = array.getJSONObject(i);
            if (item == null) {
                continue;
            }
            String title = trimToNull(item.getString("title"));
            if (title == null) {
                throw new IllegalArgumentException("测试点标题不能为空");
            }
            CaseGenTestPoint point = new CaseGenTestPoint();
            String tpId = trimToNull(item.getString("tpId"));
            if (tpId == null || !usedIds.add(tpId)) {
                tpId = newId("tp_");
                usedIds.add(tpId);
            }
            point.setTpId(tpId);
            point.setTitle(title);
            String description = item.getString("description");
            point.setDescription(description == null ? "" : description.trim());
            point.setQuotes(toStringList(item.getJSONArray("quotes")));
            point.setSourceRefs(new ArrayList<>());
            point.setIncluded(true);
            point.setSort(points.size());
            points.add(point);
        }
        if (points.isEmpty()) {
            throw new IllegalArgumentException("模型未返回测试点");
        }
        return points;
    }

    /**
     * 解析用例草稿输出；格式不合法时抛 IllegalArgumentException。
     */
    public List<CaseGenCaseDraft> parseCaseDrafts(String raw, String tpId) {
        try {
            return doParseCaseDrafts(raw, tpId);
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("模型输出格式不正确");
        }
    }

    private List<CaseGenCaseDraft> doParseCaseDrafts(String raw, String tpId) {
        JSONObject root = parseJsonObject(raw);
        JSONArray array = root.getJSONArray("cases");
        if (array == null || array.isEmpty()) {
            throw new IllegalArgumentException("模型未返回用例草稿");
        }
        List<CaseGenCaseDraft> drafts = new ArrayList<>();
        for (int i = 0; i < array.size(); i++) {
            JSONObject item = array.getJSONObject(i);
            if (item == null) {
                continue;
            }
            String caseName = trimToNull(item.getString("caseName"));
            if (caseName == null) {
                throw new IllegalArgumentException("用例名称不能为空");
            }
            List<TestCase.TestStepItem> steps = parseSteps(item.getJSONArray("testSteps"), true);
            if (steps.isEmpty()) {
                throw new IllegalArgumentException("用例缺少有效测试步骤");
            }
            CaseGenCaseDraft draft = new CaseGenCaseDraft();
            draft.setDraftId(newId("draft_"));
            draft.setTpId(tpId);
            draft.setCaseName(caseName);
            draft.setPreCondition(item.getString("preCondition"));
            draft.setTestSteps(steps);
            draft.setCaseType("FUNCTION");
            draft.setPriority(normalizePriority(item.getString("priority")));
            draft.setTags(trimToNull(item.getString("tags")));
            draft.setStatus("ACTIVE");
            draft.setAdoptedCaseId(null);
            drafts.add(draft);
        }
        if (drafts.isEmpty()) {
            throw new IllegalArgumentException("模型未返回有效用例草稿");
        }
        return drafts;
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

    private static List<TestCase.TestStepItem> parseSteps(JSONArray array, boolean strict) {
        List<TestCase.TestStepItem> steps = new ArrayList<>();
        if (array == null) {
            return steps;
        }
        int count = Math.min(array.size(), MAX_STEPS);
        for (int i = 0; i < count; i++) {
            JSONObject item = array.getJSONObject(i);
            if (item == null) {
                continue;
            }
            String step = trimToNull(item.getString("step"));
            String expected = trimToNull(item.getString("expected"));
            if (step == null && expected == null) {
                continue;
            }
            if (step == null || expected == null) {
                if (strict) {
                    throw new IllegalArgumentException("测试步骤需同时包含操作和预期结果");
                }
                continue;
            }
            TestCase.TestStepItem itemDto = new TestCase.TestStepItem();
            itemDto.setStep(step);
            itemDto.setExpected(expected);
            steps.add(itemDto);
        }
        return steps;
    }

    private static String normalizePriority(String priority) {
        String value = trimToNull(priority);
        if (value == null) {
            return "P1";
        }
        String upper = value.toUpperCase();
        return PRIORITIES.contains(upper) ? upper : "P1";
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
            throw new IllegalStateException("加载用例生成提示词失败: " + path, e);
        }
    }
}
