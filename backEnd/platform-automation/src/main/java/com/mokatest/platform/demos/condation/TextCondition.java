package com.mokatest.platform.demos.condation;

import com.mokatest.platform.demos.domain.ui.uiEnum.condation.AssertType;
import com.mokatest.platform.demos.debug.TestExecutionContext;
import com.mokatest.platform.demos.result.AssertResult;
import com.mokatest.platform.demos.util.VariableReplacer;
import com.microsoft.playwright.Frame;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.WaitForSelectorState;
import lombok.Data;

import java.io.Serializable;


/**
 * 文本条件
 */
@Data
public class TextCondition implements TestCondition, Serializable {


    private static final long serialVersionUID = -5898121481291730569L;
    /**
     * 断言类型
     */
    private AssertType assertType;

    /**
     * 断言文本
     */
    private String assertText;

    public TextCondition(AssertType assertType, String assertText) {
        this.assertType = assertType;
        this.assertText = assertText;
    }

    @Override
    public AssertResult evaluate(TestExecutionContext context) {
        try {
            String assertTip = "";
            // 统一替换：先变量后函数，二者可混用
            String finalValue = VariableReplacer.replace(assertText, context.getVariables());

            Frame currentFrame = context.getCurrentFrame();
            AssertResult assertResult = new AssertResult();
            assertResult.setAssertType(assertType.getName());
            Locator locator = currentFrame.getByText(finalValue).first();
            switch (assertType) {
                case TEXT_EXIST -> {
                    boolean visible = waitState(locator, WaitForSelectorState.ATTACHED);
                    assertTip = String.format("断言类型：%s，断言文本：%s，断言结果：%s", "文本存在", finalValue, visible ?
                            "文本存在" : "文本不存在");
                    assertResult.setAssertTip(assertTip);
                    assertResult.setSuccess(visible);
                }
                case TEXT_NOT_EXIST -> {
                    boolean gone = waitState(locator, WaitForSelectorState.HIDDEN);
                    assertTip = String.format("断言类型：%s，断言文本：%s，断言结果：%s", "文本不存在", finalValue, !gone ?
                            "文本存在" : "文本不存在");
                    assertResult.setAssertTip(assertTip);
                    assertResult.setSuccess(gone);
                }
                default -> throw new RuntimeException("不支持的文本断言类型：" + finalValue);
            }
            return assertResult;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private boolean waitState(Locator locator, WaitForSelectorState state) {
        try {
            locator.waitFor(new Locator.WaitForOptions().setState(state).setTimeout(8000));
            return true;
        } catch (Exception e) {
            return false;
        }
    }


    @Override
    public String getType() {
        return "text";
    }
}
