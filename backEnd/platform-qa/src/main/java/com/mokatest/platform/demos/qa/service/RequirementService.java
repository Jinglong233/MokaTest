package com.mokatest.platform.demos.qa.service;

import cn.dev33.satoken.util.SaResult;
import com.baomidou.mybatisplus.extension.repository.IRepository;
import com.mokatest.platform.demos.qa.domain.Requirement;

import java.util.List;

/**
 * 需求池 Service
 */
public interface RequirementService extends IRepository<Requirement> {

    SaResult listByProject(Integer projectId, String keyword, String status, Integer moduleId, String reqType, String source, Integer page, Integer pageSize);

    SaResult saveOrUpdateRequirement(Requirement requirement);

    SaResult deleteRequirement(Integer id);

    SaResult batchDeleteRequirement(List<Integer> ids);

    /** 取消需求与用例的关联（清 requirement_id + 从 requirement_ids 多需求串中移除） */
    SaResult unbindCase(Integer requirementId, Integer caseId);

    /** 取消需求与BUG的关联（清 requirement_id + 解除其与该需求下用例的 bug_case 绑定） */
    SaResult unbindBug(Integer requirementId, Integer bugId);

    SaResult getDetail(Integer id);

    SaResult transitionStatus(Integer requirementId, String targetStatus);

    SaResult getTraceability(Integer requirementId);

    /** 需求统计（全项目口径，供顶部统计卡片） */
    SaResult stats(Integer projectId);
}
