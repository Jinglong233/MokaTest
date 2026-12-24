package com.mokatest.platform.demos.step.abstractStep;

import com.mokatest.platform.demos.config.ApplicationContextHolder;
import com.mokatest.platform.demos.debug.TestExecutionContext;
import com.mokatest.platform.demos.domain.ui.dto.ElementDTO;
import com.mokatest.platform.demos.element.ElementProcessor;
import com.microsoft.playwright.Locator;

/**
 * @Author JingLong
 * @Description 需要元素的步骤
 * @Date 2025/10/16 20:14
 **/
public abstract class AbstractNecessaryElementTestStep extends AbstractTestStep {
    protected ElementDTO element; // 操作元素

    public AbstractNecessaryElementTestStep(ElementDTO element) {
        this.element = element;
    }


    protected Locator getLocator(TestExecutionContext context) {
        ElementProcessor bean = ApplicationContextHolder.getBean(ElementProcessor.class);
        // 定位链 fallback：按链逐个短超时只读探测，命中即用；全部失败返回主定位
        return bean.resolveLocator(context.getCurrentFrame(), element);
    }
}
