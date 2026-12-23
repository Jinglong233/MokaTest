package com.mokatest.platform.demos.ai.service;

import com.mokatest.platform.demos.ai.config.ModelManager;
import com.mokatest.platform.demos.ai.domain.AiConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

/**
 * 对话调用统一入口：调用方只面向 ChatClient，不感知模型如何按配置构造。
 *
 * 不传项目 ID 时取当前线程项目上下文；传项目 ID 仅取该项目默认配置（不回落平台级）；
 * 传配置对象时临时使用该配置（连通性测试等场景）。
 */
@Component
@RequiredArgsConstructor
public class AiChatClientProvider {

    private final ModelManager modelManager;

    public ChatClient getChatClient() {
        return ChatClient.create(modelManager.getChatModel());
    }

    public ChatClient getChatClient(Integer projectId) {
        return ChatClient.create(modelManager.getChatModel(projectId));
    }

    public ChatClient getChatClient(AiConfig config) {
        return ChatClient.create(modelManager.buildChatModel(config));
    }
}
