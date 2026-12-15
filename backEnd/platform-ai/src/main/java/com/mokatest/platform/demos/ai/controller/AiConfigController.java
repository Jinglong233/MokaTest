package com.mokatest.platform.demos.ai.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.util.SaResult;
import com.mokatest.platform.demos.ai.config.ModelManager;
import com.mokatest.platform.demos.ai.domain.AiConfig;
import com.mokatest.platform.demos.ai.service.AiChatClientProvider;
import com.mokatest.platform.demos.ai.service.AiConfigService;
import com.mokatest.platform.demos.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI 模型配置管理：平台级+项目级两级回落，CHAT/EMBEDDING 分型配置。
 */
@RestController
@RequestMapping("/ai/config")
@RequiredArgsConstructor
@SaCheckPermission("project:aiconfig:update")
public class AiConfigController {

    private final AiConfigService aiConfigService;
    private final ModelManager modelManager;
    private final AiChatClientProvider chatClientProvider;

    /**
     * 配置列表（当前项目级 + 平台级，密钥脱敏）
     */
    @GetMapping("/list")
    public SaResult list() {
        return aiConfigService.listConfigs();
    }

    /**
     * 新增或编辑配置（apiKey 明文传入，编辑留空表示不修改）
     */
    @PostMapping("/save")
    public SaResult save(@RequestBody AiConfig config) {
        return aiConfigService.saveConfig(config);
    }

    /**
     * 删除配置
     */
    @PostMapping("/delete")
    public SaResult delete(@RequestParam Long id) {
        return aiConfigService.delete(id);
    }

    /**
     * 设为默认配置（同范围互斥）
     */
    @PostMapping("/setDefault")
    public SaResult setDefault(@RequestParam Long id) {
        return aiConfigService.setDefault(id);
    }

    /**
     * 连通性测试：用请求体里的表单配置临时构造模型发一次真实调用，不落库。
     * CHAT 返回模型回复原文；EMBEDDING 返回向量维度。
     */
    @PostMapping("/test")
    public SaResult test(@RequestBody AiConfig config) {
        validateForTest(config);
        try {
            if ("EMBEDDING".equals(config.getConfigType())) {
                float[] vector = modelManager.buildEmbeddingModel(config).embed("连通测试");
                return SaResult.ok().setData("向量维度：" + vector.length);
            }
            String reply = chatClientProvider.getChatClient(config)
                    .prompt("请回复：连通")
                    .call()
                    .content();
            return SaResult.ok().setData(reply);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            return SaResult.error("模型调用失败：" + e.getMessage());
        }
    }

    private void validateForTest(AiConfig config) {
        if (config == null) {
            throw new BusinessException("配置不能为空");
        }
        if (!StringUtils.hasText(config.getBaseUrl())) {
            throw new BusinessException("模型端点不能为空");
        }
        if (!StringUtils.hasText(config.getModelName())) {
            throw new BusinessException("模型名不能为空");
        }
        if (!"CHAT".equals(config.getConfigType()) && !"EMBEDDING".equals(config.getConfigType())) {
            throw new BusinessException("配置类型只支持 CHAT / EMBEDDING");
        }
        if (!StringUtils.hasText(config.getApiKey())) {
            throw new BusinessException("API Key 不能为空");
        }
    }
}
