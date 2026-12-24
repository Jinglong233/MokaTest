package com.mokatest.platform.demos.qa.ai.casegen.dto;

import lombok.Data;

/**
 * 确认测试点请求。
 */
@Data
public class CaseGenConfirmRequest {

    /** 需求已修改时是否确认仍按任务快照继续 */
    private Boolean confirmOutdated;
}
