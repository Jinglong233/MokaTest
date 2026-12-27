package com.mokatest.platform.demos.condation;

import com.mokatest.platform.demos.domain.ui.uiEnum.condation.AssertRelationship;
import com.mokatest.platform.demos.domain.ui.uiEnum.condation.AssertType;
import com.mokatest.platform.demos.domain.ui.uiEnum.element.ElementLocatorType;
import com.mokatest.platform.demos.debug.TestExecutionContext;
import com.mokatest.platform.demos.domain.ui.Element;
import com.mokatest.platform.demos.element.ElementLocatorProcessor;
import com.mokatest.platform.demos.element.ElementProcessor;
import com.mokatest.platform.demos.result.AssertResult;
import com.mokatest.platform.demos.util.VariableReplacer;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.WaitForSelectorState;
import lombok.Data;

import java.io.Serializable;

@Data
public class ElementCondition implements TestCondition, Serializable {


    private static final long serialVersionUID = 7828789997160210398L;
    /**
     * 断言类型
     */
    private AssertType assertType;
    private Element element;
    private String expectedValue;
    private String attributeName;
    private int timeout = 8000; // 默认超时8秒

    private AssertRelationship assertRelationship;


    public ElementCondition() {
    }

    @Override
    public AssertResult evaluate(TestExecutionContext context) {
        try {
            String finalValue = expectedValue;

            if (expectedValue != null && !"".equals(expectedValue)) {
                finalValue = VariableReplacer.replace(expectedValue, context.getVariables());
            }
            finalValue = finalValue == null ? "" : finalValue;
            String assertTip;
            AssertResult assertResult = new AssertResult();
            assertResult.setAssertType(assertType.getName());
            switch (assertType) {
                case ELEMENT_EXIST -> {
                    String locatorType = element.getLocatorType() != null ? element.getLocatorType().toString() : "UNKNOWN";
                    String locatorValue = String.valueOf(element.getLocatorValue());
                    boolean visible = waitState(resolveChainLocator(context), WaitForSelectorState.ATTACHED);
                    assertTip = String.format("定位类型：%s ，定位值：%s ，断言结果：%s", locatorType, locatorValue, visible ?
                            "元素存在" : "元素不存在");
                    assertResult.setSuccess(visible);
                    assertResult.setAssertTip(assertTip);
                }
                case ELEMENT_NOT_EXIST -> {
                    String locatorType = element.getLocatorType() != null ? element.getLocatorType().toString() : "UNKNOWN";
                    String locatorValue = String.valueOf(element.getLocatorValue());
                    boolean gone = waitState(resolveChainLocator(context), WaitForSelectorState.HIDDEN);
                    assertTip = String.format("定位类型：%s ，定位值：%s ，断言结果：%s", locatorType, locatorValue, !gone ?
                            "元素存在" : "元素不存在");
                    assertResult.setSuccess(gone);
                    assertResult.setAssertTip(assertTip);
                }
                case ELEMENT_ARRTRIBUTE -> {
                    Locator locator = resolveChainLocator(context);
                    String rawAttribute;
                    if (attributeName == null || "TEXT".equalsIgnoreCase(attributeName)) {
                        rawAttribute = locator.innerText();
                    } else if ("value".equalsIgnoreCase(attributeName)) {
                        rawAttribute = locator.inputValue();
                    } else {
                        rawAttribute = locator.getAttribute(attributeName);
                    }
                    final String attribute = rawAttribute == null ? "" : rawAttribute;
                    assertResult.setAssertRelationship(assertRelationship.name());
                    switch (assertRelationship) {
                        case EQUALS -> {
                            boolean equals = attribute.equals(finalValue);
                            assertTip = String.format("元素属性值：%s，断言关系：%s，期望值：%s,断言结果：%s", attribute, "相等",
                                    finalValue, equals ? "相等" : "不相等");
                            assertResult.setSuccess(equals);
                            assertResult.setAssertTip(assertTip);
                        }
                        case NOT_EQUALS -> {
                            boolean equals = attribute.equals(finalValue);
                            assertTip = String.format("元素属性值：%s，断言关系：%s，期望值：%s,断言结果：%s", attribute, "不相等",
                                    finalValue, equals ? "相等" : "不相等");
                            assertResult.setSuccess(!equals);
                            assertResult.setAssertTip(assertTip);
                        }
                        case CONTAINS -> {
                            boolean contains = attribute.contains(finalValue);
                            assertTip = String.format("元素属性值：%s，断言关系：%s，期望值：%s,断言结果：%s", attribute, "包含",
                                    finalValue, contains ? "包含" : "不包含");
                            assertResult.setSuccess(contains);
                            assertResult.setAssertTip(assertTip);
                        }
                        case NOT_CONTAINS -> {
                            boolean contains = attribute.contains(finalValue);
                            assertTip = String.format("元素属性值：%s，断言关系：%s，期望值：%s,断言结果：%s", attribute, "不包含",
                                    finalValue, contains ? "包含" : "不包含");
                            assertResult.setSuccess(!contains);
                            assertResult.setAssertTip(assertTip);
                        }
                        case GT -> {
                            boolean b = Double.parseDouble(attribute) > Double.parseDouble(finalValue);
                            assertTip = String.format("元素属性值：%s，断言关系：%s，期望值：%s,断言结果：%s", attribute, "大于",
                                    finalValue, b ? "大于" : "不大于");
                            assertResult.setSuccess(b);
                            assertResult.setAssertTip(assertTip);
                        }
                        case LT -> {
                            boolean b = Double.parseDouble(attribute) < Double.parseDouble(finalValue);
                            assertTip = String.format("元素属性值：%s，断言关系：%s，期望值：%s,断言结果：%s", attribute, "小于",
                                    finalValue, b ? "小于" : "不小于");
                            assertResult.setSuccess(b);
                            assertResult.setAssertTip(assertTip);
                        }
                        case GE -> {
                            boolean b = Double.parseDouble(attribute) >= Double.parseDouble(finalValue);
                            assertTip = String.format("元素属性值：%s，断言关系：%s，期望值：%s,断言结果：%s", attribute, "大于等于",
                                    finalValue, b ? "大于等于" : "!大于等于");
                            assertResult.setSuccess(b);
                            assertResult.setAssertTip(assertTip);
                        }
                        case LE -> {
                            boolean b = Double.parseDouble(attribute) <= Double.parseDouble(finalValue);
                            assertTip = String.format("元素属性值：%s，断言关系：%s，期望值：%s,断言结果：%s", attribute, "小于等于",
                                    finalValue, b ? "小于等于" : "!小于等于");
                            assertResult.setSuccess(b);
                            assertResult.setAssertTip(assertTip);
                        }
                        case REGULAR -> {
                            boolean matches = attribute.matches(finalValue);
                            assertTip = String.format("元素属性值：%s，断言关系：%s，正则表达式：%s,断言结果：%s", attribute, "正则匹配",
                                    finalValue, matches ? "匹配成功" : "匹配失败");
                            assertResult.setSuccess(matches);
                            assertResult.setAssertTip(assertTip);
                        }
                        default -> throw new RuntimeException("不支持的断言关系 ：" + assertRelationship);
                    }
                }
                default -> throw new RuntimeException("不支持的断言类型：" + assertType);
            }
            return assertResult;
        } catch (Exception e) {
            String msg = e.getMessage() != null ? e.getMessage() : "";
            if (msg.contains("not a node set") || msg.contains("is not a valid") || msg.contains("SyntaxError")) {
                throw new RuntimeException(String.format("元素定位表达式非法（定位类型：%s，定位值：%s），请检查定位值",
                        element != null && element.getLocatorType() != null ? element.getLocatorType() : "未知",
                        element != null ? element.getLocatorValue() : "未知"), e);
            }
            throw new RuntimeException(e);
        }
    }

    private boolean waitState(Locator locator, WaitForSelectorState state) {
        try {
            locator.first().waitFor(new Locator.WaitForOptions().setState(state).setTimeout(timeout));
            return true;
        } catch (Exception e) {
            return false;
        }
    }


    /**
     * 优先走定位链 fallback 解析；链解析失败时回退旧单定位构建（保留 TEXT 精确 / TEXT_CONTAINS 分支兜底）
     */
    private Locator resolveChainLocator(TestExecutionContext context) {
        try {
            return ElementProcessor.resolveLocator(context.getCurrentFrame(), element);
        } catch (Exception e) {
            return getElementLocator(context,
                    ElementLocatorType.valueOf(element.getLocatorType().toString().toUpperCase()),
                    element.getLocatorValue());
        }
    }


    private Locator getElementLocator(TestExecutionContext context, ElementLocatorType locatorType, String value) {
        switch (locatorType) {
            case XPATH -> {
                return context.getCurrentFrame().locator(String.format("xpath=%s", value.replaceFirst("^xpath=", "")));
            }
            case TEXT -> {
                return context.getCurrentFrame().getByText(value,
                        new com.microsoft.playwright.Frame.GetByTextOptions().setExact(true));
            }
            case TEXT_CONTAINS -> {
                return context.getCurrentFrame().getByText(value);
            }
            case PLACEHOLDER -> {
                return context.getCurrentFrame().getByPlaceholder(value);
            }
            case TEST_ID -> {
                return context.getCurrentFrame().getByTestId(value);
            }
            case TITLE -> {
                return context.getCurrentFrame().getByTitle(value);
            }
            case ALT -> {
                return context.getCurrentFrame().getByAltText(value);
            }
            case LABEL -> {
                return context.getCurrentFrame().getByLabel(value);
            }
            case ROLE -> {
                return ElementLocatorProcessor.process(context.getCurrentFrame(), ElementLocatorType.ROLE, value);
            }
            case CSS -> {
                return context.getCurrentFrame().locator(value);
            }
            default -> throw new RuntimeException("不支持的定位类型 ：" + locatorType);
        }
    }


    @Override
    public String getType() {
        return "element";
    }
}
