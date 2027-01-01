package com.mokatest.platform.demos.ai.heal;

import com.mokatest.platform.demos.debug.DebugSessionReloadException;
import com.mokatest.platform.demos.debug.TestExecutionContext;
import com.mokatest.platform.demos.domain.ui.LocatorCandidate;
import com.mokatest.platform.demos.domain.ui.uiEnum.StepErrorHandleStrategy;
import com.mokatest.platform.demos.element.ElementProcessor;
import com.microsoft.playwright.Frame;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.TimeoutError;

import java.util.List;
import java.util.Locale;

public final class HealTriggerClassifier {

    private HealTriggerClassifier() {
    }

    public static boolean canAttemptInContext(TestExecutionContext context) {
        if (context == null || context.isLocatorHealDisabled()) return false;
        if (context.getStepErrorHandleStrategy() == StepErrorHandleStrategy.IGNORE) return false;
        Frame frame = context.getCurrentFrame();
        if (frame == null || frame.isDetached()) return false;
        return context.getCurrentPage() == null || !context.getCurrentPage().isClosed();
    }

    public static boolean isActionLocatorFailure(Throwable error, boolean iframeMode) {
        if (error == null || DebugSessionReloadException.isCausedBy(error)) return false;
        for (Throwable t = error; t != null; t = t.getCause()) {
            String msg = t.getMessage();
            if (msg != null) {
                String lower = msg.toLowerCase(Locale.ROOT);
                if (lower.contains("waiting for navigation") || lower.contains("navigating to")
                        || lower.contains("page.goto")) {
                    return false;
                }
            }
            if (t instanceof TimeoutError) return true;
            if (t instanceof NumberFormatException) return false;
            if (msg != null) {
                String lower = msg.toLowerCase(Locale.ROOT);
                if (lower.contains("waiting for locator") || lower.contains("strict mode violation")) {
                    return true;
                }
                if (iframeMode && msg.contains("IFRAME 切换失败")) {
                    return true;
                }
            }
            if (t.getCause() == t) break;
        }
        return false;
    }

    public static boolean isAttributeLocatorFailure(Throwable error) {
        if (error == null || DebugSessionReloadException.isCausedBy(error)) return false;
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof NumberFormatException) return false;
            if (t instanceof TimeoutError) return true;
            String msg = t.getMessage();
            if (msg != null) {
                String lower = msg.toLowerCase(Locale.ROOT);
                if (lower.contains("strict mode violation") || lower.contains("waiting for locator")) {
                    return true;
                }
            }
            if (t.getCause() == t) break;
        }
        return false;
    }

    /**
     * 动作步骤预检：旧链候选仍能在当前 DOM 找到（且无多匹配收窄场景）时，说明不是定位漂移，
     * 而是遮挡/loading/disabled/隐藏或导航超时，不换定位去点别的元素。
     */
    public static boolean oldChainStillPresent(Frame frame, List<LocatorCandidate> oldChain) {
        if (frame == null || oldChain == null || oldChain.isEmpty()) return false;
        boolean anySingle = false;
        for (LocatorCandidate candidate : oldChain) {
            if (candidate == null || HealJson.isBlank(candidate.getType()) || HealJson.isBlank(candidate.getValue())) {
                continue;
            }
            try {
                Locator locator = ElementProcessor.buildCandidateLocator(frame, candidate);
                int count = locator.count();
                if (count > 1) return false;
                if (count == 1) anySingle = true;
            } catch (Exception ignored) {
            }
        }
        return anySingle;
    }
}
