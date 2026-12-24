package com.mokatest.platform.demos.ai.apicase.dto;

import lombok.Data;

/**
 * 用户指定固定入参：每条生成/修改的用例都必须携带，不能被模型改掉。
 */
@Data
public class FixedParam {
    /** query / header / body */
    private String in;

    private String name;

    private String value;
}
