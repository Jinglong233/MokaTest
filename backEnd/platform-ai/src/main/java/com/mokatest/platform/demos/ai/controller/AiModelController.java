package com.mokatest.platform.demos.ai.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.util.SaResult;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 模型连通性测试：Spring AI 接入的基础验证端点，后续 AI 配置功能沿用。
 * 模型端点与密钥由 spring.ai.openai.* 配置提供（支持 OpenAI 兼容中转端点）。
 */
@RestController
@RequestMapping("/ai/model")
@RequiredArgsConstructor
public class AiModelController {

    private final ChatClient.Builder chatClientBuilder;

    /**
     * 单轮对话连通性测试
     *
     * @param message 测试消息（默认固定文案）
     * @return 模型回复原文
     */
    @SaCheckLogin
    @PostMapping("/test")
    public SaResult test(@RequestParam(defaultValue = "请回复：连通") String message) {
        try {
            String reply = chatClientBuilder.build()
                    .prompt()
                    .user(message)
                    .call()
                    .content();
            return SaResult.ok().setData(reply);
        } catch (Exception e) {
            return SaResult.error("模型调用失败：" + e.getMessage());
        }
    }
}
