package com.mokatest.platform.demos.ai.heal;

import com.microsoft.playwright.Frame;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 跨 iframe 现场自愈成功后的运行时上下文跟踪器（仅内存，不落库）：
 * 当前失败步在目标 iframe 内重试成功后保持执行，后续步骤执行前逐步做只读前瞻探测：
 * 仍在该 iframe 内则继续往下跑并扩展覆盖边界；不在则自动切回原 Frame 并结束跟踪。
 */
@Data
public class AiRuntimeFrameContext {

    private Frame targetFrame;
    private Frame restoreFrame;
    private Integer sourceStepId;
    private String proposalId;
    private volatile boolean active = true;
    private List<Integer> coveredStepIds = new ArrayList<>();
    // 遇到场景已有 IFRAME EXIT 步骤时置 true：复用原退出步骤，补丁不再额外生成退出步骤
    private volatile boolean reuseExistingExit = false;
    private Integer lastCheckedStepId;
    private boolean lastStepStartedInTargetFrame;
    private List<FrameLeg> legs = new ArrayList<>();
    private List<com.mokatest.platform.demos.domain.ui.LocatorCandidate> endCurrentRootChain;
    private List<String> endCurrentIdentities;
}
