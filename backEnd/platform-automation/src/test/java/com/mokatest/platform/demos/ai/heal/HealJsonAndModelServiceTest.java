package com.mokatest.platform.demos.ai.heal;

import com.mokatest.platform.demos.ai.config.ModelManager;
import com.mokatest.platform.demos.ai.service.AiUsageRecorder;
import com.mokatest.platform.demos.debug.TestExecutionContext;
import com.mokatest.platform.demos.domain.ui.Element;
import com.mokatest.platform.demos.domain.ui.LocatorCandidate;
import com.mokatest.platform.demos.domain.ui.Scene;
import com.mokatest.platform.demos.domain.ui.TestStep;
import com.mokatest.platform.demos.domain.ui.dto.ElementDTO;
import com.mokatest.platform.demos.domain.ui.uiEnum.StepErrorHandleStrategy;
import com.mokatest.platform.demos.mapper.SceneMapper;
import com.mokatest.platform.demos.mapper.TestStepMapper;
import com.microsoft.playwright.Frame;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class HealJsonAndModelServiceTest {

    @Test
    void mergeChainsKeepsNewFirstAndDedupesOldChain() {
        List<Map<String, Object>> merged = HealJson.mergeChains(
                List.of(Map.of("type", "role", "value", "button::新保存", "score", 95)),
                List.of(Map.of("type", "ROLE", "value", "button::新保存", "score", 30),
                        Map.of("type", "CSS", "value", ".save")));
        assertEquals(2, merged.size());
        assertEquals("ROLE", merged.get(0).get("type"));
        assertEquals(95.0, merged.get(0).get("score"));
        assertEquals("CSS", merged.get(1).get("type"));
    }

    @Test
    void locatorFingerprintIgnoresScoreAndKeyOrderButDetectsValueChange() {
        Map<String, Object> a = Map.of(
                "locatorSource", "CUSTOM",
                "customLocator", Map.of("locatorType", "css", "locatorValue", "#a", "locatorChain",
                        List.of(Map.of("type", "CSS", "value", "#a", "score", 95))),
                "locator", Map.of());
        Map<String, Object> b = Map.of(
                "locator", Map.of(),
                "customLocator", Map.of("locatorChain", List.of(Map.of("score", 10, "value", "#a", "type", "CSS")),
                        "locatorValue", "#a", "locatorType", "CSS"),
                "locatorSource", "custom");
        assertEquals(HealJson.locatorFingerprint(a), HealJson.locatorFingerprint(b));

        Map<String, Object> c = Map.of("locatorSource", "CUSTOM", "customLocator", Map.of(
                "locatorType", "CSS", "locatorValue", "#other"));
        assertNotEquals(HealJson.locatorFingerprint(a), HealJson.locatorFingerprint(c));
    }

    @Test
    void applyCustomChainWritesOnlyPostAssertTargetWithoutTouchingActionElement() {
        Map<String, Object> detail = HealJson.toMap("""
                {
                  "element": {"locatorSource":"CUSTOM","customLocator":{"locatorType":"ROLE","locatorValue":"button::主按钮"}},
                  "assertList": [
                    {"element":{"locatorSource":"CUSTOM","customLocator":{"locatorType":"TEXT","locatorValue":"甲"}}},
                    {"element":{"locatorSource":"LIBRARY","locator":{"id":88,"locatorType":"CSS","locatorValue":"#old"}}}
                  ]
                }
                """);
        ElementDtoPathSupport.applyCustomChainToTarget(detail, "ASSERT_ELEMENT", "element",
                "POST_ASSERT", 1, List.of(Map.of("type", "ROLE", "value", "textbox::新名称")), "名称输入框");

        Map<String, Object> after = HealJson.toMap(detail);
        Map<String, Object> actionEl = HealJson.toMap(after.get("element"));
        assertEquals("button::主按钮", HealJson.toMap(actionEl.get("customLocator")).get("locatorValue"));

        List<?> list = (List<?>) after.get("assertList");
        Map<String, Object> firstAssert = HealJson.toMap(HealJson.toMap(list.get(0)).get("element"));
        assertEquals("TEXT", HealJson.toMap(firstAssert.get("customLocator")).get("locatorType"));

        Map<String, Object> secondAssert = HealJson.toMap(HealJson.toMap(list.get(1)).get("element"));
        assertEquals("CUSTOM", secondAssert.get("locatorSource"));
        assertEquals("ROLE", HealJson.toMap(secondAssert.get("customLocator")).get("locatorType"));
        assertEquals("textbox::新名称", HealJson.toMap(secondAssert.get("customLocator")).get("locatorValue"));
    }

    @Test
    void modelOutputParserHandlesThinkFenceAndSalvagesTruncatedCandidates() {
        FramePatchService fps = mock(FramePatchService.class);
        AiLocatorHealService service = new AiLocatorHealService(mock(ModelManager.class), mock(AiUsageRecorder.class),
                mock(TestStepMapper.class), mock(SceneMapper.class), fps, new LocatorHealProposalStore());

        var parsed = service.parseModelOutput("<think>想一下 { a: 1 }</think>\n```json\n"
                + "{\"diagnosis\":\"按钮文案改了\",\"candidates\":[{\"type\":\"ROLE\",\"value\":\"button::新保存\"}]}```\n以上是结果");
        assertEquals("按钮文案改了", parsed.diagnosis());
        assertEquals(1, parsed.candidates().size());

        var salvaged = service.parseModelOutput("{\"candidates\":[{\"type\":\"CSS\",\"value\":\".ok\"}");
        assertEquals(1, salvaged.candidates().size());
        assertEquals(".ok", salvaged.candidates().get(0).spec().value());
    }

    @Test
    void userFacingDiagnosisNeverLeaksInternalFrameKeys() {
        AiLocatorHealService service = new AiLocatorHealService(mock(ModelManager.class), mock(AiUsageRecorder.class),
                mock(TestStepMapper.class), mock(SceneMapper.class), mock(FramePatchService.class),
                new LocatorHealProposalStore());
        String input = "手机号输入框不在当前 Frame，而在登录子 iframe(F1) 中，需先切换到 F1 再定位（CURRENT 编码 MF1 不变）。";
        String out = service.sanitizeUserFacingFrameRefs(input, Map.of("F1", "#login_frame"));
        assertFalse(out.contains("F1 中"), out);
        assertFalse(out.contains("F1）"), out);
        assertFalse(out.contains("（F1"), out);
        assertTrue(!out.contains("CURRENT"), out);
        assertTrue(out.contains("iframe(#login_frame)"), out);
        assertTrue(out.contains("MF1"), out);
        assertTrue(out.contains("当前 Frame"), out);

        var noticeStep = mock(com.mokatest.platform.demos.step.abstractStep.AbstractTestStep.class);
        TestExecutionContext ctx = mock(TestExecutionContext.class);
        var base = new com.mokatest.platform.demos.result.BaseStepResult();
        when(ctx.getCurrentCommonStepResult()).thenReturn(base);
        when(ctx.getPendingTriageNotices()).thenReturn(new java.util.concurrent.CopyOnWriteArrayList<>());
        HealModels.HealRequest req = HealModels.HealRequest.builder().stepId(13).stepName("输入 手机号输入框").build();
        HealModels.HealPlan plan = new HealModels.HealPlan();
        plan.setDiagnosis(out);
        service.recordCrossFramePatchPendingFailure(ctx, req, plan);
        assertEquals("LOCATOR", base.getTriageCategory());
        assertFalse(base.getTriageDetail().contains("iframe(F1)"), base.getTriageDetail());
        assertTrue(base.getErrorMessage().contains("AI 修复建议"), base.getErrorMessage());
    }

    @Test
    void callModelExplicitlyCarriesDefaultModelAndExtraBodyInPromptOptions() {
        ModelManager modelManager = mock(ModelManager.class);
        org.springframework.ai.openai.OpenAiChatModel chatModel = mock(org.springframework.ai.openai.OpenAiChatModel.class);
        when(modelManager.getChatModel(1)).thenReturn(chatModel);
        when(chatModel.getOptions()).thenReturn(org.springframework.ai.openai.OpenAiChatOptions.builder()
                .model("qwen4-max").extraBody(Map.of("enable_thinking", false)).build());

        org.springframework.ai.chat.model.ChatResponse fakeResponse = mock(org.springframework.ai.chat.model.ChatResponse.class);
        org.springframework.ai.chat.model.Generation gen = mock(org.springframework.ai.chat.model.Generation.class);
        org.springframework.ai.chat.messages.AssistantMessage out = mock(org.springframework.ai.chat.messages.AssistantMessage.class);
        when(out.getText()).thenReturn("{\"candidates\":[],\"diagnosis\":\"ok\"}");
        when(gen.getOutput()).thenReturn(out);
        when(fakeResponse.getResult()).thenReturn(gen);
        when(chatModel.call(any(org.springframework.ai.chat.prompt.Prompt.class))).thenAnswer(inv -> {
            org.springframework.ai.chat.prompt.Prompt prompt = inv.getArgument(0);
            org.springframework.ai.openai.OpenAiChatOptions opts =
                    (org.springframework.ai.openai.OpenAiChatOptions) prompt.getOptions();
            assertEquals("qwen4-max", opts.getModel(), "Spring AI 2.1 有自定义 options 时不合并默认 model，必须显式带上");
            assertNotNull(opts.getExtraBody());
            assertEquals(false, opts.getExtraBody().get("enable_thinking"));
            return fakeResponse;
        });

        AiLocatorHealService service = new AiLocatorHealService(modelManager, mock(AiUsageRecorder.class),
                mock(TestStepMapper.class), mock(SceneMapper.class), mock(FramePatchService.class),
                new LocatorHealProposalStore());
        HealModels.ModelReply reply = service.callModel(1, "sys", "usr");
        assertEquals("{\"candidates\":[],\"diagnosis\":\"ok\"}", reply.text());
    }

    @Test
    void tryAnalyzeKeepsPasswordPlaintextAndRejectsBodyAndOldChainCandidates() {
        Frame frame = mock(Frame.class);
        Page page = mock(Page.class);
        Locator body = mock(Locator.class);
        Locator oldLoc = mock(Locator.class);
        Locator goodLoc = mock(Locator.class);

        when(frame.isDetached()).thenReturn(false);
        when(frame.parentFrame()).thenReturn(null);
        when(page.isClosed()).thenReturn(false);
        when(page.frames()).thenReturn(List.of(frame));
        when(frame.locator("body")).thenReturn(body);
        when(body.ariaSnapshot(any(Locator.AriaSnapshotOptions.class))).thenReturn("- button \"新保存\"");
        when(frame.locator("#old-btn")).thenReturn(oldLoc);
        when(oldLoc.count()).thenReturn(0);
        when(frame.locator(".new-save-btn")).thenReturn(goodLoc);
        when(goodLoc.count()).thenReturn(1);
        when(goodLoc.isVisible()).thenReturn(true);

        TestExecutionContext ctx = mock(TestExecutionContext.class);
        when(ctx.getCurrentFrame()).thenReturn(frame);
        when(ctx.getCurrentPage()).thenReturn(page);
        when(ctx.getScenarioId()).thenReturn(10);
        when(ctx.getStepErrorHandleStrategy()).thenReturn(StepErrorHandleStrategy.STOP);
        when(ctx.isLocatorHealDisabled()).thenReturn(false);

        Scene scene = new Scene();
        scene.setProjectId("1");
        SceneMapper sceneMapper = mock(SceneMapper.class);
        when(sceneMapper.selectById(10)).thenReturn(scene);
        TestStepMapper testStepMapper = mock(TestStepMapper.class);
        TestStep stepEntity = new TestStep();
        stepEntity.setDescription("提交密码表单");
        when(testStepMapper.selectById(20)).thenReturn(stepEntity);

        String modelJson = "{\"diagnosis\":\"文案已变化\",\"candidates\":["
                + "{\"type\":\"CSS\",\"value\":\"body\",\"frameKey\":\"CURRENT\"},"
                + "{\"type\":\"CSS\",\"value\":\"#old-btn\",\"frameKey\":\"CURRENT\"},"
                + "{\"type\":\"CSS\",\"value\":\".new-save-btn\",\"frameKey\":\"CURRENT\"}]}";
        StringBuilder capturedPrompt = new StringBuilder();
        AiLocatorHealService service = new AiLocatorHealService(mock(ModelManager.class), mock(AiUsageRecorder.class),
                testStepMapper, sceneMapper, mock(FramePatchService.class), new LocatorHealProposalStore()) {
            @Override
            protected HealModels.ModelReply callModel(Integer projectId, String systemPrompt, String userPrompt) {
                capturedPrompt.append(userPrompt);
                return new HealModels.ModelReply(modelJson, 10, 20, "fake-model", "stop", 50);
            }
        };

        LocatorCandidate oldCandidate = new LocatorCandidate();
        oldCandidate.setType("CSS");
        oldCandidate.setValue("#old-btn");
        Element oldElement = new Element();
        oldElement.setElementName("保存按钮");
        oldElement.setLocatorType("CSS");
        oldElement.setLocatorValue("#old-btn");
        ElementDTO elementDTO = new ElementDTO();
        elementDTO.setLocatorSource("CUSTOM");
        Element custom = new Element();
        custom.setElementName("保存按钮");
        custom.setLocatorType("CSS");
        custom.setLocatorValue("#old-btn");
        elementDTO.setCustomLocator(custom);

        HealModels.HealRequest req = HealModels.HealRequest.builder()
                .stepId(20).stepName("输入密码并保存").stepType("KEYBOARD")
                .elementDTO(elementDTO).resolvedElement(oldElement)
                .targetType("ACTION_ELEMENT").elementField("element")
                .verificationMode(HealModels.VerificationMode.CLICK)
                .actionDetail("密码输入值=PlainSecret#999").oldChain(List.of(oldCandidate))
                .build();

        HealModels.HealPlan plan = service.tryAnalyze(ctx, req,
                new RuntimeException("waiting for locator(\"#old-btn\")"));
        assertNotNull(plan);
        assertEquals(1, plan.getCurrentFrameCandidates().size());
        assertEquals(".new-save-btn", plan.getCurrentFrameCandidates().get(0).getCandidate().getValue());
        assertTrue(capturedPrompt.toString().contains("PlainSecret#999"), "Prompt 不应对密码做脱敏");
        assertTrue(capturedPrompt.toString().contains("提交密码表单"));
    }
}
