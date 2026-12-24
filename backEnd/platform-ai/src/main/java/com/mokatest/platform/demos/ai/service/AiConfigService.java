package com.mokatest.platform.demos.ai.service;

import cn.dev33.satoken.util.SaResult;
import com.baomidou.mybatisplus.extension.repository.IRepository;
import com.mokatest.platform.demos.ai.domain.AiConfig;

/**
 * AI 模型配置服务：仅管理当前项目配置，不做平台级回落，
 * 同一 project_id + config_type 范围内至多一条默认配置。
 */
public interface AiConfigService extends IRepository<AiConfig> {

    /**
     * 配置列表：仅当前项目配置（密钥脱敏）
     */
    SaResult listConfigs();

    /**
     * 新增或编辑配置。入参 apiKey 为明文（编辑留空表示不修改），明文存储；
     * 落库前先验证模型连通性（验证失败不落库）；某范围内尚无默认配置时，新增自动设为默认。
     */
    SaResult saveConfig(AiConfig config);

    /**
     * 删除配置
     */
    SaResult delete(Long id);

    /**
     * 设为默认配置（同范围互斥：清掉其他默认后置位）
     */
    SaResult setDefault(Long id);

    /**
     * 连通性测试：apiKey 留空且 id 有值时回退取库中已保存密钥；返回 CHAT 回复原文或 EMBEDDING 维度描述。
     */
    String testConnection(AiConfig config);

    /**
     * 获取当前项目下指定配置的原始 API Key（供连通性测试回退与受控查看密钥使用）
     */
    String getCurrentProjectApiKey(Long id);
}
