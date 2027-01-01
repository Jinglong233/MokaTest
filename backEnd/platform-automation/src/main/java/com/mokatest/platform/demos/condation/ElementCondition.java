package com.mokatest.platform.demos.condation;

import com.mokatest.platform.demos.ai.heal.AiLocatorHealService;
import com.mokatest.platform.demos.ai.heal.HealModels;
import com.mokatest.platform.demos.ai.heal.HealTriggerClassifier;
import com.mokatest.platform.demos.config.ApplicationContextHolder;
import com.mokatest.platform.demos.domain.ui.uiEnum.condation.AssertRelationship;
import com.mokatest.platform.demos.domain.ui.uiEnum.condation.AssertType;
import com.mokatest.platform.demos.domain.ui.uiEnum.element.ElementLocatorType;
import com.mokatest.platform.demos.debug.TestExecutionContext;
import com.mokatest.platform.demos.domain.ui.Element;
import com.mokatest.platform.demos.domain.ui.dto.ElementDTO;
import com.mokatest.platform.demos.element.ElementLocatorProcessor;
import com.mokatest.platform.demos.element.ElementProcessor;
import com.mokatest.platform.demos.result.AssertResult;
import com.mokatest.platform.demos.result.BaseStepResult;
import com.mokatest.platform.demos.step.abstractStep.AbstractTestStep;
import com.mokatest.platform.demos.util.VariableReplacer;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.WaitForSelectorState;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

@Data
public class ElementCondition implements TestCondition, Serializable {

    private static final long serialVersionUID = 7828789997160210398L;
    private AssertType assertType;
    private Element element;
    private String expectedValue;
    private String attributeName;
    private int timeout = 8000;
    private AssertRelationship assertRelationship;

    private ElementDTO elementDTO;
    private String healWritebackLocation;
    private Integer assertIndex;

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
                    boolean visible = waitState(resolveChainLocator(context, element), WaitForSelectorState.ATTACHED);
                    assertTip = String.format("定位类型：%s ，定位值：%s ，断言结果：%s", locatorType, locatorValue, visible ?
                            "元素存在" : "元素不存在");
                    assertResult.setSuccess(visible);
                    assertResult.setAssertTip(assertTip);
                }
                case ELEMENT_NOT_EXIST -> {
                    String locatorType = element.getLocatorType() != null ? element.getLocatorType().toString() : "UNKNOWN";
                    String locatorValue = String.valueOf(element.getLocatorValue());
                    boolean gone = waitState(resolveChainLocator(context, element), WaitForSelectorState.HIDDEN);
                    assertTip = String.format("定位类型：%s ，定位值：%s ，断言结果：%s", locatorType, locatorValue, !gone ?
                            "元素存在" : "元素不存在");
                    assertResult.setSuccess(gone);
                    assertResult.setAssertTip(assertTip);
                }
                case ELEMENT_ARRTRIBUTE -> {
                    try {
                        assertResult = evaluateAttribute(context, finalValue, element);
                    } catch (Exception attrError) {
                        assertResult = tryAttributeLocatorHeal(context, finalValue, attrError);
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

    private AssertResult evaluateAttribute(TestExecutionContext context, String finalValue, Element targetElement) {
        AssertResult assertResult = new AssertResult();
        assertResult.setAssertType(assertType.getName());
        Locator locator = resolveChainLocator(context, targetElement);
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
                assertResult.setSuccess(equals);
                assertResult.setAssertTip(String.format("元素属性值：%s，断言关系：%s，期望值：%s,断言结果：%s",
                        attribute, "相等", finalValue, equals ? "相等" : "不相等"));
            }
            case NOT_EQUALS -> {
                boolean equals = attribute.equals(finalValue);
                assertResult.setSuccess(!equals);
                assertResult.setAssertTip(String.format("元素属性值：%s，断言关系：%s，期望值：%s,断言结果：%s",
                        attribute, "不相等", finalValue, equals ? "相等" : "不相等"));
            }
            case CONTAINS -> {
                boolean contains = attribute.contains(finalValue);
                assertResult.setSuccess(contains);
                assertResult.setAssertTip(String.format("元素属性值：%s，断言关系：%s，期望值：%s,断言结果：%s",
                        attribute, "包含", finalValue, contains ? "包含" : "不包含"));
            }
            case NOT_CONTAINS -> {
                boolean contains = attribute.contains(finalValue);
                assertResult.setSuccess(!contains);
                assertResult.setAssertTip(String.format("元素属性值：%s，断言关系：%s，期望值：%s,断言结果：%s",
                        attribute, "不包含", finalValue, contains ? "包含" : "不包含"));
            }
            case GT -> {
                boolean b = Double.parseDouble(attribute) > Double.parseDouble(finalValue);
                assertResult.setSuccess(b);
                assertResult.setAssertTip(String.format("元素属性值：%s，断言关系：%s，期望值：%s,断言结果：%s",
                        attribute, "大于", finalValue, b ? "大于" : "不大于"));
            }
            case LT -> {
                boolean b = Double.parseDouble(attribute) < Double.parseDouble(finalValue);
                assertResult.setSuccess(b);
                assertResult.setAssertTip(String.format("元素属性值：%s，断言关系：%s，期望值：%s,断言结果：%s",
                        attribute, "小于", finalValue, b ? "小于" : "不小于"));
            }
            case GE -> {
                boolean b = Double.parseDouble(attribute) >= Double.parseDouble(finalValue);
                assertResult.setSuccess(b);
                assertResult.setAssertTip(String.format("元素属性值：%s，断言关系：%s，期望值：%s,断言结果：%s",
                        attribute, "大于等于", finalValue, b ? "大于等于" : "!大于等于"));
            }
            case LE -> {
                boolean b = Double.parseDouble(attribute) <= Double.parseDouble(finalValue);
                assertResult.setSuccess(b);
                assertResult.setAssertTip(String.format("元素属性值：%s，断言关系：%s，期望值：%s,断言结果：%s",
                        attribute, "小于等于", finalValue, b ? "小于等于" : "!小于等于"));
            }
            case REGULAR -> {
                boolean matches = attribute.matches(finalValue);
                assertResult.setSuccess(matches);
                assertResult.setAssertTip(String.format("元素属性值：%s，断言关系：%s，正则表达式：%s,断言结果：%s",
                        attribute, "正则匹配", finalValue, matches ? "匹配成功" : "匹配失败"));
            }
            default -> throw new RuntimeException("不支持的断言关系 ：" + assertRelationship);
        }
        return assertResult;
    }

    private AssertResult tryAttributeLocatorHeal(TestExecutionContext context, String finalValue, Exception attrError) {
        if (!HealTriggerClassifier.isAttributeLocatorFailure(attrError)
                || healWritebackLocation == null || elementDTO == null || element == null) {
            throw propagate(attrError);
        }
        AiLocatorHealService healService;
        try {
            healService = ApplicationContextHolder.getBean(AiLocatorHealService.class);
        } catch (Exception e) {
            throw propagate(attrError);
        }
        if (healService == null || !healService.isEnabled()) throw propagate(attrError);

        AbstractTestStep currentStep = context.getCurrentStepResult() != null
                ? context.getCurrentStepResult().getStep() : null;
        Integer stepId = currentStep != null ? currentStep.getId() : null;
        String stepName = currentStep != null ? currentStep.getStepName() : "元素属性断言";
        String stepType = currentStep != null ? String.valueOf(currentStep.getStepType()) : "ASSERT";

        HealModels.HealRequest req = HealModels.HealRequest.builder()
                .stepName(stepName)
                .stepId(stepId)
                .stepType(stepType)
                .elementDTO(elementDTO)
                .resolvedElement(element)
                .targetType("ASSERT_ELEMENT")
                .elementField("element")
                .assertLocation(healWritebackLocation)
                .assertIndex(assertIndex)
                .verificationMode(HealModels.VerificationMode.ASSERT_ATTR)
                .actionDetail("元素属性=" + attributeName + "，断言关系="
                        + (assertRelationship != null ? assertRelationship.name() : "") + "，预期值=" + expectedValue)
                .oldChain(ElementProcessor.resolveChain(element))
                .build();

        HealModels.HealPlan plan = healService.tryAnalyze(context, req, attrError);
        if (plan != null) {
            List<HealModels.VerifiedCandidate> candidates = plan.getCurrentFrameCandidates();
            int count = Math.min(3, candidates.size());
            for (int i = 0; i < count; i++) {
                HealModels.VerifiedCandidate candidate = candidates.get(i);
                try {
                    Element temp = new Element();
                    temp.setElementName(element.getElementName());
                    temp.setLocatorType(candidate.getCandidate().getType());
                    temp.setLocatorValue(candidate.getCandidate().getValue());
                    temp.setLocatorChain(List.of(candidate.getCandidate()));
                    AssertResult retryResult = evaluateAttribute(context, finalValue, temp);
                    if (Boolean.TRUE.equals(retryResult.getSuccess())) {
                        healService.recordHealedNotice(context, req, plan, candidate, candidates,
                                "ATTRIBUTE_ASSERT_HEALED");
                        return retryResult;
                    }
                } catch (Exception retryEx) {
                    // 继续尝试下一个已通过页面验证的候选
                }
            }
            boolean crossSubmitted = healService.submitCrossFramePatch(context, req, plan);
            if (crossSubmitted) {
                healService.recordCrossFramePatchPendingFailure(context, req, plan);
            } else if (plan.getDiagnosis() != null && !plan.getDiagnosis().isBlank()) {
                healService.recordLocatorDiagnosisFailure(context, req, plan);
                BaseStepResult common = context.getCurrentCommonStepResult();
                if (common != null) {
                    common.setTriageCategory("LOCATOR");
                    common.setTriageDetail(com.mokatest.platform.demos.ai.heal.HealJson.abbreviate(plan.getDiagnosis(), 2000));
                }
            }
        }
        throw propagate(attrError);
    }

    private RuntimeException propagate(Exception e) {
        return e instanceof RuntimeException re ? re : new RuntimeException(e);
    }

    private boolean waitState(Locator locator, WaitForSelectorState state) {
        try {
            locator.first().waitFor(new Locator.WaitForOptions().setState(state).setTimeout(timeout));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private Locator resolveChainLocator(TestExecutionContext context, Element targetElement) {
        try {
            return ElementProcessor.resolveLocator(context.getCurrentFrame(), targetElement);
        } catch (Exception e) {
            return getElementLocator(context,
                    ElementLocatorType.valueOf(targetElement.getLocatorType().toString().toUpperCase()),
                    targetElement.getLocatorValue());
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
