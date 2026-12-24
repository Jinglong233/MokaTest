package com.mokatest.platform.demos.qa.ai.requirementreview.service;

import com.mokatest.platform.demos.qa.ai.requirementreview.dto.RequirementReviewFinding;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RequirementReviewPromptServiceTest {

    private final RequirementReviewPromptService promptService = new RequirementReviewPromptService();

    @Test
    void parseFindingsAcceptsFencedJsonAndNormalizesFields() {
        String raw = "```json\n{\"findings\":["
                + "{\"previousFindingId\":\"rf_prev1\",\"category\":\"信息缺失\",\"severity\":\"blocker\","
                + "\"field\":\"需求描述\",\"quote\":\"登录后跳转首页\",\"description\":\"未说明无权限用户去向\","
                + "\"risk\":\"开发理解不一致\",\"suggestionType\":\"rewrite\",\"suggestedText\":\"无权限时提示并停留在当前页\","
                + "\"sourceRefs\":[\"权限规范\"]},"
                + "{\"previousFindingId\":\"rf_unknown\",\"category\":\"边界异常\",\"severity\":\"提示\","
                + "\"field\":\"标题\",\"description\":\"标题未体现范围\",\"suggestionType\":\"REWRITE\"}"
                + "]}\n```";

        RequirementReviewFinding previous = new RequirementReviewFinding();
        previous.setFindingId("rf_prev1");
        List<RequirementReviewFinding> findings = promptService.parseFindings(raw, List.of(previous));

        assertThat(findings).hasSize(2);
        RequirementReviewFinding first = findings.get(0);
        assertThat(first.getFindingId()).startsWith("rf_");
        assertThat(first.getCategory()).isEqualTo("信息缺失");
        assertThat(first.getSeverity()).isEqualTo("BLOCKER");
        assertThat(first.getField()).isEqualTo("description");
        assertThat(first.getQuote()).isEqualTo("登录后跳转首页");
        assertThat(first.getRisk()).isEqualTo("开发理解不一致");
        assertThat(first.getSuggestionType()).isEqualTo("REWRITE");
        assertThat(first.getSuggestedText()).isEqualTo("无权限时提示并停留在当前页");
        assertThat(first.getSourceRefs()).containsExactly("权限规范");
        assertThat(first.getPreviousFindingId()).isEqualTo("rf_prev1");
        assertThat(first.getStatus()).isEqualTo("OPEN");

        RequirementReviewFinding second = findings.get(1);
        assertThat(second.getSeverity()).isEqualTo("MINOR");
        assertThat(second.getField()).isEqualTo("title");
        assertThat(second.getSuggestionType()).isEqualTo("CONFIRM");
        assertThat(second.getPreviousFindingId()).isNull();
        assertThat(second.getSourceRefs()).isEmpty();
        assertThat(first.getFindingId()).isNotEqualTo(second.getFindingId());
    }

    @Test
    void parseFindingsAcceptsEmptyList() {
        assertThat(promptService.parseFindings("{\"findings\":[]}", List.of())).isEmpty();
    }

    @Test
    void parseFindingsRejectsMissingDescription() {
        assertThatThrownBy(() -> promptService.parseFindings("{\"findings\":[{\"category\":\"信息缺失\"}]}", List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("问题描述");
    }

    @Test
    void parseFindingsRejectsMissingFindingsKey() {
        assertThatThrownBy(() -> promptService.parseFindings("{}", List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("findings");
    }

    @Test
    void parseFindingsRejectsPlainText() {
        assertThatThrownBy(() -> promptService.parseFindings("这里不是 JSON", List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("合法 JSON");
    }
}
