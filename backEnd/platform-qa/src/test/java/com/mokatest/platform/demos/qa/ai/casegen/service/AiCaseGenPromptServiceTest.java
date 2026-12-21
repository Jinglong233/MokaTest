package com.mokatest.platform.demos.qa.ai.casegen.service;

import com.mokatest.platform.demos.qa.ai.casegen.dto.CaseGenCaseDraft;
import com.mokatest.platform.demos.qa.ai.casegen.dto.CaseGenTestPoint;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AiCaseGenPromptServiceTest {

    private final AiCaseGenPromptService promptService = new AiCaseGenPromptService();

    @Test
    void parseTestPointsAcceptsFencedJsonAndReadsQuotes() {
        String raw = "```json\n{\"testPoints\":[{\"title\":\"正常登录\",\"description\":\"验证账号密码登录\","
                + "\"quotes\":[\"支持账号密码登录\"],\"sourceRefs\":[\"模型自报来源\"]},"
                + "{\"title\":\"密码错误\",\"description\":\"\",\"quotes\":[]}]}\n```";

        List<CaseGenTestPoint> points = promptService.parseTestPoints(raw);

        assertThat(points).hasSize(2);
        assertThat(points.get(0).getQuotes()).containsExactly("支持账号密码登录");
        assertThat(points.get(0).getSourceRefs()).isEmpty();
        assertThat(points.get(0).getTpId()).startsWith("tp_");
        assertThat(points.get(0).getIncluded()).isTrue();
        assertThat(points.get(1).getSort()).isEqualTo(1);
        assertThat(points.get(0).getTpId()).isNotEqualTo(points.get(1).getTpId());
    }

    @Test
    void validateTestPointsAttachesSourceTitlesByQuote() {
        List<CaseGenTestPoint> points = new ArrayList<>();
        points.add(point("正常登录", "支持账号密码登录"));
        points.add(point("锁定规则", "连续失败5次锁定账号"));

        promptService.validateTestPoints(points, snapshot());

        assertThat(points.get(0).getSourceRefs()).containsExactly("登录需求");
        assertThat(points.get(1).getSourceRefs()).containsExactly("登录规则");
    }

    @Test
    void validateTestPointsAcceptsRelatedRequirementSource() {
        List<CaseGenTestPoint> points = new ArrayList<>();
        points.add(point("实名校验", "账号需实名"));

        promptService.validateTestPoints(points, snapshot());

        assertThat(points.get(0).getSourceRefs()).containsExactly("账号体系");
    }

    @Test
    void validateTestPointsRejectsUnknownQuote() {
        List<CaseGenTestPoint> points = new ArrayList<>();
        points.add(point("编造场景", "需求里没有这句话"));

        assertThatThrownBy(() -> promptService.validateTestPoints(points, snapshot()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("不存在");
    }

    @Test
    void validateTestPointsRejectsMissingQuotes() {
        List<CaseGenTestPoint> points = new ArrayList<>();
        points.add(point("无摘录", null));

        assertThatThrownBy(() -> promptService.validateTestPoints(points, snapshot()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("缺少原文摘录");
    }

    @Test
    void validateTestPointsNormalizesWhitespaceAndWrappers() {
        List<CaseGenTestPoint> points = new ArrayList<>();
        points.add(point("正常登录", "《支持账号密码 登录》"));

        promptService.validateTestPoints(points, snapshot());

        assertThat(points.get(0).getQuotes()).containsExactly("支持账号密码 登录");
        assertThat(points.get(0).getSourceRefs()).containsExactly("登录需求");
    }

    @Test
    void validateTestPointsRejectsSingleCharacterQuote() {
        List<CaseGenTestPoint> points = new ArrayList<>();
        points.add(point("单字", "登"));

        assertThatThrownBy(() -> promptService.validateTestPoints(points, snapshot()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("过短");
    }

    @Test
    void promptSnapshotConvertsRichTextDescriptions() {
        Map<String, Object> snapshot = snapshot();

        Map<String, Object> promptSnapshot = AiCaseGenPromptService.promptSnapshot(snapshot);

        @SuppressWarnings("unchecked")
        Map<String, Object> requirement = (Map<String, Object>) promptSnapshot.get("requirement");
        assertThat(String.valueOf(requirement.get("description"))).isEqualTo("支持账号密码登录");
        List<?> knowledge = (List<?>) promptSnapshot.get("knowledge");
        assertThat(knowledge).hasSize(1);
    }

    @Test
    void parseTestPointsRejectsMissingTitle() {
        assertThatThrownBy(() -> promptService.parseTestPoints("{\"testPoints\":[{\"description\":\"空标题\"}]}"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("标题");
    }

    @Test
    void parseCaseDraftsNormalizesTypeAndPriority() {
        String raw = "{\"cases\":[{\"caseName\":\"正常登录\",\"preCondition\":\"已注册账号\","
                + "\"testSteps\":[{\"step\":\"输入账号密码并登录\",\"expected\":\"登录成功\"}],"
                + "\"priority\":\"p0\",\"caseType\":\"API\",\"tags\":\"登录\"}]}";

        List<CaseGenCaseDraft> drafts = promptService.parseCaseDrafts(raw, "tp_1");

        assertThat(drafts).hasSize(1);
        CaseGenCaseDraft draft = drafts.get(0);
        assertThat(draft.getDraftId()).startsWith("draft_");
        assertThat(draft.getTpId()).isEqualTo("tp_1");
        assertThat(draft.getCaseType()).isEqualTo("FUNCTION");
        assertThat(draft.getPriority()).isEqualTo("P0");
        assertThat(draft.getStatus()).isEqualTo("ACTIVE");
        assertThat(draft.getTestSteps()).hasSize(1);
        assertThat(draft.getTestSteps().get(0).getExpected()).isEqualTo("登录成功");
    }

    @Test
    void parseCaseDraftsRejectsIncompleteStep() {
        String raw = "{\"cases\":[{\"caseName\":\"缺少预期\",\"testSteps\":[{\"step\":\"点击登录\"}]}]}";

        assertThatThrownBy(() -> promptService.parseCaseDrafts(raw, "tp_1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("测试步骤");
    }

    @Test
    void parseJsonRejectsPlainText() {
        assertThatThrownBy(() -> promptService.parseTestPoints("这里不是 JSON"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("合法 JSON");
    }

    private static CaseGenTestPoint point(String title, String quote) {
        CaseGenTestPoint point = new CaseGenTestPoint();
        point.setTitle(title);
        point.setDescription("");
        List<String> quotes = new ArrayList<>();
        if (quote != null) {
            quotes.add(quote);
        }
        point.setQuotes(quotes);
        return point;
    }

    private static Map<String, Object> snapshot() {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        Map<String, Object> requirement = new LinkedHashMap<>();
        requirement.put("title", "登录需求");
        requirement.put("description", "<p>支持账号密码登录</p>");
        snapshot.put("requirement", requirement);
        Map<String, Object> related = new LinkedHashMap<>();
        related.put("title", "账号体系");
        related.put("description", "<p>账号需实名</p>");
        snapshot.put("relatedRequirements", List.of(related));
        snapshot.put("referenceRequirements", List.of());
        Map<String, Object> knowledge = new LinkedHashMap<>();
        knowledge.put("title", "登录规则");
        knowledge.put("chunkText", "连续失败5次锁定账号");
        snapshot.put("knowledge", List.of(knowledge));
        return snapshot;
    }
}