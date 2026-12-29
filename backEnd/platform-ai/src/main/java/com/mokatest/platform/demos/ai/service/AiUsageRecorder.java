package com.mokatest.platform.demos.ai.service;

import com.mokatest.platform.demos.ai.domain.AiUsageLog;
import com.mokatest.platform.demos.ai.mapper.AiUsageLogMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Date;

/**
 * AI 调用用量记录。失败只告警，不影响生成主链路。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AiUsageRecorder {

    public static final String SCENE_AGENT_CHAT = "AGENT_CHAT";
    public static final String SCENE_CASE_GEN_POINTS = "CASE_GEN_POINTS";
    public static final String SCENE_CASE_GEN_CASES = "CASE_GEN_CASES";
    public static final String SCENE_REQUIREMENT_REVIEW = "REQUIREMENT_REVIEW";
    public static final String SCENE_API_CASE_GEN = "API_CASE_GEN";
    public static final String SCENE_UI_LOCATOR_HEAL = "UI_LOCATOR_HEAL";

    private final AiUsageLogMapper usageLogMapper;

    public void record(Integer projectId, Integer teamId, Integer userId, String scene,
                       String modelName, Integer inputTokens, Integer outputTokens,
                       String finishReason, long durationMs, boolean success,
                       String errorMsg, String promptSummary) {
        try {
            AiUsageLog logRow = new AiUsageLog();
            logRow.setProjectId(projectId);
            logRow.setTeamId(teamId);
            logRow.setUserId(userId);
            logRow.setScene(scene);
            logRow.setModelName(modelName);
            logRow.setInputTokens(inputTokens);
            logRow.setOutputTokens(outputTokens);
            if (inputTokens != null || outputTokens != null) {
                logRow.setTokens((inputTokens == null ? 0 : inputTokens) + (outputTokens == null ? 0 : outputTokens));
            }
            logRow.setFinishReason(finishReason);
            logRow.setDurationMs(durationMs > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) durationMs);
            logRow.setSuccess(success ? 1 : 0);
            logRow.setErrorMsg(truncate(errorMsg, 1000));
            logRow.setPromptSummary(truncate(promptSummary, 500));
            logRow.setCreateTime(new Date());
            usageLogMapper.insert(logRow);
        } catch (Exception e) {
            log.warn("AI 用量日志写入失败: {}", e.getMessage());
        }
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
