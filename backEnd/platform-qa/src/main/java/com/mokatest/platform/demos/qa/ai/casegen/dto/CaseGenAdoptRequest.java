package com.mokatest.platform.demos.qa.ai.casegen.dto;

import lombok.Data;

import java.util.List;

/**
 * 采纳用例草稿请求。
 */
@Data
public class CaseGenAdoptRequest {

    private String recordNo;

    private List<String> draftIds;

    /** 需求已修改时是否确认仍按任务快照继续 */
    private Boolean confirmOutdated;

    /** 存在未覆盖测试点时是否确认按当前内容完结 */
    private Boolean confirmUncovered;
}
