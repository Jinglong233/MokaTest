package com.mokatest.platform.demos.step.stepImpl;

import com.mokatest.platform.demos.domain.ui.uiEnum.StepExecutionType;
import com.mokatest.platform.demos.domain.ui.uiEnum.iframe.SwitchIframeType;
import com.mokatest.platform.demos.config.ApplicationContextHolder;
import com.mokatest.platform.demos.debug.TestExecutionContext;
import com.mokatest.platform.demos.domain.ui.dto.ElementDTO;
import com.mokatest.platform.demos.element.ElementProcessor;
import com.mokatest.platform.demos.exception.BusinessException;
import com.mokatest.platform.demos.result.StepResult;
import com.mokatest.platform.demos.step.abstractStep.AbstractTestStep;
import com.microsoft.playwright.Frame;
import com.microsoft.playwright.Locator;

import java.util.List;

/**
 * @Author JingLong
 * @Description iframe框架切换步骤
 * @Date 2025/8/22 16:19
 **/
public class IframeStep extends AbstractTestStep {

    private SwitchIframeType switchIframeType;
    private ElementDTO element;
    private String url;
    private String iframeName;
    private Integer iframeIndex;
    private String iframeId;
    private transient Locator overrideLocator;

    public ElementDTO getElementForHeal() {
        return element;
    }

    public boolean isExitSwitchForHeal() {
        return switchIframeType == SwitchIframeType.EXIT;
    }

    public IframeStep(SwitchIframeType switchIframeType, ElementDTO element, String url, String iframeName,
                      Integer iframeIndex, String iframeId) {
        this.switchIframeType = switchIframeType;
        this.element = element;
        this.url = url;
        this.iframeName = iframeName;
        this.iframeIndex = iframeIndex;
        this.iframeId = iframeId;
    }

    @Override
    public StepResult doExecute(TestExecutionContext context) {
        StepResult result = context.getCurrentStepResult();
        switch (switchIframeType) {
            case ID -> {
                if (iframeId == null || iframeId.isBlank()) throw new BusinessException("iframe ID 不能为空");
                Frame frame = context.getCurrentPage().frame(iframeId);
                if (frame == null) {
                    frame = frameByElement(context, "iframe[id=\"" + escapeAttr(iframeId) + "\"]");
                }
                applyFrame(context, frame, "id=" + iframeId);
            }
            case NAME -> {
                if (iframeName == null || iframeName.isBlank()) throw new BusinessException("iframe name 不能为空");
                Frame frame = context.getCurrentPage().frame(iframeName);
                if (frame == null) {
                    frame = frameByElement(context, "iframe[name=\"" + escapeAttr(iframeName) + "\"]");
                }
                applyFrame(context, frame, "name=" + iframeName);
            }
            case INDEX -> {
                List<Frame> frames = context.getCurrentPage().frames();
                int idx = iframeIndex == null ? -1 : iframeIndex;
                if (idx < 1 || idx >= frames.size()) {
                    throw new BusinessException("iframe 索引越界：" + idx + "（主页面之外共有 " + Math.max(0, frames.size() - 1) + " 个 iframe，从 1 开始计数）");
                }
                context.setCurrentFrame(frames.get(idx));
            }
            case EXIT -> {
                Frame cur = context.getCurrentFrame();
                Frame parent = cur != null ? cur.parentFrame() : null;
                context.setCurrentFrame(parent != null ? parent : context.getCurrentPage().mainFrame());
            }
            case URL -> {
                Frame frame = context.getCurrentPage().frameByUrl(url);
                if (frame == null && url != null) {
                    for (Frame f : context.getCurrentPage().frames()) {
                        if (f.parentFrame() != null && f.url() != null && f.url().contains(url)) {
                            frame = f;
                            break;
                        }
                    }
                }
                applyFrame(context, frame, "url=" + url);
            }
            case ELEMENT -> {
                ElementProcessor bean = ApplicationContextHolder.getBean(ElementProcessor.class);
                Locator locator = overrideLocator != null
                        ? overrideLocator : bean.resolveLocator(context.getCurrentFrame(), element).first();
                locator.waitFor();
                var handle = locator.elementHandle();
                Frame frame = handle != null ? handle.contentFrame() : null;
                int retries = 0;
                while (frame == null && retries < 50) {
                    sleepQuietly(200);
                    try {
                        handle = locator.elementHandle();
                        frame = handle != null ? handle.contentFrame() : null;
                    } catch (Exception ignored) {
                    }
                    retries++;
                }
                applyFrame(context, frame, "定位元素对应 iframe");
            }
        }
        context.getCurrentCommonStepResult().setStatus(StepExecutionType.SUCCESS);
        return result;
    }

    @Override
    protected StepResult executeMain(TestExecutionContext context) {
        try {
            return doExecute(context);
        } catch (Exception e) {
            if (switchIframeType != SwitchIframeType.ELEMENT || element == null
                    || com.mokatest.platform.demos.debug.DebugSessionReloadException.isCausedBy(e)) {
                throw e;
            }
            com.mokatest.platform.demos.ai.heal.AiLocatorHealService healService = null;
            try {
                healService = ApplicationContextHolder.getBean(com.mokatest.platform.demos.ai.heal.AiLocatorHealService.class);
            } catch (Exception ignored) {
            }
            if (healService == null || !healService.isEnabled()) throw e;

            com.mokatest.platform.demos.domain.ui.Element resolved;
            try {
                ElementProcessor processor = ApplicationContextHolder.getBean(ElementProcessor.class);
                resolved = processor.getElementLocator(element);
            } catch (Exception resolveEx) {
                throw e;
            }
            com.mokatest.platform.demos.ai.heal.HealModels.HealRequest req =
                    com.mokatest.platform.demos.ai.heal.HealModels.HealRequest.builder()
                            .stepName(getStepName())
                            .stepId(getId())
                            .stepType("IFRAME")
                            .elementDTO(element)
                            .resolvedElement(resolved)
                            .targetType("IFRAME_ELEMENT")
                            .elementField("element")
                            .verificationMode(com.mokatest.platform.demos.ai.heal.HealModels.VerificationMode.IFRAME)
                            .actionDetail("定位 iframe 框架容器元素，切入后应能拿到 contentFrame")
                            .oldChain(ElementProcessor.resolveChain(resolved))
                            .build();
            com.mokatest.platform.demos.ai.heal.HealModels.HealPlan plan = healService.tryAnalyze(context, req, e);
            if (plan != null) {
                java.util.List<com.mokatest.platform.demos.ai.heal.HealModels.VerifiedCandidate> candidates =
                        plan.getCurrentFrameCandidates();
                int count = Math.min(3, candidates.size());
                for (int i = 0; i < count; i++) {
                    com.mokatest.platform.demos.ai.heal.HealModels.VerifiedCandidate candidate = candidates.get(i);
                    overrideLocator = candidate.getLocator();
                    try {
                        if (context.getCurrentCommonStepResult() != null) {
                            context.getCurrentCommonStepResult().setStatus(StepExecutionType.SKIPPED);
                        }
                        StepResult retryResult = doExecute(context);
                        if (context.getCurrentCommonStepResult() != null
                                && context.getCurrentCommonStepResult().getStatus() == StepExecutionType.SUCCESS) {
                            healService.recordHealedNotice(context, req, plan, candidate, candidates, "LOCATOR_HEALED");
                            return retryResult;
                        }
                    } catch (Exception retryEx) {
                        if (com.mokatest.platform.demos.debug.DebugSessionReloadException.isCausedBy(retryEx)) {
                            throw retryEx;
                        }
                    } finally {
                        overrideLocator = null;
                    }
                }
                if (plan.getDiagnosis() != null && !plan.getDiagnosis().isBlank()) {
                    healService.recordLocatorDiagnosisFailure(context, req, plan);
                    return context.getCurrentStepResult();
                }
            }
            throw e;
        }
    }

    private static Frame frameByElement(TestExecutionContext context, String selector) {
        Locator loc = context.getCurrentFrame().locator(selector).first();
        loc.waitFor(new Locator.WaitForOptions().setTimeout(5000));
        var handle = loc.elementHandle(new Locator.ElementHandleOptions().setTimeout(5000));
        return handle == null ? null : handle.contentFrame();
    }

    private static void applyFrame(TestExecutionContext context, Frame frame, String desc) {
        if (frame == null || frame.isDetached()) {
            throw new BusinessException("IFRAME 切换失败：未找到可用框架（" + desc + "）");
        }
        context.setCurrentFrame(frame);
    }

    private static String escapeAttr(String v) {
        return v.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
