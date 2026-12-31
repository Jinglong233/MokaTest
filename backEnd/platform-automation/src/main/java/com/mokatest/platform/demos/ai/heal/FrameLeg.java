package com.mokatest.platform.demos.ai.heal;

import com.mokatest.platform.demos.domain.ui.LocatorCandidate;

import java.util.List;
import java.util.Map;

/**
 * 连续 iframe 自愈路径中的一段落点：startStepId 为第一个在该 Frame 上下文执行的步骤，
 * rootChain 为该 Frame 相对主页面的容器主定位链；frameIdentities 为该段每层真实 Frame 的稳定身份（LCA 比较用），
 * levelCandidates 为各层容器经验证的多候选定位链（元素 chain 回退用）；newChain 非空时更新起始步骤内层定位。
 */
public record FrameLeg(Integer startStepId, List<LocatorCandidate> rootChain,
                       String targetType, String elementField, String assertLocation, Integer assertIndex,
                       String fallbackName, List<Map<String, Object>> newChain,
                       List<String> frameIdentities, List<List<LocatorCandidate>> levelCandidates) {

    public FrameLeg(Integer startStepId, List<LocatorCandidate> rootChain,
                    String targetType, String elementField, String assertLocation, Integer assertIndex,
                    String fallbackName, List<Map<String, Object>> newChain) {
        this(startStepId, rootChain, targetType, elementField, assertLocation, assertIndex,
                fallbackName, newChain, null, null);
    }
}
