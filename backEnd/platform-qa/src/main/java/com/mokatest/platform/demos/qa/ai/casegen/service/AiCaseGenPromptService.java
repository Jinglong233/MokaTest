package com.mokatest.platform.demos.qa.ai.casegen.service;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.mokatest.platform.demos.qa.ai.casegen.dto.CaseGenCaseDraft;
import com.mokatest.platform.demos.qa.ai.casegen.dto.CaseGenTestPoint;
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

    private static final String TEST_POINTS_PROMPT = loadResource("prompts/casegen/test-points.md");
    private static final String CASES_PROMPT = loadResource("prompts/casegen/cases.md");

    public String testPointsSystemPrompt() {
        return TEST_POINTS_PROMPT;
    }

    public String casesSystemPrompt() {
        return CASES_PROMPT;
    }

    public String buildTestPointsInput(Map<String, Object> snapshot, List<CaseGenTestPoint> currentPoints,
                                       String instruction) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("需求快照", snapshot);
        if (currentPoints != null && !currentPoints.isEmpty()) {
            payload.put("当前测试点", currentPoints);
        }
        if (StringUtils.hasText(instruction)) {
            payload.put("调整指令", instruction.trim());
        }
        return JSON.toJSONString(payload);
    }

    public String buildCasesInput(Map<String, Object> snapshot, CaseGenTestPoint point,
                                  List<CaseGenCaseDraft> currentDrafts, String instruction) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("需求快照", snapshot);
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
        if (StringUtils.hasText(instruction)) {
            payload.put("调整指令", instruction.trim());
        }
        return JSON.toJSONString(payload);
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
            point.setSourceRefs(toStringList(item.getJSONArray("sourceRefs")));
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
