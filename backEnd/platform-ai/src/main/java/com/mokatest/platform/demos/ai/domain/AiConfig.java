package com.mokatest.platform.demos.ai.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.util.Date;

/**
 * AI 模型接入配置（平台级+项目级两级回落）
 *
 * config_type=CHAT 提供对话模型，config_type=EMBEDDING 提供向量模型；
 * 同一 project_id + config_type 范围内至多一条默认配置，由服务层保证。
 */
@TableName("ai_config")
@Data
public class AiConfig {

    /** 主键 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属项目（NULL=平台级配置，作为两级回落的兜底层） */
    private Integer projectId;

    /** 展示名（如：生产-DeepSeek / 测试-Qwen） */
    private String configName;

    /** 配置类型：CHAT-对话模型 / EMBEDDING-向量模型 */
    private String configType;

    /** OpenAI 兼容端点 */
    private String baseUrl;

    /** API Key（AES-GCM 加密存储，接口返回时脱敏） */
    private String apiKey;

    /** 对话模型名或向量模型名 */
    private String modelName;

    /** 思考模式：AUTO/DISABLED/ENABLED（仅 CHAT 类使用，按厂商适配注入参数） */
    private String thinkingMode;

    /** 默认标记：同 project_id+config_type 至多一条，服务层保证 */
    private Integer isDefault;

    /** 备注 */
    private String remark;

    /** 创建人 */
    private Integer createUserId;

    /** 更新人 */
    private Integer updateUserId;

    /** 创建时间 */
    private Date createTime;

    /** 更新时间 */
    private Date updateTime;
}
