package com.mokatest.platform.demos.ai.browser;

import com.google.gson.Gson;
import com.mokatest.platform.demos.api.service.SceneEnvironmentSupport;
import com.mokatest.platform.demos.condation.ConditionBuilder;
import com.mokatest.platform.demos.config.ApplicationContextHolder;
import com.mokatest.platform.demos.domain.ui.dto.record.RecordStepDraftVO;
import com.mokatest.platform.demos.element.ElementProcessor;
import com.mokatest.platform.demos.mapper.ElementMapper;
import com.mokatest.platform.demos.step.stepbuild.AssertStepCreationStrategy;
import com.mokatest.platform.demos.step.stepbuild.ClickStepCreationStrategy;
import com.mokatest.platform.demos.step.stepbuild.IframeStepCreationStrategy;
import com.mokatest.platform.demos.step.stepbuild.KeyboardCreationStrategy;
import com.mokatest.platform.demos.step.stepbuild.OpenPageCreationStrategy;
import com.mokatest.platform.demos.step.stepbuild.StepBuilderFactory;
import com.mokatest.platform.demos.storage.FileStorageService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JavaDraftReplayVerifierTest {

    private HttpServer httpServer;

    @AfterEach
    void tearDown() {
        if (httpServer != null) httpServer.stop(0);
        ReflectionTestUtils.setField(ApplicationContextHolder.class, "applicationContext", null);
    }

    @Test
    @SuppressWarnings("unchecked")
    void generatedPlatformStepsReplayInJavaEngineAndCatchFailures() throws Exception {
        httpServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        httpServer.setExecutor(Executors.newFixedThreadPool(2));
        String html = """
                <!doctype html><html lang="zh-CN"><head><meta charset="utf-8"><title>订单演示</title></head>
                <body><h1>订单管理</h1>
                <button id="open" onclick="document.getElementById('m').hidden=false">新建订单</button>
                <div id="m" hidden>
                  <label for="cname">客户名称</label><input id="cname" placeholder="客户名称"/>
                  <label for="cpwd">密码</label><input id="cpwd" type="password" placeholder="密码"/>
                  <label for="clv">等级</label><select id="clv"><option value="NORMAL">普通</option><option value="VIP">VIP</option></select>
                  <button id="save" onclick="doSave()">保存</button>
                </div>
                <script>
                function doSave(){
                  var n = document.getElementById('cname').value;
                  var p = document.getElementById('cpwd').value;
                  setTimeout(function(){
                    var d = document.createElement('div'); d.textContent = '订单创建成功';
                    document.body.appendChild(d);
                    history.replaceState(null, '', '/orders?created=1');
                  }, 700);
                }
                </script></body></html>
                """;
        httpServer.createContext("/", exchange -> {
            byte[] b = html.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(200, b.length);
            exchange.getResponseBody().write(b);
            exchange.close();
        });
        httpServer.start();

        ElementProcessor elementProcessor = new ElementProcessor();
        ReflectionTestUtils.setField(elementProcessor, "elementMapper", mock(ElementMapper.class));
        ConditionBuilder conditionBuilder = new ConditionBuilder();
        ReflectionTestUtils.setField(conditionBuilder, "elementProcessor", elementProcessor);
        AssertStepCreationStrategy assertStrategy = new AssertStepCreationStrategy();
        ReflectionTestUtils.setField(assertStrategy, "conditionBuilder", conditionBuilder);
        StepBuilderFactory stepFactory = new StepBuilderFactory(List.of(
                new OpenPageCreationStrategy(), new ClickStepCreationStrategy(),
                new KeyboardCreationStrategy(), assertStrategy));

        ApplicationContext mockCtx = mock(ApplicationContext.class);
        when(mockCtx.getBean(ElementProcessor.class)).thenReturn(elementProcessor);
        when(mockCtx.getBean(StepBuilderFactory.class)).thenReturn(stepFactory);
        when(mockCtx.getBean(ConditionBuilder.class)).thenReturn(conditionBuilder);
        when(mockCtx.getBean(com.mokatest.platform.demos.extract.StepExtractExecuter.class))
                .thenReturn(mock(com.mokatest.platform.demos.extract.StepExtractExecuter.class));
        ReflectionTestUtils.setField(ApplicationContextHolder.class, "applicationContext", mockCtx);

        FileStorageService storage = mock(FileStorageService.class);
        when(storage.upload(any(byte[].class), anyString())).thenReturn("mock-trace-file");
        JavaDraftReplayVerifier verifier = new JavaDraftReplayVerifier(
                stepFactory, mock(SceneEnvironmentSupport.class), storage);

        String secret = "RealSecret#999";
        List<RecordStepDraftVO> steps = new ArrayList<>(List.of(
                draft("OPEN_PAGE", "打开订单页", BrowserExploreModels.mapOf(
                        "stepType", "OPEN_PAGE", "url", "http://127.0.0.1:" + httpServer.getAddress().getPort() + "/", "recover", 1),
                        false),
                clickRole("button", "新建订单", "点击新建订单"),
                inputRole("客户名称", "演示客户甲", false, "输入客户名称"),
                inputRole("密码", "${custPwd}", true, "输入密码"),
                selectLevel("VIP"),
                clickRole("button", "保存", "点击保存"),
                draft("ASSERT", "断言创建成功提示", BrowserExploreModels.mapOf(
                        "stepType", "ASSERT", "assertType", "TEXT_EXIST", "assertText", "订单创建成功"), false),
                draft("ASSERT", "断言密码输入值", BrowserExploreModels.mapOf(
                        "stepType", "ASSERT", "assertType", "ELEMENT_ARRTRIBUTE",
                        "element", LocatorParser.elementDto(new LocatorParser.PlatformLocator("ROLE", "textbox::密码"), "密码", null),
                        "elementAttribute", "value", "assertRelationship", "EQUALS", "exceptValue", "${custPwd}"), false),
                draft("ASSERT", "断言URL包含created", BrowserExploreModels.mapOf(
                        "stepType", "ASSERT", "assertType", "PAGE_ARRTRIBUTE", "pageAttribute", "PAGE_URL",
                        "assertRelationship", "CONTAINS", "exceptValue", "created=1"), false)
        ));

        Map<String, String> secrets = Map.of("custPwd", secret);
        Map<String, Object> report = verifier.verify(steps, secrets, null, null, 1, "test-pass", 2);
        assertEquals(Boolean.TRUE, report.get("passed"), "Java 引擎原生回放应通过：" + new Gson().toJson(report));
        assertEquals(2, report.get("passedRounds"));
        assertEquals("${custPwd}", ((Map<String, Object>) steps.get(3).getStepDetail()).get("inputValue"),
                "验证过程不得把密码明文写回原草稿");

        List<RecordStepDraftVO> polluted = new ArrayList<>(steps);
        polluted.set(6, draft("ASSERT", "带空字符串element的文字断言", BrowserExploreModels.mapOf(
                "stepType", "ASSERT", "assertType", "TEXT_EXIST", "assertText", "订单创建成功", "element", ""), false));
        polluted.add(draft("ASSERT", "字符串CSS元素存在断言", BrowserExploreModels.mapOf(
                "stepType", "ASSERT", "assertType", "ELEMENT_EXIST", "element", "#cname"), false));
        Map<String, Object> pollutedReport = verifier.verify(polluted, secrets, null, null, 1, "test-polluted", 2);
        assertEquals(Boolean.TRUE, pollutedReport.get("passed"),
                "element 为 \"\" 或 CSS 字符串时应被自动清洗，回放正常通过：" + new Gson().toJson(pollutedReport));

        List<RecordStepDraftVO> badSteps = new ArrayList<>(steps);
        badSteps.set(6, draft("ASSERT", "故意错误的断言", BrowserExploreModels.mapOf(
                "stepType", "ASSERT", "assertType", "TEXT_EXIST", "assertText", "绝对不会出现的提示XYZ"), false));
        Map<String, Object> failReport = verifier.verify(badSteps, secrets, null, null, 1, "test-fail", 2);
        assertEquals(Boolean.FALSE, failReport.get("passed"), "错误断言必须被判回放失败");
        assertEquals(1, ((List<?>) failReport.get("rounds")).size(), "第 1 轮失败即应停止后续轮次");
    }

    @Test
    void iframeSwitchAndInnerStepsReplayInJavaEngine() throws Exception {
        httpServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        httpServer.setExecutor(Executors.newFixedThreadPool(2));
        String mainHtml = """
                <!doctype html><html lang="zh-CN"><head><meta charset="utf-8"><title>主页面</title></head>
                <body><h1>登录入口</h1><div id="tip">尚未提交</div>
                <iframe id="iframe_content" src="/frame"></iframe></body></html>
                """;
        String frameHtml = """
                <!doctype html><html><body>
                <input id="phone" placeholder="手机号/超星号"/>
                <button id="ok" onclick="window.parent.document.getElementById('tip').textContent='已提交手机号:'+document.getElementById('phone').value">登录</button>
                </body></html>
                """;
        httpServer.createContext("/", exchange -> {
            String html = exchange.getRequestURI().getPath().equals("/frame") ? frameHtml : mainHtml;
            byte[] b = html.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(200, b.length);
            exchange.getResponseBody().write(b);
            exchange.close();
        });
        httpServer.start();

        ElementProcessor elementProcessor = new ElementProcessor();
        ReflectionTestUtils.setField(elementProcessor, "elementMapper", mock(ElementMapper.class));
        ConditionBuilder conditionBuilder = new ConditionBuilder();
        ReflectionTestUtils.setField(conditionBuilder, "elementProcessor", elementProcessor);
        AssertStepCreationStrategy assertStrategy = new AssertStepCreationStrategy();
        ReflectionTestUtils.setField(assertStrategy, "conditionBuilder", conditionBuilder);
        StepBuilderFactory stepFactory = new StepBuilderFactory(List.of(
                new OpenPageCreationStrategy(), new ClickStepCreationStrategy(),
                new KeyboardCreationStrategy(), assertStrategy, new IframeStepCreationStrategy()));

        ApplicationContext mockCtx = mock(ApplicationContext.class);
        when(mockCtx.getBean(ElementProcessor.class)).thenReturn(elementProcessor);
        when(mockCtx.getBean(StepBuilderFactory.class)).thenReturn(stepFactory);
        when(mockCtx.getBean(ConditionBuilder.class)).thenReturn(conditionBuilder);
        when(mockCtx.getBean(com.mokatest.platform.demos.extract.StepExtractExecuter.class))
                .thenReturn(mock(com.mokatest.platform.demos.extract.StepExtractExecuter.class));
        ReflectionTestUtils.setField(ApplicationContextHolder.class, "applicationContext", mockCtx);

        FileStorageService storage = mock(FileStorageService.class);
        when(storage.upload(any(byte[].class), anyString())).thenReturn("mock-trace-file");
        JavaDraftReplayVerifier verifier = new JavaDraftReplayVerifier(
                stepFactory, mock(SceneEnvironmentSupport.class), storage);

        String baseUrl = "http://127.0.0.1:" + httpServer.getAddress().getPort() + "/";
        List<RecordStepDraftVO> steps = new ArrayList<>(List.of(
                draft("OPEN_PAGE", "打开登录页", BrowserExploreModels.mapOf(
                        "stepType", "OPEN_PAGE", "url", baseUrl, "recover", 1), false),
                draft("IFRAME", "切换到 iframe 框架", BrowserExploreModels.mapOf(
                        "stepType", "IFRAME", "switchIframeType", "ELEMENT",
                        "element", LocatorParser.elementDto(new LocatorParser.PlatformLocator("CSS", "#iframe_content"), "登录iframe", null)), false),
                draft("KEYBOARD", "输入 手机号输入框", BrowserExploreModels.mapOf(
                        "stepType", "KEYBOARD", "inputType", "NORMAL",
                        "element", LocatorParser.elementDto(new LocatorParser.PlatformLocator("PLACEHOLDER", "手机号/超星号"), "手机号输入框", null),
                        "inputValue", "18161775684", "isAdditional", 0), false),
                clickRole("button", "登录", "点击 登录按钮"),
                draft("IFRAME", "退出 iframe 框架", BrowserExploreModels.mapOf(
                        "stepType", "IFRAME", "switchIframeType", "EXIT"), false),
                draft("ASSERT", "断言主页面提示", BrowserExploreModels.mapOf(
                        "stepType", "ASSERT", "assertType", "TEXT_EXIST", "assertText", "已提交手机号:18161775684"), false)
        ));

        Map<String, Object> report = verifier.verify(steps, Map.of(), null, null, 1, "iframe-pass", 2,
                "live-test-token-1", List.of(101, 102, 103, 104, 105, 106));
        assertEquals(Boolean.TRUE, report.get("passed"), "iframe 切换后内部输入/点击 + EXIT 后主页断言应通过：" + new Gson().toJson(report));
        Map<String, Object> preview = BrowserLivePreviewStore.snapshot("live-test-token-1");
        assertEquals("FINISHED", preview.get("status"), "回放结束后画面预览状态应为 FINISHED");
        List<Map<String, Object>> previewTabs = (List<Map<String, Object>>) preview.get("tabs");
        assertFalse(previewTabs.isEmpty(), "开启 liveToken 回放应推送标签页快照");
        assertTrue(previewTabs.stream().anyMatch(t -> t.get("image") != null), "回放期间应捕获到至少一帧实时画面");
        List<Map<String, Object>> livePointers = (List<Map<String, Object>>) preview.get("pointers");
        assertFalse(livePointers.isEmpty(), "Java 回放点击按钮应产生 pointerdown 点击演示坐标");
        Map<String, Object> liveSnap = DraftLiveProgressStore.snapshot("live-test-token-1");
        assertEquals("PASSED", liveSnap.get("status"), "实时进度状态应在回放结束后标记 PASSED");
        List<Map<String, Object>> liveResults = (List<Map<String, Object>>) liveSnap.get("results");
        assertEquals(6, liveResults.size(), "6 个顶层步骤应全部实时回传结果");
        Map<String, Object> firstStep = (Map<String, Object>) liveResults.get(0).get("step");
        assertEquals(101.0, Double.valueOf(String.valueOf(firstStep.get("id"))), "实时结果 step.id 应等于传入的 stepLocalIds");
        Map<String, Object> firstResult = (Map<String, Object>) liveResults.get(0).get("result");
        assertEquals("SUCCESS", firstResult.get("status"), "每步结果需带 SUCCESS/FAILURE 状态供 NestedComponent 渲染");

        Map<String, Object> report2 = verifier.verify(steps, Map.of(), null, null, 1, "iframe-pass-2", 2);
        assertEquals(Boolean.TRUE, report2.get("passed"), "iframe 切换后内部输入/点击 + EXIT 后主页断言应通过：" + new Gson().toJson(report));

        List<RecordStepDraftVO> withoutIframe = new ArrayList<>(List.of(steps.get(0), steps.get(2), steps.get(3)));
        Map<String, Object> failReport = verifier.verify(withoutIframe, Map.of(), null, null, 1, "iframe-miss", 1);
        assertEquals(Boolean.FALSE, failReport.get("passed"), "缺少 IFRAME 切入时直接对 iframe 内定位输入应失败");
    }

    private static RecordStepDraftVO draft(String type, String name, Map<String, Object> detail, boolean isPassword) {
        RecordStepDraftVO vo = new RecordStepDraftVO();
        vo.setStepType(type);
        vo.setStepName(name);
        detail.putIfAbsent("stepType", type);
        detail.putIfAbsent("setting", BrowserExploreModels.defaultSetting());
        vo.setStepDetail(detail);
        vo.setIsPassword(isPassword);
        return vo;
    }

    private static RecordStepDraftVO clickRole(String role, String name, String stepName) {
        return draft("CLICK", stepName, BrowserExploreModels.mapOf(
                "stepType", "CLICK", "clickType", "SINGLE_CLICK",
                "element", LocatorParser.elementDto(new LocatorParser.PlatformLocator("ROLE", role + "::" + name), name, null)), false);
    }

    private static RecordStepDraftVO inputRole(String label, String value, boolean pwd, String stepName) {
        return draft("KEYBOARD", stepName, BrowserExploreModels.mapOf(
                "stepType", "KEYBOARD", "inputType", "NORMAL",
                "element", LocatorParser.elementDto(new LocatorParser.PlatformLocator("LABEL", label), label, null),
                "inputValue", value, "isAdditional", 0), pwd);
    }

    private static RecordStepDraftVO selectLevel(String optionValue) {
        return draft("CLICK", "选择等级 VIP", BrowserExploreModels.mapOf(
                "stepType", "CLICK", "clickType", "SELECT", "optionValue", optionValue,
                "element", LocatorParser.elementDto(new LocatorParser.PlatformLocator("LABEL", "等级"), "等级", null)), false);
    }
}
