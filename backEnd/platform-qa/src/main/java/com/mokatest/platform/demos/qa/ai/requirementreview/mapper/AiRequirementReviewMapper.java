package com.mokatest.platform.demos.qa.ai.requirementreview.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mokatest.platform.demos.qa.ai.requirementreview.domain.AiRequirementReview;
import org.apache.ibatis.annotations.Mapper;

/**
 * AI 需求评审记录 Mapper。
 */
@Mapper
public interface AiRequirementReviewMapper extends BaseMapper<AiRequirementReview> {
}
