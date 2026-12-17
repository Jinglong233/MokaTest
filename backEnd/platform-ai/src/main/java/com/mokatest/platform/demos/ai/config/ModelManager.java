package com.mokatest.platform.demos.ai.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.mokatest.platform.demos.ai.domain.AiConfig;
import com.mokatest.platform.demos.ai.mapper.AiConfigMapper;
import com.mokatest.platform.demos.config.saTokenConfig.ProjectContextHolder;
import com.mokatest.platform.demos.exception.BusinessException;
import com.openai.client.OpenAIClient;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;
import org.springframework.ai.document.MetadataMode;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Spring AI 模型管理器：按配置动态构造 OpenAI 兼容模型并按 configId 缓存。
 *
 * 配置解析两级回落：项目级默认配置优先，平台级默认配置兜底。
 * 配置变更时由 AiConfigServiceImpl 调用 invalidate() 清空缓存。
 * 温度/超时/重试等场景策略在调用方按需通过请求级 options 注入，此处不下发。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ModelManager {

    private final AiConfigMapper aiConfigMapper;

    private final Map<Long, OpenAiChatModel> chatModelCache = new ConcurrentHashMap<>();
    private final Map<Long, OpenAiEmbeddingModel> embeddingModelCache = new ConcurrentHashMap<>();

    /** 对话模型（当前线程项目上下文解析，两级回落） */
    public OpenAiChatModel getChatModel() {
        return getChatModel(ProjectContextHolder.getProjectId());
    }

    /** 对话模型（显式项目ID，两级回落） */
    public OpenAiChatModel getChatModel(Integer projectId) {
        AiConfig config = resolveConfig("CHAT", projectId);
        if (config == null) {
            throw new BusinessException("AI 对话模型未配置，请先在 AI 配置中添加 CHAT 类默认配置");
        }
        return chatModelCache.computeIfAbsent(config.getId(), id -> buildChatModel(config));
    }

    /** 向量模型（当前线程项目上下文解析，两级回落） */
    public EmbeddingModel getEmbeddingModel() {
        return getEmbeddingModel(ProjectContextHolder.getProjectId());
    }

    /** 向量模型（显式项目ID，两级回落） */
    public EmbeddingModel getEmbeddingModel(Integer projectId) {
        AiConfig config = resolveConfig("EMBEDDING", projectId);
        if (config == null) {
            throw new BusinessException("向量模型未配置，请先在 AI 配置中添加 EMBEDDING 类默认配置（不使用知识库可不配）");
        }
        return embeddingModelCache.computeIfAbsent(config.getId(), id -> buildEmbeddingModel(config));
    }

    /** 向量模型名（用于向量表按模型过滤，两级回落） */
    public String getEmbeddingModelName(Integer projectId) {
        AiConfig config = resolveConfig("EMBEDDING", projectId);
        if (config == null) {
            throw new BusinessException("向量模型未配置，请先在 AI 配置中添加 EMBEDDING 类默认配置（不使用知识库可不配）");
        }
        return config.getModelName();
    }

    /** 配置变更后清空模型实例缓存 */
    public void invalidate() {
        chatModelCache.clear();
        embeddingModelCache.clear();
        log.info("Spring AI 模型缓存已清空");
    }

    /** 构造对话模型（不走缓存，连通性测试等临时场景使用） */
    public OpenAiChatModel buildChatModel(AiConfig config) {
        OpenAIClient client = buildClient(config);
        OpenAiChatOptions.Builder options = OpenAiChatOptions.builder().model(config.getModelName());
        Map<String, Object> thinkingParams = buildThinkingExtraBody(config);
        if (thinkingParams != null) {
            options.extraBody(thinkingParams);
        }
        return OpenAiChatModel.builder()
                .openAiClient(client)
                .openAiClientAsync(client.async())
                .options(options.build())
                .build();
    }

    /** 构造向量模型（不走缓存） */
    public OpenAiEmbeddingModel buildEmbeddingModel(AiConfig config) {
        OpenAIClient client = buildClient(config);
        return new OpenAiEmbeddingModel(client, MetadataMode.EMBED,
                OpenAiEmbeddingOptions.builder().model(config.getModelName()).build());
    }

    // ==================== 内部工具 ====================

    private AiConfig resolveConfig(String configType, Integer projectId) {
        AiConfig projectLevel = selectDefault(configType, projectId);
        if (projectLevel != null) {
            return projectLevel;
        }
        if (projectId != null) {
            return selectDefault(configType, null);
        }
        return null;
    }

    private AiConfig selectDefault(String configType, Integer projectId) {
        LambdaQueryWrapper<AiConfig> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(AiConfig::getConfigType, configType)
                .eq(AiConfig::getIsDefault, 1);
        if (projectId == null) {
            wrapper.isNull(AiConfig::getProjectId);
        } else {
            wrapper.eq(AiConfig::getProjectId, projectId);
        }
        wrapper.orderByAsc(AiConfig::getId).last("LIMIT 1");
        return aiConfigMapper.selectOne(wrapper);
    }

    private OpenAIClient buildClient(AiConfig config) {
        return OpenAIOkHttpClient.builder()
                .baseUrl(normalizeBaseUrl(config.getBaseUrl()))
                .apiKey(config.getApiKey())
                .build();
    }

    /**
     * 思考模式厂商适配（仅 thinking_mode=DISABLED 时注入关闭参数）：
     * GLM: {"thinking":{"type":"disabled"}}；Qwen3: {"enable_thinking":false}；
     * reasoner/o 系列关不掉，仅告警。
     */
    private Map<String, Object> buildThinkingExtraBody(AiConfig config) {
        if (config.getThinkingMode() == null || !"DISABLED".equalsIgnoreCase(config.getThinkingMode())) {
            return null;
        }
        String name = safeLower(config.getModelName());
        String baseUrl = safeLower(config.getBaseUrl());
        if (baseUrl.contains("zhipu") || baseUrl.contains("bigmodel") || name.contains("glm")) {
            return Map.of("thinking", Map.of("type", "disabled"));
        }
        if (name.contains("qwen3")) {
            return Map.of("enable_thinking", false);
        }
        if (isUnstoppableReasoning(name)) {
            log.warn("模型 {} 的思考不可关闭（reasoner/o 系列），生成类场景建议更换模型", config.getModelName());
        }
        return null;
    }

    private static boolean isUnstoppableReasoning(String name) {
        return name.contains("reasoner")
                || (name.contains("deepseek") && name.contains("r1"))
                || name.contains("qwq")
                || name.contains("o1-")
                || name.contains("o3-");
    }

    private static String safeLower(String value) {
        return value == null ? "" : value.toLowerCase();
    }

    private static String normalizeBaseUrl(String baseUrl) {
        String url = baseUrl.trim();
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
