package com.mokatest.platform.demos.ai.heal;

import com.mokatest.platform.demos.ai.config.ModelManager;
import com.mokatest.platform.demos.ai.service.AiUsageRecorder;
import com.mokatest.platform.demos.debug.TestExecutionContext;
import com.mokatest.platform.demos.domain.ui.Element;
import com.mokatest.platform.demos.domain.ui.LocatorCandidate;
import com.mokatest.platform.demos.domain.ui.Scene;
import com.mokatest.platform.demos.domain.ui.dto.ElementDTO;
import com.mokatest.platform.demos.domain.ui.uiEnum.StepType;
import com.mokatest.platform.demos.mapper.SceneMapper;
import com.mokatest.platform.demos.mapper.TestStepMapper;
import com.mokatest.platform.demos.step.abstractStep.AbstractNecessaryElementTestStep;
import com.microsoft.playwright.Frame;
import com.microsoft.playwright.Locator;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LiveCrossFrameContinuationTest {

    private static class DummyStep extends AbstractNecessaryElementTestStep {
        DummyStep(ElementDTO dto, int id, String name) {
            super(dto);
            setId(id);
            setStepName(name);
            setStepType(StepType.KEYBOARD);
        }

        @Override
        public com.mokatest.platform.demos.result.StepResult doExecute(TestExecutionContext context) {
            return context.getCurrentStepResult();
        }
    }

    private static ElementDTO cssDto(String css) {
        ElementDTO dto = new ElementDTO();
        dto.setLocatorSource("CUSTOM");
        Element el = new Element();
        el.setLocatorType("CSS");
        el.setLocatorValue(css);
        LocatorCandidate c = new LocatorCandidate();
        c.setType("CSS");
        c.setValue(css);
        el.setLocatorChain(List.of(c));
        dto.setCustomLocator(el);
        return dto;
    }

    private AiLocatorHealService service(FramePatchService fps, LocatorHealProposalStore store) {
        return new AiLocatorHealService(mock(ModelManager.class), mock(AiUsageRecorder.class),
                mock(TestStepMapper.class), mock(SceneMapper.class), fps, store);
    }

    @Test
    void lookaheadKeepsIframeForNextInsideStepThenRestoresOriginalFrameForOutsideStep() {
        Frame targetFrame = mock(Frame.class);
        Frame originalMain = mock(Frame.class);
        Locator pwdLoc = mock(Locator.class);
        Locator outsideLoc = mock(Locator.class);
        Locator outsideMainLoc = mock(Locator.class);
        when(targetFrame.locator("#pwd")).thenReturn(pwdLoc);
        when(pwdLoc.count()).thenReturn(1);
        when(pwdLoc.first()).thenReturn(pwdLoc);
        when(pwdLoc.isVisible()).thenReturn(true);
        when(targetFrame.locator("#outside-submit")).thenReturn(outsideLoc);
        when(outsideLoc.count()).thenReturn(0);
        when(originalMain.locator("#outside-submit")).thenReturn(outsideMainLoc);
        when(outsideMainLoc.count()).thenReturn(1);
        when(outsideMainLoc.first()).thenReturn(outsideMainLoc);
        when(outsideMainLoc.isVisible()).thenReturn(true);

        LocatorHealProposalStore store = new LocatorHealProposalStore();
        LocatorHealProposalStore.Proposal p = baseProposal("prop-1");
        store.save(p);

        FramePatchService fps = mock(FramePatchService.class);
        AiLocatorHealService svc = service(fps, store);

        AiRuntimeFrameContext rc = baseRuntime(20, "prop-1");
        rc.setTargetFrame(targetFrame);
        rc.setRestoreFrame(originalMain);
        TestExecutionContext ctx = baseContext(rc, targetFrame, successResult());
        when(ctx.getCurrentFrame()).thenReturn(targetFrame);

        // 1) #pwd 在目标 iframe 内命中 -> 留在 iframe；执行成功后才计入覆盖范围
        DummyStep nextIn = new DummyStep(cssDto("#pwd"), 21, "输入密码");
        svc.onStepAboutToExecute(ctx, nextIn);
        verify(ctx, never()).setCurrentFrame(any());
        assertEquals(Integer.valueOf(20), p.getBoundaryAfterStepId(), "未执行完成前不提前扩大覆盖边界");
        svc.onStepFinished(ctx, nextIn);
        assertEquals(List.of(21), rc.getCoveredStepIds());
        assertEquals(Integer.valueOf(21), p.getBoundaryAfterStepId());

        // 2) #outside-submit 在目标 iframe 不命中、但在原外层 main 明确命中 -> 确定在外层，切回并结束跟踪
        DummyStep nextOut = new DummyStep(cssDto("#outside-submit"), 22, "点击外部按钮");
        svc.onStepAboutToExecute(ctx, nextOut);
        verify(ctx).setCurrentFrame(originalMain);
        assertFalse(rc.isActive());
        assertEquals(Integer.valueOf(21), p.getBoundaryAfterStepId(), "EXIT 放在步骤 21 后、步骤 22 前");
        verify(fps, times(2)).prepareImmediatePreview(p);
    }

    @Test
    void brokenInnerLocatorDoesNotCausePrematureExitAndExistingIframeExitIsReused() {
        Frame targetFrame = mock(Frame.class);
        Frame originalMain = mock(Frame.class);
        Locator brokenInTarget = mock(Locator.class);
        Locator brokenInMain = mock(Locator.class);
        when(targetFrame.locator("221312312313123")).thenReturn(brokenInTarget);
        when(brokenInTarget.count()).thenReturn(0);
        when(originalMain.locator("221312312313123")).thenReturn(brokenInMain);
        when(brokenInMain.count()).thenReturn(0);

        LocatorHealProposalStore store = new LocatorHealProposalStore();
        LocatorHealProposalStore.Proposal p = baseProposal("prop-broken");
        store.save(p);

        FramePatchService fps = mock(FramePatchService.class);
        AiLocatorHealService svc = service(fps, store);

        AiRuntimeFrameContext rc = baseRuntime(13, "prop-broken");
        rc.setTargetFrame(targetFrame);
        rc.setRestoreFrame(originalMain);
        TestExecutionContext ctx = baseContext(rc, targetFrame, successResult());

        // 步骤 17 登录按钮定位改坏了（两个上下文都不命中）-> 不退出，留在目标 iframe 交其自愈
        DummyStep loginBroken = new DummyStep(cssDto("221312312313123"), 17, "点击登录");
        svc.onStepAboutToExecute(ctx, loginBroken);
        verify(ctx, never()).setCurrentFrame(any());
        assertTrue(rc.isActive(), "坏定位不能作为切出 iframe 的依据");

        // 登录按钮在目标 iframe 内自愈成功 -> 并入同一 iframe 覆盖块
        svc.onStepFinished(ctx, loginBroken);
        assertEquals(List.of(17), rc.getCoveredStepIds());
        assertEquals(Integer.valueOf(17), p.getBoundaryAfterStepId());

        // 再往下遇到场景原有的 IFRAME EXIT -> 复用原退出，补丁不再生成新退出步骤
        com.mokatest.platform.demos.step.stepImpl.IframeStep existingExit =
                new com.mokatest.platform.demos.step.stepImpl.IframeStep(
                        com.mokatest.platform.demos.domain.ui.uiEnum.iframe.SwitchIframeType.EXIT,
                        null, null, null, null, null);
        existingExit.setId(19);
        existingExit.setStepType(StepType.IFRAME);
        existingExit.setStepName("退出 iframe 框架");
        svc.onStepAboutToExecute(ctx, existingExit);

        assertFalse(rc.isActive());
        assertTrue(rc.isReuseExistingExit());
        assertTrue(p.isReuseExistingExit());
        assertEquals(Integer.valueOf(17), p.getBoundaryAfterStepId());
        verify(ctx, never()).setCurrentFrame(any());
    }

    @Test
    void secondCrossFrameJumpAggregatesIntoSameProposalAndExtendsBoundary() {
        Frame frameA = mock(Frame.class);
        Frame frameB = mock(Frame.class);
        Frame mainFrame = mock(Frame.class);
        Locator bLoc = mock(Locator.class);
        when(frameB.locator("#btnB")).thenReturn(bLoc);
        when(bLoc.count()).thenReturn(1);
        when(bLoc.first()).thenReturn(bLoc);
        when(bLoc.isVisible()).thenReturn(true);

        LocatorCandidate iframeA = new LocatorCandidate();
        iframeA.setType("CSS");
        iframeA.setValue("iframe#A");
        LocatorCandidate iframeB = new LocatorCandidate();
        iframeB.setType("CSS");
        iframeB.setValue("iframe#B");

        FrameLeg leg0 = new FrameLeg(13, List.of(iframeA), "ACTION_ELEMENT", "element",
                null, null, "输入账号", null);
        AiRuntimeFrameContext rc = baseRuntime(13, "prop-multi");
        rc.setTargetFrame(frameA);
        rc.setRestoreFrame(mainFrame);
        rc.setLegs(new ArrayList<>(List.of(leg0)));

        LocatorHealProposalStore store = new LocatorHealProposalStore();
        LocatorHealProposalStore.Proposal p = baseProposal("prop-multi");
        p.setStepId(13);
        p.setCurrentRootChain(new ArrayList<>());
        p.setTargetRootChain(List.of(iframeA));
        p.setFrameLegs(new ArrayList<>(List.of(leg0)));
        store.save(p);

        FramePatchService fps = mock(FramePatchService.class);
        AiLocatorHealService svc = service(fps, store);

        TestExecutionContext ctx = mock(TestExecutionContext.class);
        when(ctx.getAiRuntimeFrameContext()).thenReturn(rc);
        when(ctx.getCurrentFrame()).thenReturn(frameB);
        when(ctx.getCurrentCommonStepResult()).thenReturn(successResult());

        LocatorCandidate innerB = new LocatorCandidate();
        innerB.setType("CSS");
        innerB.setValue("#btnB");
        HealModels.VerifiedCandidate chosenB = new HealModels.VerifiedCandidate(
                innerB, frameB, bLoc, "F2", List.of(iframeB), "ok", false);
        HealModels.HealPlan plan = new HealModels.HealPlan();
        plan.setCrossFrameCandidates(new ArrayList<>(List.of(chosenB)));

        HealModels.HealRequest req17 = HealModels.HealRequest.builder()
                .stepId(17).stepName("点击确定").targetType("ACTION_ELEMENT").elementField("element")
                .oldChain(List.of(innerB)).build();

        svc.onLiveCrossFrameSucceeded(ctx, req17, plan, chosenB, frameA);

        assertSame(p, store.get("prop-multi"), "二次跨 Frame 跳转不新建第二个 Proposal");
        assertSame(rc, ctx.getAiRuntimeFrameContext(), "继续复用原运行时跟踪器");
        assertEquals(2, rc.getLegs().size());
        assertEquals(2, p.getFrameLegs().size());
        assertEquals(Integer.valueOf(13), p.getStepId(), "聚合补丁锚点仍是第一段起点步骤 13");
        assertEquals(frameB, rc.getTargetFrame(), "当前目标 Frame 已切换到第二段的 frameB");
        verify(fps, never()).submitVerification(any());

        DummyStep step17 = new DummyStep(cssDto("#btnB"), 17, "点击确定");
        svc.onStepAboutToExecute(ctx, step17);
        svc.onStepFinished(ctx, step17);
        assertTrue(rc.getCoveredStepIds().contains(17), "第二段起点步骤在 frameB 跑通后计入覆盖");
        assertEquals(Integer.valueOf(17), p.getBoundaryAfterStepId());
    }

    private LocatorHealProposalStore.Proposal baseProposal(String id) {
        LocatorHealProposalStore.Proposal p = new LocatorHealProposalStore.Proposal();
        p.setSuggestionId(id);
        p.setStatus("PENDING");
        p.setExpiresAt(System.currentTimeMillis() + 60000);
        p.setStepId(20);
        p.setBoundaryAfterStepId(20);
        return p;
    }

    private AiRuntimeFrameContext baseRuntime(int sourceId, String proposalId) {
        AiRuntimeFrameContext rc = new AiRuntimeFrameContext();
        rc.setSourceStepId(sourceId);
        rc.setProposalId(proposalId);
        rc.setCoveredStepIds(new ArrayList<>());
        rc.setActive(true);
        return rc;
    }

    private com.mokatest.platform.demos.result.BaseStepResult successResult() {
        com.mokatest.platform.demos.result.BaseStepResult b = new com.mokatest.platform.demos.result.BaseStepResult();
        b.setStatus(com.mokatest.platform.demos.domain.ui.uiEnum.StepExecutionType.SUCCESS);
        return b;
    }

    private TestExecutionContext baseContext(AiRuntimeFrameContext rc, Frame current,
                                             com.mokatest.platform.demos.result.BaseStepResult res) {
        TestExecutionContext ctx = mock(TestExecutionContext.class);
        when(ctx.getAiRuntimeFrameContext()).thenReturn(rc);
        when(ctx.getCurrentFrame()).thenReturn(current);
        when(ctx.getCurrentCommonStepResult()).thenReturn(res);
        return ctx;
    }

    @Test
    void liveCrossSuccessRegistersRuntimeContinuationWithoutStoppingExecution() {
        Frame targetFrame = mock(Frame.class);
        Frame failedMain = mock(Frame.class);
        LocatorCandidate chainItem = new LocatorCandidate();
        chainItem.setType("CSS");
        chainItem.setValue("iframe#login");
        HealModels.VerifiedCandidate chosen = new HealModels.VerifiedCandidate(
                chainItem, targetFrame, mock(Locator.class), "F1", List.of(chainItem), "ok", true);

        TestExecutionContext ctx = mock(TestExecutionContext.class);
        when(ctx.getScenarioId()).thenReturn(12);
        // 非 DebugSession（例如计划执行上下文）只注册运行时继续，不推 WS 提案
        FramePatchService fps = mock(FramePatchService.class);
        AiLocatorHealService svc = service(fps, new LocatorHealProposalStore());

        HealModels.HealRequest req = HealModels.HealRequest.builder().stepId(20).stepName("输入账号").build();
        HealModels.HealPlan plan = new HealModels.HealPlan();

        svc.onLiveCrossFrameSucceeded(ctx, req, plan, chosen, failedMain);

        org.mockito.ArgumentCaptor<AiRuntimeFrameContext> captor =
                org.mockito.ArgumentCaptor.forClass(AiRuntimeFrameContext.class);
        verify(ctx).setAiRuntimeFrameContext(captor.capture());
        AiRuntimeFrameContext runtime = captor.getValue();
        assertTrue(runtime.isActive());
        assertEquals(targetFrame, runtime.getTargetFrame());
        assertEquals(failedMain, runtime.getRestoreFrame());
        verify(ctx, never()).tryStopContextContineExecution();
    }
}
