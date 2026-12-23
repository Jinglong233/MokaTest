package com.mokatest.platform.demos.ai.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.util.SaResult;
import com.mokatest.platform.demos.ai.domain.AiConfig;
import com.mokatest.platform.demos.ai.service.AiConfigService;
import com.mokatest.platform.demos.config.saTokenConfig.ProjectContextHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI 模型配置管理：仅当前项目级配置，CHAT/EMBEDDING 分型配置。
 */
@Slf4j
@RestController
@RequestMapping("/ai/config")
@RequiredArgsConstructor
@SaCheckPermission("project:aiconfig:update")
public class AiConfigController {

    private final AiConfigService aiConfigService;

    /**
     * 配置列表（仅当前项目配置，密钥脱敏）
     */
    @GetMapping("/list")
    public SaResult list() {
        return aiConfigService.listConfigs();
    }

    /**
     * 新增或编辑配置（保存前验证模型连通性；apiKey 明文传入，编辑留空表示不修改）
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
     * apiKey 为空且 id 有值时回退使用当前项目该配置在库中的 Key，其余字段仍取表单值。
     * CHAT 返回模型回复原文；EMBEDDING 返回向量维度。
     */
    @PostMapping("/test")
    public SaResult test(@RequestBody AiConfig config) {
        return SaResult.ok().setData(aiConfigService.testConnection(config));
    }

    /**
     * 查看完整 API Key（需项目配置管理权限，记录审计日志并禁止响应缓存）
     */
    @GetMapping("/key")
    public ResponseEntity<SaResult> viewKey(@RequestParam Long id) {
        String plainKey = aiConfigService.getCurrentProjectApiKey(id);
        log.info("查看 AI 配置明文密钥：operatorId={}, projectId={}, configId={}",
                StpUtil.getLoginIdAsInt(), ProjectContextHolder.getProjectId(), id);
        HttpHeaders headers = new HttpHeaders();
        headers.setCacheControl("no-store");
        return new ResponseEntity<>(SaResult.ok().setData(plainKey), headers, HttpStatus.OK);
    }
}
