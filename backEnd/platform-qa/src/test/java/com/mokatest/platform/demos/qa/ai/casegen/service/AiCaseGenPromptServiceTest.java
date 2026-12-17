package com.mokatest.platform.demos.qa.ai.casegen.service;

import com.mokatest.platform.demos.qa.ai.casegen.dto.CaseGenCaseDraft;
import com.mokatest.platform.demos.qa.ai.casegen.dto.CaseGenTestPoint;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AiCaseGenPromptServiceTest {

    private final AiCaseGenPromptService promptService = new AiCaseGenPromptService();

    @Test
    void parseTestPointsAcceptsFencedJsonAndFillsDefaults() {
        String raw = "```json\n{\"testPoints\":[{\"title\":\"正常登录\",\"description\":\"验证账号密码登录\","
                + "\"sourceRefs\":[\"需求标题\"]},{\"title\":\"密码错误\",\"description\":\"\",\"sourceRefs\":[]}]}\n```";

        List<CaseGenTestPoint> points = promptService.parseTestPoints(raw);

        assertThat(points).hasSize(2);
        assertThat(points.get(0).getTitle()).isEqualTo("正常登录");
        assertThat(points.get(0).getSourceRefs()).containsExactly("需求标题");
        assertThat(points.get(0).getTpId()).startsWith("tp_");
        assertThat(points.get(0).getIncluded()).isTrue();
        assertThat(points.get(1).getSort()).isEqualTo(1);
        assertThat(points.get(0).getTpId()).isNotEqualTo(points.get(1).getTpId());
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
}
