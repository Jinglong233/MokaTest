package com.mokatest.platform.demos.ai.browser;

import com.google.gson.Gson;
import com.mokatest.platform.demos.ai.config.ModelManager;
import com.mokatest.platform.demos.config.saTokenConfig.ProjectContextHolder;
import com.mokatest.platform.demos.domain.ui.Scene;
import com.mokatest.platform.demos.domain.ui.dto.record.RecordSaveDTO;
import com.mokatest.platform.demos.domain.ui.dto.record.RecordStepDraftVO;
import com.mokatest.platform.demos.exception.BusinessException;
import com.mokatest.platform.demos.mapper.SceneMapper;
import com.mokatest.platform.demos.service.ProjectPermissionChecker;
import com.mokatest.platform.demos.service.RecordService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class BrowserSceneExploreServiceSaveTest {

    private static final String INPUT_VALUE = "PlainInput#1";

    @AfterEach
    void clearCtx() {
        ProjectContextHolder.clear();
    }

    @Test
    @SuppressWarnings("unchecked")
    void saveRunsJavaReplayGateSavesDraftValuesAsIsAndIsIdempotent() throws Exception {
        ModelManager modelManager = mock(ModelManager.class);
        ProjectPermissionChecker checker = mock(ProjectPermissionChecker.class);
        AuthStateProvider authProvider = mock(AuthStateProvider.class);
        JavaDraftReplayVerifier verifier = mock(JavaDraftReplayVerifier.class);
        RecordService recordService = mock(RecordService.class);
        SceneMapper sceneMapper = mock(SceneMapper.class);

        when(verifier.verify(anyList(), anyMap(), any(), any(), anyInt(), anyString(), anyInt()))
                .thenReturn(BrowserExploreModels.mapOf("passed", true, "requiredRounds", 2, "passedRounds", 2, "rounds", List.of()));
        when(recordService.save(any(RecordSaveDTO.class))).thenReturn(888);
        Scene savedScene = new Scene();
        savedScene.setId(888);
        savedScene.setProjectId("1");
        when(sceneMapper.selectById(888)).thenReturn(savedScene);

        BrowserSceneExploreService service = new BrowserSceneExploreService(
                modelManager, checker, authProvider, verifier, recordService, sceneMapper);

        Map<String, Object> tasks = (Map<String, Object>) ReflectionTestUtils.getField(service, "tasks");
        Object state = createState("com.mokatest.platform.demos.ai.browser.BrowserSceneExploreService$TaskState", "task_1", "1");
        tasks.put("task_1", state);

        ProjectContextHolder.setProjectId(1);
        BrowserSceneExploreService.SaveRequest req = new BrowserSceneExploreService.SaveRequest();
        req.setName("AI生成测试场景");
        req.setParentId(0);
        req.setSyncElementsToLibrary(true);
        req.setSteps(null); // 使用任务内已存草稿

        Map<String, Object> r1 = service.saveTask("task_1", req);
        assertEquals(888, ((Number) r1.get("sceneId")).intValue());
        assertEquals(Boolean.FALSE, r1.get("idempotent"));

        ArgumentCaptor<RecordSaveDTO> captor = ArgumentCaptor.forClass(RecordSaveDTO.class);
        verify(recordService, times(1)).save(captor.capture());
        Map<String, Object> savedDetail = (Map<String, Object>) captor.getValue().getSteps().get(1).getStepDetail();
        assertEquals(INPUT_VALUE, savedDetail.get("inputValue"), "草稿输入值应按原值直接入库，不做变量替换");

        String viewJson = new Gson().toJson(service.getTaskView("task_1"));
        assertTrue(viewJson.contains(INPUT_VALUE));

        Map<String, Object> r2 = service.saveTask("task_1", req);
        assertEquals(Boolean.TRUE, r2.get("idempotent"), "相同内容重复保存必须幂等");
        verify(recordService, times(1)).save(any(RecordSaveDTO.class));
    }

    @Test
    void saveWithSkipVerifyBypassesReplayGate() throws Exception {
        JavaDraftReplayVerifier verifier = mock(JavaDraftReplayVerifier.class);
        RecordService recordService = mock(RecordService.class);
        when(recordService.save(any(RecordSaveDTO.class))).thenReturn(889);

        BrowserSceneExploreService service = new BrowserSceneExploreService(
                mock(ModelManager.class), mock(ProjectPermissionChecker.class), mock(AuthStateProvider.class),
                verifier, recordService, mock(SceneMapper.class));
        Map<String, Object> tasks = (Map<String, Object>) ReflectionTestUtils.getField(service, "tasks");
        tasks.put("task_skip", createState("com.mokatest.platform.demos.ai.browser.BrowserSceneExploreService$TaskState", "task_skip", "1"));

        ProjectContextHolder.setProjectId(1);
        BrowserSceneExploreService.SaveRequest req = new BrowserSceneExploreService.SaveRequest();
        req.setName("强制保存骨架");
        req.setSkipVerify(true);
        Map<String, Object> res = service.saveTask("task_skip", req);
        assertEquals(889, ((Number) res.get("sceneId")).intValue());
        verify(recordService, times(1)).save(any(RecordSaveDTO.class));
        verify(verifier, never()).verify(anyList(), anyMap(), any(), any(), anyInt(), anyString(), anyInt());
    }

    @Test
    void saveIsRejectedWhenAnotherOperationInProgress() throws Exception {
        BrowserSceneExploreService service = new BrowserSceneExploreService(
                mock(ModelManager.class), mock(ProjectPermissionChecker.class), mock(AuthStateProvider.class),
                mock(JavaDraftReplayVerifier.class), mock(RecordService.class), mock(SceneMapper.class));
        Map<String, Object> tasks = (Map<String, Object>) ReflectionTestUtils.getField(service, "tasks");
        Object state = createState("com.mokatest.platform.demos.ai.browser.BrowserSceneExploreService$TaskState", "task_busy", "1");
        ((java.util.concurrent.atomic.AtomicBoolean) ReflectionTestUtils.getField(state, "operationInProgress")).set(true);
        tasks.put("task_busy", state);

        ProjectContextHolder.setProjectId(1);
        BrowserSceneExploreService.SaveRequest req = new BrowserSceneExploreService.SaveRequest();
        req.setName("并发测试");
        BusinessException ex = assertThrows(BusinessException.class, () -> service.saveTask("task_busy", req));
        assertTrue(ex.getMessage().contains("请勿重复提交"), ex.getMessage());
    }

    @Test
    void saveIsRejectedWhenJavaReplayFails() throws Exception {
        JavaDraftReplayVerifier verifier = mock(JavaDraftReplayVerifier.class);
        RecordService recordService = mock(RecordService.class);
        when(verifier.verify(anyList(), anyMap(), any(), any(), anyInt(), anyString(), anyInt()))
                .thenReturn(BrowserExploreModels.mapOf("passed", false, "rounds", List.of(
                        BrowserExploreModels.mapOf("passed", false, "failedStepName", "输入密码", "errorMessage", "元素未找到"))));

        BrowserSceneExploreService service = new BrowserSceneExploreService(
                mock(ModelManager.class), mock(ProjectPermissionChecker.class), mock(AuthStateProvider.class),
                verifier, recordService, mock(SceneMapper.class));
        Map<String, Object> tasks = (Map<String, Object>) ReflectionTestUtils.getField(service, "tasks");
        tasks.put("task_2", createState("com.mokatest.platform.demos.ai.browser.BrowserSceneExploreService$TaskState", "task_2", "1"));

        ProjectContextHolder.setProjectId(1);
        BrowserSceneExploreService.SaveRequest req = new BrowserSceneExploreService.SaveRequest();
        req.setName("不应落库的场景");
        BusinessException ex = assertThrows(BusinessException.class, () -> service.saveTask("task_2", req));
        assertTrue(ex.getMessage().contains("回放未通过"), ex.getMessage());
        verify(recordService, never()).save(any(RecordSaveDTO.class));
    }

    @Test
    void directSaveDraftRunsJavaGateByDefaultAndHonorsSkipVerify() {
        JavaDraftReplayVerifier verifier = mock(JavaDraftReplayVerifier.class);
        RecordService recordService = mock(RecordService.class);
        when(verifier.verify(anyList(), anyMap(), any(), any(), anyInt(), anyString(), anyInt()))
                .thenReturn(BrowserExploreModels.mapOf("passed", false, "rounds", List.of(
                        BrowserExploreModels.mapOf("passed", false, "failedStepName", "输入", "errorMessage", "元素找不到"))))
                .thenReturn(BrowserExploreModels.mapOf("passed", true, "rounds", List.of()));
        when(recordService.save(any(RecordSaveDTO.class))).thenReturn(990);

        BrowserSceneExploreService service = new BrowserSceneExploreService(
                mock(ModelManager.class), mock(ProjectPermissionChecker.class), mock(AuthStateProvider.class),
                verifier, recordService, mock(SceneMapper.class));
        ProjectContextHolder.setProjectId(1);

        BrowserSceneExploreService.SaveDraftDirectRequest req = new BrowserSceneExploreService.SaveDraftDirectRequest();
        req.setName("工作台卡片保存");
        req.setSteps(List.of(draftStep("OPEN_PAGE", "打开页"), draftStep("ASSERT", "断言成功")));
        req.setBatchId("wb_test_123");

        BusinessException rejected = assertThrows(BusinessException.class, () -> service.saveDraft(req));
        assertTrue(rejected.getMessage().contains("回放未通过"));
        verify(recordService, never()).save(any(RecordSaveDTO.class));

        Map<String, Object> ok = service.saveDraft(req);
        assertEquals(990, ((Number) ok.get("sceneId")).intValue());

        BrowserSceneExploreService.SaveDraftDirectRequest skipReq = new BrowserSceneExploreService.SaveDraftDirectRequest();
        skipReq.setName("直接入库骨架");
        skipReq.setSkipVerify(true);
        skipReq.setSteps(req.getSteps());
        skipReq.setBatchId("wb_test_456");
        service.saveDraft(skipReq);
        verify(verifier, times(2)).verify(anyList(), anyMap(), any(), any(), anyInt(), anyString(), anyInt());

        ArgumentCaptor<RecordSaveDTO> captor = ArgumentCaptor.forClass(RecordSaveDTO.class);
        verify(recordService, times(2)).save(captor.capture());
        assertEquals("aibd_wb_test_123", captor.getAllValues().get(0).getBatchId());
        assertEquals("aibd_wb_test_456", captor.getAllValues().get(1).getBatchId());
    }

    private static RecordStepDraftVO draftStep(String type, String name) {
        RecordStepDraftVO s = new RecordStepDraftVO();
        s.setStepType(type);
        s.setStepName(name);
        s.setStepDetail(BrowserExploreModels.mapOf("stepType", type, "url", "http://x.test/", "assertText", "成功",
                "setting", BrowserExploreModels.defaultSetting()));
        return s;
    }

    private Object createState(String clsName, String taskId, String projectId) throws Exception {
        Class<?> cls = Class.forName(clsName);
        var ctor = cls.getDeclaredConstructor();
        ctor.setAccessible(true);
        Object obj = ctor.newInstance();
        List<RecordStepDraftVO> steps = new ArrayList<>();
        RecordStepDraftVO s1 = new RecordStepDraftVO();
        s1.setStepType("OPEN_PAGE");
        s1.setStepName("打开页");
        s1.setStepDetail(BrowserExploreModels.mapOf("stepType", "OPEN_PAGE", "url", "http://127.0.0.1:1/", "setting", BrowserExploreModels.defaultSetting()));
        RecordStepDraftVO s2 = new RecordStepDraftVO();
        s2.setStepType("KEYBOARD");
        s2.setStepName("输入密码");
        s2.setStepDetail(BrowserExploreModels.mapOf("stepType", "KEYBOARD", "inputType", "NORMAL",
                "inputValue", INPUT_VALUE, "isAdditional", 0, "setting", BrowserExploreModels.defaultSetting()));
        RecordStepDraftVO s3 = new RecordStepDraftVO();
        s3.setStepType("ASSERT");
        s3.setStepName("断言成功");
        s3.setStepDetail(BrowserExploreModels.mapOf("stepType", "ASSERT", "assertType", "TEXT_EXIST",
                "assertText", "成功", "setting", BrowserExploreModels.defaultSetting()));
        steps.add(s1);
        steps.add(s2);
        steps.add(s3);

        setField(obj, "taskId", taskId);
        setField(obj, "projectId", Integer.valueOf(projectId));
        setField(obj, "status", "VERIFIED");
        setField(obj, "stage", "done");
        setField(obj, "steps", steps);
        setField(obj, "environmentId", 5);
        setField(obj, "verifiedAssertions", 1);
        setField(obj, "verifiedFingerprint", "");
        setField(obj, "updatedAt", System.currentTimeMillis());
        return obj;
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }
}
