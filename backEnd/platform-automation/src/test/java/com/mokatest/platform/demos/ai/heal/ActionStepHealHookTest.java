package com.mokatest.platform.demos.ai.heal;

import com.mokatest.platform.demos.ai.config.ModelManager;
import com.mokatest.platform.demos.ai.service.AiUsageRecorder;
import com.mokatest.platform.demos.config.ApplicationContextHolder;
import com.mokatest.platform.demos.debug.TestExecutionContext;
import com.mokatest.platform.demos.domain.ui.Element;
import com.mokatest.platform.demos.domain.ui.LocatorCandidate;
import com.mokatest.platform.demos.domain.ui.Scene;
import com.mokatest.platform.demos.domain.ui.dto.ElementDTO;
import com.mokatest.platform.demos.domain.ui.uiEnum.StepErrorHandleStrategy;
import com.mokatest.platform.demos.domain.ui.uiEnum.StepExecutionType;
import com.mokatest.platform.demos.domain.ui.uiEnum.StepType;
import com.mokatest.platform.demos.domain.ui.uiEnum.keyboard.KeyboardInputType;
import com.mokatest.platform.demos.domain.ui.uiEnum.keyboard.KeyboardKey;
import com.mokatest.platform.demos.element.ElementProcessor;
import com.mokatest.platform.demos.mapper.ElementMapper;
import com.mokatest.platform.demos.mapper.SceneMapper;
import com.mokatest.platform.demos.mapper.TestStepMapper;
import com.mokatest.platform.demos.result.BaseStepResult;
import com.mokatest.platform.demos.result.StepResult;
import com.mokatest.platform.demos.step.abstractStep.AbstractNecessaryElementTestStep;
import com.mokatest.platform.demos.step.stepImpl.KeyboardStep;
import com.microsoft.playwright.Frame;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.TimeoutError;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ActionStepHealHookTest {

    @AfterEach
    void tearDown() {
        ReflectionTestUtils.setField(ApplicationContextHolder.class, "applicationContext", null);
    }

    private static class DummyActionStep extends AbstractNecessaryElementTestStep {
        DummyActionStep(ElementDTO element) {
            super(element);
            setId(31);
            setStepName("点击保存");
            setStepType(StepType.CLICK);
        }

        @Override
        protected StepResult doExecute(TestExecutionContext context) {
            getLocator(context).click();
            context.getCurrentCommonStepResult().setStatus(StepExecutionType.SUCCESS);
            return context.getCurrentStepResult();
        }

        StepResult runMain(TestExecutionContext context) {
            return executeMain(context);
        }
    }

    @Test
    void actionStepUsesVerifiedOverrideLocatorOnceAndClearsItAfterRetry() {
        Frame frame = mock(Frame.class);
        Page page = mock(Page.class);
        Locator body = mock(Locator.class);
        Locator oldLoc = mock(Locator.class);
        Locator newLoc = mock(Locator.class);
        when(frame.isDetached()).thenReturn(false);
        when(frame.locator("body")).thenReturn(body);
        when(body.ariaSnapshot(any(Locator.AriaSnapshotOptions.class))).thenReturn("- button \"确认保存\"");
        when(frame.locator("#old-save")).thenReturn(oldLoc);
        when(oldLoc.count()).thenReturn(0);
        doThrow(new TimeoutError("waiting for locator #old-save")).when(oldLoc).click();
        when(frame.locator(".new-save")).thenReturn(newLoc);
        when(newLoc.count()).thenReturn(1);
        when(newLoc.isVisible()).thenReturn(true);

        ElementDTO elementDTO = new ElementDTO();
        elementDTO.setLocatorSource("CUSTOM");
        Element custom = new Element();
        custom.setElementName("保存按钮");
        custom.setLocatorType("CSS");
        custom.setLocatorValue("#old-save");
        custom.setLocatorChain(List.of(loc("CSS", "#old-save")));
        elementDTO.setCustomLocator(custom);

        ElementProcessor elementProcessor = new ElementProcessor();
        ReflectionTestUtils.setField(elementProcessor, "elementMapper", mock(ElementMapper.class));
        ApplicationContext appCtx = mock(ApplicationContext.class);
        when(appCtx.getBean(ElementProcessor.class)).thenReturn(elementProcessor);

        SceneMapper sceneMapper = mock(SceneMapper.class);
        Scene scene = new Scene();
        scene.setProjectId("1");
        when(sceneMapper.selectById(9)).thenReturn(scene);

        AiLocatorHealService healService = new AiLocatorHealService(mock(ModelManager.class), mock(AiUsageRecorder.class),
                mock(TestStepMapper.class), sceneMapper, mock(FramePatchService.class), new LocatorHealProposalStore()) {
            @Override
            protected HealModels.ModelReply callModel(Integer projectId, String systemPrompt, String userPrompt) {
                return new HealModels.ModelReply(
                        "{\"candidates\":[{\"type\":\"CSS\",\"value\":\".new-save\",\"frameKey\":\"CURRENT\"}]}",
                        5, 5, "fake", "stop", 10);
            }
        };
        when(appCtx.getBean(AiLocatorHealService.class)).thenReturn(healService);
        ReflectionTestUtils.setField(ApplicationContextHolder.class, "applicationContext", appCtx);

        BaseStepResult base = new BaseStepResult();
        StepResult stepResult = new StepResult(new DummyActionStep(elementDTO));
        stepResult.setResult(base);
        TestExecutionContext ctx = mock(TestExecutionContext.class);
        when(ctx.getCurrentFrame()).thenReturn(frame);
        when(ctx.getCurrentPage()).thenReturn(page);
        when(ctx.getScenarioId()).thenReturn(9);
        when(ctx.getStepErrorHandleStrategy()).thenReturn(StepErrorHandleStrategy.STOP);
        when(ctx.getCurrentStepResult()).thenReturn(stepResult);
        when(ctx.getCurrentCommonStepResult()).thenReturn(base);
        when(ctx.getPendingHealNotices()).thenReturn(new CopyOnWriteArrayList<>());
        when(ctx.getPendingTriageNotices()).thenReturn(new CopyOnWriteArrayList<>());
        when(ctx.getVariables()).thenReturn(Map.of());

        DummyActionStep step = new DummyActionStep(elementDTO);
        step.setId(31);
        step.setStepName("点击保存");
        step.setStepType(StepType.CLICK);

        StepResult out = step.runMain(ctx);
        assertNotNull(out);
        verify(oldLoc, times(1)).click();
        verify(newLoc, times(1)).click();
        assertEquals(StepExecutionType.SUCCESS, base.getStatus());
        assertNull(ReflectionTestUtils.getField(step, "overrideLocator"), "重试后必须清理临时覆盖定位");
        assertEquals(1, ctx.getPendingHealNotices().size());
        assertEquals(elementDTO.getCustomLocator().getLocatorValue(), "#old-save", "原步骤 DTO 定位不被修改");
    }

    @Test
    void globalKeyboardKeyStepIsNotElementLocatorHealTarget() {
        ElementDTO dto = new ElementDTO();
        var normal = new KeyboardStep(dto, KeyboardInputType.NORMAL, null, "x", 0) {
            public boolean probe() { return isElementLocatorHealSupported(); }
        };
        assertTrue(normal.probe());

        var globalKey = new KeyboardStep(dto, KeyboardInputType.KEYBOARD, KeyboardKey.ENTER, null, 0) {
            public boolean probe() { return isElementLocatorHealSupported(); }
        };
        assertFalse(globalKey.probe());
    }

    private static LocatorCandidate loc(String type, String value) {
        LocatorCandidate c = new LocatorCandidate();
        c.setType(type);
        c.setValue(value);
        return c;
    }
}
