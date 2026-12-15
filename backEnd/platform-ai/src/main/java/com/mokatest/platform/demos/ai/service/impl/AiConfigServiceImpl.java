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
        Integer projectId = ProjectContextHolder.getProjectId();
        LambdaQueryWrapper<AiConfig> qw = new LambdaQueryWrapper<>();
        if (projectId != null) {
            qw.and(w -> w.isNull(AiConfig::getProjectId).or().eq(AiConfig::getProjectId, projectId));
        } else {
            qw.isNull(AiConfig::getProjectId);
        }
        qw.orderByAsc(AiConfig::getConfigType)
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
        int loginId = StpUtil.getLoginIdAsInt();
        if (config.getId() == null) {
            config.setCreateUserId(loginId);
            config.setCreateTime(new Date());
            if (config.getIsDefault() == null) {
                config.setIsDefault(0);
            }
            // 范围内尚无默认配置时，新增自动成为默认
            if (config.getIsDefault() == 1 || noDefaultInScope(config.getProjectId(), config.getConfigType())) {
                config.setIsDefault(1);
            }
            save(config);
        } else {
            AiConfig exist = getById(config.getId());
            if (exist == null) {
                throw new BusinessException("配置不存在");
            }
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
        if (id == null || getById(id) == null) {
            throw new BusinessException("配置不存在");
        }
        removeById(id);
        modelManager.invalidate();
        return SaResult.ok("删除成功");
    }

    @Override
    public SaResult setDefault(Long id) {
        AiConfig config = id == null ? null : getById(id);
        if (config == null) {
            throw new BusinessException("配置不存在");
        }
        // 同范围互斥：清掉其他默认后置位
        LambdaUpdateWrapper<AiConfig> clear = new LambdaUpdateWrapper<>();
        clear.ne(AiConfig::getId, config.getId())
                .eq(AiConfig::getConfigType, config.getConfigType())
                .set(AiConfig::getIsDefault, 0);
        if (config.getProjectId() == null) {
            clear.isNull(AiConfig::getProjectId);
        } else {
            clear.eq(AiConfig::getProjectId, config.getProjectId());
        }
        update(clear);
        config.setIsDefault(1);
        updateById(config);
        modelManager.invalidate();
        return SaResult.ok("设置成功");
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
        qw.eq(AiConfig::getConfigType, configType)
                .eq(AiConfig::getIsDefault, 1);
        if (projectId == null) {
            qw.isNull(AiConfig::getProjectId);
        } else {
            qw.eq(AiConfig::getProjectId, projectId);
        }
        return count(qw) == 0;
    }
}
