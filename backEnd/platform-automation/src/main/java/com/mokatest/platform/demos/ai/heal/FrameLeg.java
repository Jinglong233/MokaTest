package com.mokatest.platform.demos.ai.heal;

import com.mokatest.platform.demos.domain.ui.LocatorCandidate;

import java.util.List;
import java.util.Map;

/**
 * 连续 iframe 自愈路径中的一段落点：startStepId 为第一个在该 Frame 上下文执行的步骤，
 * rootChain 为该 Frame 相对主页面的容器定位链；newChain 非空时同时更新 startStepId 步骤的内层定位。
 */
public record FrameLeg(Integer startStepId, List<LocatorCandidate> rootChain,
                       String targetType, String elementField, String assertLocation, Integer assertIndex,
                       String fallbackName, List<Map<String, Object>> newChain) {
}
