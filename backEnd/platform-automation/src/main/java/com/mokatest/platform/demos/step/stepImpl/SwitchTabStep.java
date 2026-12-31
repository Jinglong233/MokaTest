package com.mokatest.platform.demos.step.stepImpl;

import com.mokatest.platform.demos.domain.ui.uiEnum.StepExecutionType;
import com.mokatest.platform.demos.domain.ui.uiEnum.browser.SwitchTabMode;
import com.mokatest.platform.demos.debug.TestExecutionContext;
import com.mokatest.platform.demos.result.StepResult;
import com.mokatest.platform.demos.step.abstractStep.AbstractTestStep;
import com.microsoft.playwright.PlaywrightException;


/**
 * @Author JingLong
 * @Description 切换tab
 * @Date 2025/8/30 17:22
 **/
public class SwitchTabStep extends AbstractTestStep {

    private SwitchTabMode switchTabMode;
    private Integer customIndex;

    public SwitchTabStep(SwitchTabMode switchTabMode, Integer customIndex) {
        this.switchTabMode = switchTabMode;
        this.customIndex = customIndex;
    }

    @Override
    public StepResult doExecute(TestExecutionContext context) {
        StepResult result = context.getCurrentStepResult();

        int size = context.getAllPages().size();
        int targetIndex = -1;
        switch (switchTabMode) {
            case FIRST -> targetIndex = size > 0 ? 0 : -1;
            case LAST -> {
                int i = context.getCurrentPageIndex().get();
                targetIndex = i - 1 >= 0 ? i - 1 : -1;
            }
            case NEXT -> {
                int i = context.getCurrentPageIndex().get();
                targetIndex = i + 1 < size ? i + 1 : -1;
            }
            case END -> targetIndex = size - 1;
            case CUSTOM_INDEX -> {
                if (customIndex != null && customIndex >= 0 && customIndex < size) {
                    targetIndex = customIndex;
                } else {
                    throw new PlaywrightException("索引为" + customIndex + "的页面不存在");
                }
            }
        }
        if (targetIndex >= 0 && targetIndex < size) {
            context.switchToPage(targetIndex);
        }
        if (context.getCurrentPage() != null) {
            // 切换页签之后，需要重置当前的iframe
            context.setCurrentFrame(context.getCurrentPage().mainFrame());
        }
        context.getCurrentCommonStepResult().setStatus(StepExecutionType.SUCCESS);

        return result;
    }
}