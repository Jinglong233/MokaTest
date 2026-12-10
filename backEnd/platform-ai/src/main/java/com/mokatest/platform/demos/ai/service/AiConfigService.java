package com.mokatest.platform.demos.ai.service;

import cn.dev33.satoken.util.SaResult;
import com.baomidou.mybatisplus.extension.repository.IRepository;
import com.mokatest.platform.demos.ai.domain.AiConfig;

/**
 * AI 模型配置服务：两级回落（项目级默认优先，平台级兜底），
 * 同一 project_id + config_type 范围内至多一条默认配置。
 */
public interface AiConfigService extends IRepository<AiConfig> {

    /**
     * 配置列表：当前项目级配置 + 平台级配置（密钥脱敏）
     */
    SaResult listConfigs();

    /**
     * 新增或编辑配置。入参 apiKey 为明文（编辑留空表示不修改），
     * 存储前 AES 加密；某范围内尚无默认配置时，新增自动设为默认。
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
}
