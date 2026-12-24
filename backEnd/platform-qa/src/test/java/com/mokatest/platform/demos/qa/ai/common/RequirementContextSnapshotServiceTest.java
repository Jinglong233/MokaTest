package com.mokatest.platform.demos.qa.ai.common;

import com.mokatest.platform.demos.exception.BusinessException;
import com.mokatest.platform.demos.qa.domain.Requirement;
import com.mokatest.platform.demos.qa.knowledge.service.KnowledgeRetrievalService;
import com.mokatest.platform.demos.qa.mapper.RequirementMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RequirementContextSnapshotServiceTest {

    private RequirementMapper requirementMapper;
    private KnowledgeRetrievalService knowledgeRetrievalService;
    private RequirementContextSnapshotService service;

    @BeforeEach
    void setUp() {
        requirementMapper = mock(RequirementMapper.class);
        knowledgeRetrievalService = mock(KnowledgeRetrievalService.class);
        when(knowledgeRetrievalService.retrieveForRequirement(any(), any(), any())).thenReturn(List.of());
        service = new RequirementContextSnapshotService(requirementMapper, knowledgeRetrievalService);
    }

    @Test
    void referenceRequirementsKeepKeywordMatchedSiblingsOnly() {
        Requirement requirement = requirement(8, "退款申请", "支持退款金额校验");
        requirement.setParentId(3);
        Requirement parent = requirement(3, "订单管理", "订单父需求");
        Requirement refundAudit = requirement(21, "退款审核", "退款审核规则");
        Requirement login = requirement(22, "登录", "账号登录");
        Requirement refundArrival = requirement(23, "退款到账", "退款到账时间");
        when(requirementMapper.selectById(3)).thenReturn(parent);
        when(requirementMapper.selectList(any()))
                .thenReturn(List.of(), List.of(refundAudit, login, refundArrival));

        Map<String, Object> snapshot = service.buildSnapshot(1, requirement);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> related = (List<Map<String, Object>>) snapshot.get("relatedRequirements");
        assertThat(related).extracting(item -> item.get("title")).containsExactly("订单管理");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> reference = (List<Map<String, Object>>) snapshot.get("referenceRequirements");
        assertThat(reference).extracting(item -> item.get("title"))
                .containsExactly("退款审核", "退款到账");
        assertThat(reference).allSatisfy(item -> assertThat(item.get("relation")).isEqualTo("SIBLING"));
    }

    @Test
    void referenceRequirementsSkipWhenNoParent() {
        Requirement requirement = requirement(8, "登录需求", "支持登录");

        Map<String, Object> snapshot = service.buildSnapshot(1, requirement);

        assertThat((List<?>) snapshot.get("referenceRequirements")).isEmpty();
    }

    @Test
    void snapshotBudgetRejectsOversizedContent() {
        Requirement requirement = requirement(9, "超长需求", "规".repeat(60_000));
        when(requirementMapper.selectList(any())).thenReturn(List.of());

        assertThatThrownBy(() -> service.buildSnapshot(1, requirement))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("上限");
    }

    private static Requirement requirement(Integer id, String title, String description) {
        Requirement requirement = new Requirement();
        requirement.setId(id);
        requirement.setProjectId(1);
        requirement.setTitle(title);
        requirement.setDescription(description);
        requirement.setPriority("P1");
        return requirement;
    }
}