package com.mokatest.platform.demos.ai.heal;

import com.mokatest.platform.demos.ai.config.ModelManager;
import com.mokatest.platform.demos.ai.service.AiUsageRecorder;
import com.mokatest.platform.demos.condation.ElementCondition;
import com.mokatest.platform.demos.config.ApplicationContextHolder;
import com.mokatest.platform.demos.debug.TestExecutionContext;
import com.mokatest.platform.demos.domain.ui.Element;
import com.mokatest.platform.demos.domain.ui.LocatorCandidate;
import com.mokatest.platform.demos.domain.ui.Scene;
import com.mokatest.platform.demos.domain.ui.dto.ElementDTO;
import com.mokatest.platform.demos.domain.ui.uiEnum.StepErrorHandleStrategy;
import com.mokatest.platform.demos.domain.ui.uiEnum.condation.AssertRelationship;
import com.mokatest.platform.demos.domain.ui.uiEnum.condation.AssertType;
import com.mokatest.platform.demos.mapper.SceneMapper;
import com.mokatest.platform.demos.mapper.TestStepMapper;
import com.mokatest.platform.demos.result.AssertResult;
import com.mokatest.platform.demos.result.BaseStepResult;
import com.mokatest.platform.demos.result.StepResult;
import com.mokatest.platform.demos.step.abstractStep.AbstractTestStep;
import com.mokatest.platform.demos.step.stepImpl.ClickStep;
import com.mokatest.platform.demos.domain.ui.uiEnum.click.ClickType;
import com.microsoft.playwright.Frame;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.TimeoutError;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ElementConditionHealTest {

    @AfterEach
    void tearDown() {
        ReflectionTestUtils.setField(ApplicationContextHolder.class, "applicationContext", null);
    }

    private record Harness(TestExecutionContext ctx, Frame frame, Locator oldLoc, Locator newLoc,
                           Element oldElement, ElementCondition condition, AtomicInteger modelCalls) {
    }

    private Harness setupAttributeCase(String newInputValue, String modelReplyJson) {
        Frame frame = mock(Frame.class);
        Page page = mock(Page.class);
        Locator body = mock(Locator.class);
        Locator oldLoc = mock(Locator.class);
        Locator newLoc = mock(Locator.class);

        when(frame.isDetached()).thenReturn(false);
        when(frame.locator("body")).thenReturn(body);
        when(body.ariaSnapshot(any(Locator.AriaSnapshotOptions.class))).thenReturn("- textbox \"数量\"");
        when(frame.locator("#old-input")).thenReturn(oldLoc);
        when(oldLoc.count()).thenReturn(0);
        when(oldLoc.inputValue()).thenThrow(new TimeoutError("Timeout waiting for locator #old-input"));
        when(frame.locator("#new-input")).thenReturn(newLoc);
        when(newLoc.count()).thenReturn(1);
        if (newInputValue != null) when(newLoc.inputValue()).thenReturn(newInputValue);

        TestExecutionContext ctx = mock(TestExecutionContext.class);
        when(ctx.getCurrentFrame()).thenReturn(frame);
        when(ctx.getCurrentPage()).thenReturn(page);
        when(ctx.getScenarioId()).thenReturn(5);
        when(ctx.getStepErrorHandleStrategy()).thenReturn(StepErrorHandleStrategy.STOP);
        when(ctx.isLocatorHealDisabled()).thenReturn(false);
        when(ctx.getPendingHealNotices()).thenReturn(new CopyOnWriteArrayList<>());
        when(ctx.getPendingTriageNotices()).thenReturn(new CopyOnWriteArrayList<>());
        when(ctx.getVariables()).thenReturn(new HashMap<>());

        ElementDTO elementDTO = new ElementDTO();
        elementDTO.setLocatorSource("CUSTOM");
        Element custom = new Element();
        custom.setLocatorType("CSS");
        custom.setLocatorValue("#old-input");
        custom.setElementName("数量输入框");
        elementDTO.setCustomLocator(custom);

        AbstractTestStep stepBean = new ClickStep(elementDTO, ClickType.SINGLE_CLICK);
        stepBean.setId(77);
        stepBean.setStepName("断言数量值");
        StepResult sr = new StepResult(stepBean);
        BaseStepResult base = new BaseStepResult();
        sr.setResult(base);
        when(ctx.getCurrentStepResult()).thenReturn(sr);
        when(ctx.getCurrentCommonStepResult()).thenReturn(base);

        LocatorCandidate oldCandidate = new LocatorCandidate();
        oldCandidate.setType("CSS");
        oldCandidate.setValue("#old-input");
        Element oldElement = new Element();
        oldElement.setElementName("数量输入框");
        oldElement.setLocatorType("CSS");
        oldElement.setLocatorValue("#old-input");
        oldElement.setLocatorChain(List.of(oldCandidate));

        ElementCondition condition = new ElementCondition();
        condition.setAssertType(AssertType.ELEMENT_ARRTRIBUTE);
        condition.setElement(oldElement);
        condition.setElementDTO(elementDTO);
        condition.setHealWritebackLocation("POST_ASSERT");
        condition.setAssertIndex(1);
        condition.setAttributeName("value");
        condition.setExpectedValue("42");
        condition.setAssertRelationship(AssertRelationship.EQUALS);

        AtomicInteger modelCalls = new AtomicInteger(0);
        AiLocatorHealService service = new AiLocatorHealService(mock(ModelManager.class), mock(AiUsageRecorder.class),
                mock(TestStepMapper.class), sceneMapperForProject(5, "1"), mock(FramePatchService.class),
                new LocatorHealProposalStore()) {
            @Override
            protected HealModels.ModelReply callModel(Integer projectId, String systemPrompt, String userPrompt) {
                modelCalls.incrementAndGet();
                return new HealModels.ModelReply(modelReplyJson, 10, 10, "fake", "stop", 20);
            }
        };
        ApplicationContext appCtx = mock(ApplicationContext.class);
        when(appCtx.getBean(AiLocatorHealService.class)).thenReturn(service);
        ReflectionTestUtils.setField(ApplicationContextHolder.class, "applicationContext", appCtx);

        return new Harness(ctx, frame, oldLoc, newLoc, oldElement, condition, modelCalls);
    }

    private SceneMapper sceneMapperForProject(Integer id, String projectId) {
        SceneMapper mapper = mock(SceneMapper.class);
        Scene s = new Scene();
        s.setProjectId(projectId);
        when(mapper.selectById(id)).thenReturn(s);
        return mapper;
    }

    @Test
    void attributeAssertionHealsByReplacingLocatorChainWithoutMutatingOriginal() {
        String reply = "{\"candidates\":[{\"type\":\"CSS\",\"value\":\"#new-input\",\"frameKey\":\"CURRENT\"}],\"diagnosis\":\"定位漂移\"}";
        Harness h = setupAttributeCase("42", reply);

        AssertResult result = h.condition().evaluate(h.ctx());
        assertTrue(result.getSuccess());
        assertEquals(1, h.modelCalls().get());
        assertEquals(1, h.ctx().getPendingHealNotices().size());
        assertEquals("ASSERT_ELEMENT", h.ctx().getPendingHealNotices().get(0).get("targetType"));
        assertEquals("POST_ASSERT", h.ctx().getPendingHealNotices().get(0).get("assertLocation"));
        assertEquals("#old-input", h.condition().getElement().getLocatorValue(), "原 Element 不应被就地修改");
        assertEquals("42", h.condition().getExpectedValue(), "断言预期值绝不修改");
    }

    @Test
    void candidatePassingVisibilityButWrongValueIsRejectedAndAssertionStaysFailed() {
        String reply = "{\"candidates\":[{\"type\":\"CSS\",\"value\":\"#new-input\",\"frameKey\":\"CURRENT\"}],\"diagnosis\":\"相似输入框\"}";
        Harness h = setupAttributeCase("99", reply);

        assertThrows(RuntimeException.class, () -> h.condition().evaluate(h.ctx()));
        assertTrue(h.ctx().getPendingHealNotices().isEmpty(), "断言比较为 false 时不能认定自愈成功");
        assertEquals("42", h.condition().getExpectedValue());
    }

    @Test
    void numberFormatMismatchDoesNotTriggerLocatorHeal() {
        String reply = "{\"candidates\":[{\"type\":\"CSS\",\"value\":\"#new-input\",\"frameKey\":\"CURRENT\"}]}";
        Harness h = setupAttributeCase("abc", reply);
        doReturn("abc").when(h.oldLoc()).inputValue();
        h.condition().setAssertRelationship(AssertRelationship.GT);

        assertThrows(RuntimeException.class, () -> h.condition().evaluate(h.ctx()));
        assertEquals(0, h.modelCalls().get(), "非数字属性值比较失败属于数据问题，不触发定位自愈");
    }

    @Test
    void elementExistAssertionNeverTriggersLocatorHeal() {
        String reply = "{\"candidates\":[{\"type\":\"CSS\",\"value\":\"#new-input\",\"frameKey\":\"CURRENT\"}]}";
        Harness h = setupAttributeCase("42", reply);
        h.condition().setAssertType(AssertType.ELEMENT_EXIST);
        when(h.oldLoc().first()).thenReturn(h.oldLoc());
        doThrow(new TimeoutError("not found")).when(h.oldLoc()).waitFor(any(Locator.WaitForOptions.class));

        AssertResult result = h.condition().evaluate(h.ctx());
        assertFalse(result.getSuccess());
        assertEquals(0, h.modelCalls().get());
    }
}
