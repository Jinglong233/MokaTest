package com.mokatest.platform.demos.ai.heal;

import com.mokatest.platform.demos.debug.TestExecutionContext;
import com.mokatest.platform.demos.domain.ui.LocatorCandidate;
import com.mokatest.platform.demos.domain.ui.uiEnum.StepErrorHandleStrategy;
import com.microsoft.playwright.Frame;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.TimeoutError;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class HealTriggerClassifierTest {

    private LocatorCandidate candidate(String type, String value) {
        LocatorCandidate c = new LocatorCandidate();
        c.setType(type);
        c.setValue(value);
        return c;
    }

    @Test
    void classifiesTimeoutStrictModeAndExcludesConfigAndNumberErrors() {
        assertTrue(HealTriggerClassifier.isActionLocatorFailure(
                new TimeoutError("locator.click: Timeout 3000ms exceeded"), false));
        assertTrue(HealTriggerClassifier.isActionLocatorFailure(
                new RuntimeException("Error: strict mode violation: locator resolved to 2 elements"), false));
        assertFalse(HealTriggerClassifier.isActionLocatorFailure(new RuntimeException("网络请求失败"), false));
        assertFalse(HealTriggerClassifier.isActionLocatorFailure(
                new TimeoutError("locator.click: Timeout 30000ms exceeded. waiting for navigation until \"load\""), false));

        assertTrue(HealTriggerClassifier.isAttributeLocatorFailure(
                new RuntimeException("包装", new TimeoutError("waiting for locator"))));
        assertFalse(HealTriggerClassifier.isAttributeLocatorFailure(
                new RuntimeException("包装", new NumberFormatException("For input string: abc"))));
    }

    @Test
    void iframeBusinessFailureOnlyTriggersIframeMode() {
        RuntimeException e = new RuntimeException("IFRAME 切换失败：未找到可用框架");
        assertTrue(HealTriggerClassifier.isActionLocatorFailure(e, true));
        assertFalse(HealTriggerClassifier.isActionLocatorFailure(e, false));
    }

    @Test
    void oldChainStillPresentSkipsHealOnlyWhenUniqueAndNotMultiMatch() {
        Frame frame = mock(Frame.class);
        Locator single = mock(Locator.class);
        when(single.count()).thenReturn(1);
        when(frame.locator("#exists")).thenReturn(single);

        assertTrue(HealTriggerClassifier.oldChainStillPresent(frame, List.of(candidate("CSS", "#exists"))));

        Locator missing = mock(Locator.class);
        when(missing.count()).thenReturn(0);
        when(frame.locator("#missing")).thenReturn(missing);
        assertFalse(HealTriggerClassifier.oldChainStillPresent(frame, List.of(candidate("CSS", "#missing"))));

        Locator multi = mock(Locator.class);
        when(multi.count()).thenReturn(3);
        when(frame.locator(".many")).thenReturn(multi);
        assertFalse(HealTriggerClassifier.oldChainStillPresent(frame, List.of(candidate("CSS", ".many"))));
    }

    @Test
    void ignoresHealDisabledIgnoreStrategyAndDetachedFrame() {
        TestExecutionContext ctx = mock(TestExecutionContext.class);
        when(ctx.isLocatorHealDisabled()).thenReturn(false);
        when(ctx.getStepErrorHandleStrategy()).thenReturn(StepErrorHandleStrategy.STOP);
        Frame frame = mock(Frame.class);
        when(frame.isDetached()).thenReturn(false);
        Page page = mock(Page.class);
        when(page.isClosed()).thenReturn(false);
        when(ctx.getCurrentFrame()).thenReturn(frame);
        when(ctx.getCurrentPage()).thenReturn(page);
        assertTrue(HealTriggerClassifier.canAttemptInContext(ctx));

        when(ctx.getStepErrorHandleStrategy()).thenReturn(StepErrorHandleStrategy.IGNORE);
        assertFalse(HealTriggerClassifier.canAttemptInContext(ctx));

        when(ctx.getStepErrorHandleStrategy()).thenReturn(StepErrorHandleStrategy.STOP);
        when(ctx.isLocatorHealDisabled()).thenReturn(true);
        assertFalse(HealTriggerClassifier.canAttemptInContext(ctx));

        when(ctx.isLocatorHealDisabled()).thenReturn(false);
        when(frame.isDetached()).thenReturn(true);
        assertFalse(HealTriggerClassifier.canAttemptInContext(ctx));
    }
}
