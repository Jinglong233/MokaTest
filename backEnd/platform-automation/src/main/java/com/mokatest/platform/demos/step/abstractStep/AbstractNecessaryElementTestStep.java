package com.mokatest.platform.demos.step.abstractStep;

import com.mokatest.platform.demos.ai.heal.AiLocatorHealService;
import com.mokatest.platform.demos.ai.heal.HealModels;
import com.mokatest.platform.demos.config.ApplicationContextHolder;
import com.mokatest.platform.demos.debug.DebugSessionReloadException;
import com.mokatest.platform.demos.debug.TestExecutionContext;
import com.mokatest.platform.demos.domain.ui.Element;
import com.mokatest.platform.demos.domain.ui.LocatorCandidate;
import com.mokatest.platform.demos.domain.ui.dto.ElementDTO;
import com.mokatest.platform.demos.domain.ui.uiEnum.StepExecutionType;
import com.mokatest.platform.demos.domain.ui.uiEnum.StepType;
import com.mokatest.platform.demos.element.ElementProcessor;
import com.mokatest.platform.demos.result.BaseStepResult;
import com.mokatest.platform.demos.result.StepResult;
import com.microsoft.playwright.Frame;
import com.microsoft.playwright.Locator;
import lombok.extern.slf4j.Slf4j;

import java.util.List;

/**
 * @Author JingLong
 * @Description 需要元素的步骤
 * @Date 2025/10/16 20:14
 **/
@Slf4j
public abstract class AbstractNecessaryElementTestStep extends AbstractTestStep {
    protected ElementDTO element; // 操作元素

    private transient Locator overrideLocator;

    public AbstractNecessaryElementTestStep(ElementDTO element) {
        this.element = element;
    }

    protected Locator getLocator(TestExecutionContext context) {
        if (overrideLocator != null) {
            return overrideLocator;
        }
        ElementProcessor bean = ApplicationContextHolder.getBean(ElementProcessor.class);
        return bean.resolveLocator(context.getCurrentFrame(), element);
    }

    protected boolean isElementLocatorHealSupported() {
        return element != null;
    }

    public ElementDTO getElementForHeal() {
        return element;
    }

    protected String healActionDetail() {
        return "";
    }

    protected HealModels.VerificationMode healVerificationMode() {
        StepType type = getStepType();
        if (type == StepType.KEYBOARD) return HealModels.VerificationMode.INPUT;
        if (type == StepType.FILE_UPLOAD) return HealModels.VerificationMode.UPLOAD;
        if (type == StepType.CLICK) return HealModels.VerificationMode.CLICK;
        return HealModels.VerificationMode.DOM;
    }

    @Override
    protected StepResult executeMain(TestExecutionContext context) {
        try {
            return doExecute(context);
        } catch (Exception e) {
            if (!isElementLocatorHealSupported() || DebugSessionReloadException.isCausedBy(e)) throw e;
            AiLocatorHealService healService = getHealServiceOrNull();
            if (healService == null || !healService.isEnabled()) throw e;

            Element resolved;
            try {
                ElementProcessor processor = ApplicationContextHolder.getBean(ElementProcessor.class);
                resolved = processor.getElementLocator(element);
            } catch (Exception resolveEx) {
                throw e;
            }
            List<LocatorCandidate> oldChain = ElementProcessor.resolveChain(resolved);
            HealModels.HealRequest req = HealModels.HealRequest.builder()
                    .stepName(getStepName())
                    .stepId(getId())
                    .stepType(String.valueOf(getStepType()))
                    .elementDTO(element)
                    .resolvedElement(resolved)
                    .targetType("ACTION_ELEMENT")
                    .elementField("element")
                    .verificationMode(healVerificationMode())
                    .actionDetail(healActionDetail())
                    .oldChain(oldChain)
                    .build();

            HealModels.HealPlan plan = healService.tryAnalyze(context, req, e);
            if (plan != null) {
                List<HealModels.VerifiedCandidate> currentCandidates = plan.getCurrentFrameCandidates();
                int tryCount = Math.min(3, currentCandidates.size());
                for (int i = 0; i < tryCount; i++) {
                    HealModels.VerifiedCandidate candidate = currentCandidates.get(i);
                    overrideLocator = candidate.getLocator();
                    try {
                        BaseStepResult before = context.getCurrentCommonStepResult();
                        if (before != null) before.setStatus(StepExecutionType.SKIPPED);
                        StepResult retryResult = doExecute(context);
                        BaseStepResult after = context.getCurrentCommonStepResult();
                        if (after != null && after.getStatus() == StepExecutionType.SUCCESS) {
                            healService.recordHealedNotice(context, req, plan, candidate, currentCandidates,
                                    "LOCATOR_HEALED");
                            log.info("[AiHeal] 步骤[{}] 使用候选 {}={} 原地重试成功",
                                    getStepName(), candidate.getCandidate().getType(), candidate.getCandidate().getValue());
                            return retryResult;
                        }
                    } catch (Exception retryEx) {
                        if (DebugSessionReloadException.isCausedBy(retryEx)) throw retryEx;
                        log.info("[AiHeal] 步骤[{}] 第 {} 个候选重试未成功: {}", getStepName(), i + 1, retryEx.getMessage());
                    } finally {
                        overrideLocator = null;
                    }
                }

                // 跨 iframe 修复：在目标 Frame 现场重试原动作，成功则直接继续往下执行（不打断前端），仅失败才中断
                Frame failedFrame = context.getCurrentFrame();
                List<HealModels.VerifiedCandidate> crossCandidates = plan.getCrossFrameCandidates();
                if (crossCandidates != null && !crossCandidates.isEmpty()) {
                    int crossTry = Math.min(3, crossCandidates.size());
                    for (int i = 0; i < crossTry; i++) {
                        HealModels.VerifiedCandidate candidate = crossCandidates.get(i);
                        if (candidate.getFrame() == null || candidate.getFrame().isDetached()
                                || candidate.getFrame() == failedFrame) continue;
                        context.setCurrentFrame(candidate.getFrame());
                        overrideLocator = candidate.getLocator();
                        try {
                            BaseStepResult before = context.getCurrentCommonStepResult();
                            if (before != null) before.setStatus(StepExecutionType.SKIPPED);
                            StepResult crossResult = doExecute(context);
                            BaseStepResult afterCross = context.getCurrentCommonStepResult();
                            if (afterCross != null && afterCross.getStatus() == StepExecutionType.SUCCESS) {
                                healService.onLiveCrossFrameSucceeded(context, req, plan, candidate, failedFrame);
                                log.info("[AiHeal] 步骤[{}] 跨 iframe 现场重试成功，保持本次执行继续", getStepName());
                                return crossResult;
                            }
                        } catch (Exception crossEx) {
                            if (DebugSessionReloadException.isCausedBy(crossEx)) {
                                if (failedFrame != null && !failedFrame.isDetached()) context.setCurrentFrame(failedFrame);
                                throw crossEx;
                            }
                            log.info("[AiHeal] 步骤[{}] 跨 iframe 第 {} 个候选现场重试未成功: {}", getStepName(), i + 1, crossEx.getMessage());
                        } finally {
                            overrideLocator = null;
                        }
                    }
                    if (failedFrame != null && !failedFrame.isDetached()) context.setCurrentFrame(failedFrame);
                }
                if (plan.getDiagnosis() != null && !plan.getDiagnosis().isBlank()) {
                    healService.recordLocatorDiagnosisFailure(context, req, plan);
                    return context.getCurrentStepResult();
                }
            }
            throw e;
        }
    }

    private AiLocatorHealService getHealServiceOrNull() {
        try {
            return ApplicationContextHolder.getBean(AiLocatorHealService.class);
        } catch (Exception e) {
            return null;
        }
    }
}
