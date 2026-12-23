package com.mokatest.platform.demos.ai.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.util.SaResult;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.spring.repository.CrudRepository;
import com.mokatest.platform.demos.ai.config.ModelManager;
import com.mokatest.platform.demos.ai.domain.AiConfig;
import com.mokatest.platform.demos.ai.mapper.AiConfigMapper;
import com.mokatest.platform.demos.ai.service.AiConfigService;
import com.mokatest.platform.demos.config.saTokenConfig.ProjectContextHolder;
import com.mokatest.platform.demos.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

import java.util.Date;

/**
 * AI 模型配置服务实现。
 * 配置变更后调用 ModelManager.invalidate() 清空模型实例缓存。
 */
@Service
@RequiredArgsConstructor
public class AiConfigServiceImpl extends CrudRepository<AiConfigMapper, AiConfig> implements AiConfigService {

    private final ModelManager modelManager;

    @Override
    public SaResult listConfigs() {
        Integer projectId = requireCurrentProjectId();
        LambdaQueryWrapper<AiConfig> qw = new LambdaQueryWrapper<>();
        qw.eq(AiConfig::getProjectId, projectId)
                .orderByAsc(AiConfig::getConfigType)
                .orderByDesc(AiConfig::getIsDefault)
                .orderByAsc(AiConfig::getId);
        java.util.List<AiConfig> rows = list(qw);
        for (AiConfig c : rows) {
            c.setApiKey(maskApiKey(c.getApiKey()));
        }
        return SaResult.ok().setData(rows);
    }

    @Override
    public SaResult saveConfig(AiConfig config) {
        validate(config);
        Integer projectId = requireCurrentProjectId();
        if (config.getProjectId() != null && !projectId.equals(config.getProjectId())) {
            throw new BusinessException("无权操作该项目数据");
        }
        AiConfig exist = config.getId() == null
                ? null
                : requireInCurrentProject(getById(config.getId()), projectId);
        verifyBeforeSave(config, exist);
        int loginId = StpUtil.getLoginIdAsInt();
        if (config.getId() == null) {
            config.setProjectId(projectId);
            config.setCreateUserId(loginId);
            config.setCreateTime(new Date());
            if (config.getIsDefault() == null) {
                config.setIsDefault(0);
            }
            // 当前项目该类型尚无默认配置时，新增自动成为默认
            if (config.getIsDefault() == 1 || noDefaultInScope(projectId, config.getConfigType())) {
                config.setIsDefault(1);
            }
            save(config);
        } else {
            exist.setConfigName(config.getConfigName());
            exist.setBaseUrl(config.getBaseUrl());
            exist.setModelName(config.getModelName());
            exist.setThinkingMode(config.getThinkingMode());
            exist.setRemark(config.getRemark());
            if (config.getApiKey() != null && !config.getApiKey().isBlank()) {
                exist.setApiKey(config.getApiKey());
            }
            exist.setUpdateUserId(loginId);
            exist.setUpdateTime(new Date());
            updateById(exist);
        }
        modelManager.invalidate();
        return SaResult.ok().setData(config.getId());
    }

    @Override
    public SaResult delete(Long id) {
        Integer projectId = requireCurrentProjectId();
        AiConfig config = id == null ? null : getById(id);
        requireInCurrentProject(config, projectId);
        removeById(id);
        modelManager.invalidate();
        return SaResult.ok("删除成功");
    }

    @Override
    public SaResult setDefault(Long id) {
        Integer projectId = requireCurrentProjectId();
        AiConfig config = id == null ? null : getById(id);
        requireInCurrentProject(config, projectId);
        // 同项目同类型互斥：清掉其他默认后置位
        LambdaUpdateWrapper<AiConfig> clear = new LambdaUpdateWrapper<>();
        clear.ne(AiConfig::getId, config.getId())
                .eq(AiConfig::getProjectId, projectId)
                .eq(AiConfig::getConfigType, config.getConfigType())
                .set(AiConfig::getIsDefault, 0);
        update(clear);
        config.setIsDefault(1);
        updateById(config);
        modelManager.invalidate();
        return SaResult.ok("设置成功");
    }

    @Override
    public String testConnection(AiConfig config) {
        if (config != null && (config.getApiKey() == null || config.getApiKey().isBlank()) && config.getId() != null) {
            config.setApiKey(getCurrentProjectApiKey(config.getId()));
        }
        validateForTest(config);
        return doTestConnection(config);
    }

    @Override
    public String getCurrentProjectApiKey(Long id) {
        Integer projectId = requireCurrentProjectId();
        AiConfig config = id == null ? null : getById(id);
        return requireInCurrentProject(config, projectId).getApiKey();
    }

    private void verifyBeforeSave(AiConfig config, AiConfig exist) {
        AiConfig probe = new AiConfig();
        probe.setConfigType(config.getConfigType());
        probe.setBaseUrl(config.getBaseUrl());
        probe.setModelName(config.getModelName());
        probe.setThinkingMode(config.getThinkingMode());
        probe.setApiKey(config.getApiKey() != null && !config.getApiKey().isBlank()
                ? config.getApiKey()
                : (exist != null ? exist.getApiKey() : null));
        try {
            doTestConnection(probe);
        } catch (BusinessException e) {
            throw new BusinessException("保存前验证未通过，未保存：" + e.getMessage());
        }
    }

    private String doTestConnection(AiConfig config) {
        try {
            if ("EMBEDDING".equals(config.getConfigType())) {
                float[] vector = modelManager.buildEmbeddingModel(config).embed("连通测试");
                return "向量维度：" + vector.length;
            }
            String reply = ChatClient.create(modelManager.buildChatModel(config))
                    .prompt("请回复：连通")
                    .call()
                    .content();
            return reply == null || reply.isEmpty() ? "连接成功" : reply;
        } catch (Exception e) {
            String detail = e.getMessage() != null && !e.getMessage().isBlank()
                    ? e.getMessage()
                    : e.getClass().getSimpleName();
            throw new BusinessException("模型调用失败：" + detail);
        }
    }

    private void validateForTest(AiConfig config) {
        if (config == null) {
            throw new BusinessException("配置不能为空");
        }
        if (config.getBaseUrl() == null || config.getBaseUrl().isBlank()) {
            throw new BusinessException("模型端点不能为空");
        }
        if (config.getModelName() == null || config.getModelName().isBlank()) {
            throw new BusinessException("模型名不能为空");
        }
        if (!"CHAT".equals(config.getConfigType()) && !"EMBEDDING".equals(config.getConfigType())) {
            throw new BusinessException("配置类型只支持 CHAT / EMBEDDING");
        }
        if (config.getApiKey() == null || config.getApiKey().isBlank()) {
            throw new BusinessException("API Key 不能为空");
        }
    }

    private Integer requireCurrentProjectId() {
        Integer projectId = ProjectContextHolder.getProjectId();
        if (projectId == null) {
            throw new BusinessException("缺少项目上下文（X-Project-Id）");
        }
        return projectId;
    }

    private AiConfig requireInCurrentProject(AiConfig config, Integer projectId) {
        if (config == null) {
            throw new BusinessException("配置不存在");
        }
        if (!projectId.equals(config.getProjectId())) {
            throw new BusinessException("无权操作该项目数据");
        }
        return config;
    }

    private void validate(AiConfig config) {
        if (config == null) {
            throw new BusinessException("配置不能为空");
        }
        if (config.getBaseUrl() == null || config.getBaseUrl().isBlank()) {
            throw new BusinessException("模型端点不能为空");
        }
        if (config.getModelName() == null || config.getModelName().isBlank()) {
            throw new BusinessException("模型名不能为空");
        }
        if (!"CHAT".equals(config.getConfigType()) && !"EMBEDDING".equals(config.getConfigType())) {
            throw new BusinessException("配置类型只支持 CHAT / EMBEDDING");
        }
        if (config.getId() == null && (config.getApiKey() == null || config.getApiKey().isBlank())) {
            throw new BusinessException("新增配置必须填写 API Key");
        }
    }

    /** 打码展示：仅保留前 4 位，其余以 * 代替 */
    private static String maskApiKey(String apiKey) {
        if (apiKey == null || apiKey.isEmpty()) {
            return "";
        }
        if (apiKey.length() <= 4) {
            return "****";
        }
        return apiKey.substring(0, 4) + "****";
    }

    private boolean noDefaultInScope(Integer projectId, String configType) {
        LambdaQueryWrapper<AiConfig> qw = new LambdaQueryWrapper<>();
        qw.eq(AiConfig::getProjectId, projectId)
                .eq(AiConfig::getConfigType, configType)
                .eq(AiConfig::getIsDefault, 1);
        return count(qw) == 0;
    }
}
