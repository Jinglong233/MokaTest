package com.mokatest.platform.demos.qa.ai.casegen.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mokatest.platform.demos.qa.ai.casegen.domain.AiCaseGenRecord;
import org.apache.ibatis.annotations.Mapper;

/**
 * AI 需求生成功能用例任务记录 Mapper。
 */
@Mapper
public interface AiCaseGenRecordMapper extends BaseMapper<AiCaseGenRecord> {
}
