package com.mokatest.platform.demos.ai.heal;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.mokatest.platform.demos.domain.ui.Element;
import com.mokatest.platform.demos.domain.ui.LocatorCandidate;
import com.mokatest.platform.demos.domain.ui.Scene;
import com.mokatest.platform.demos.domain.ui.TestStep;
import com.mokatest.platform.demos.manager.DebugSessionManager;
import com.mokatest.platform.demos.mapper.ElementMapper;
import com.mokatest.platform.demos.mapper.SceneMapper;
import com.mokatest.platform.demos.mapper.TestStepMapper;
import com.mokatest.platform.demos.storage.FileStorageService;
import com.mokatest.platform.demos.step.Node.StepBuilder;
import com.mokatest.platform.demos.util.JsonbEnvelopeUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class FramePatchAndApplyServiceTest {

    private Map<Integer, TestStep> db;
    private List<Integer> createdInsertIds;
    private AtomicInteger nextId;
    private TestStepMapper testStepMapper;
    private ElementMapper elementMapper;
    private SceneMapper sceneMapper;
    private DebugSessionManager debugSessionManager;
    private FileStorageService fileStorageService;
    private LocatorHealProposalStore store;
    private FramePatchService framePatchService;
    private LocatorHealApplyService applyService;

    @BeforeEach
    void setUp() {
        db = new LinkedHashMap<>();
        createdInsertIds = new ArrayList<>();
        nextId = new AtomicInteger(500);
        testStepMapper = mock(TestStepMapper.class);
        elementMapper = mock(ElementMapper.class);
        sceneMapper = mock(SceneMapper.class);
        debugSessionManager = mock(DebugSessionManager.class);
        fileStorageService = mock(FileStorageService.class);
        store = new LocatorHealProposalStore();
        framePatchService = spy(new FramePatchService(testStepMapper, fileStorageService, mock(StepBuilder.class), store));
        doReturn(Map.of("passed", true, "failedStepName", "", "errorMessage", ""))
                .when(framePatchService).verifyPatchedStepsHeadless(any(), anyList());
        applyService = new LocatorHealApplyService(store, testStepMapper, elementMapper, sceneMapper,
                debugSessionManager, fileStorageService, framePatchService);

        Scene scene = new Scene();
        scene.setProjectId("1");
        when(sceneMapper.selectById(10)).thenReturn(scene);
        when(debugSessionManager.getDebugStateBySceneId(10)).thenReturn(null);
        when(fileStorageService.upload(any(byte[].class), anyString())).thenReturn("backup-file-1");

        when(testStepMapper.selectList(any(QueryWrapper.class))).thenAnswer(inv ->
                db.values().stream().map(FramePatchService::copyStep).toList());
        when(testStepMapper.selectById(anyInt())).thenAnswer(inv -> {
            TestStep s = db.get(inv.getArgument(0));
            return s == null ? null : FramePatchService.copyStep(s);
        });
        when(testStepMapper.insert(any(TestStep.class))).thenAnswer(inv -> {
            TestStep arg = inv.getArgument(0);
            TestStep stored = FramePatchService.copyStep(arg);
            stored.setId(nextId.getAndIncrement());
            arg.setId(stored.getId());
            createdInsertIds.add(stored.getId());
            db.put(stored.getId(), stored);
            return 1;
        });
        when(testStepMapper.updateById(any(TestStep.class))).thenAnswer(inv -> {
            TestStep patch = inv.getArgument(0);
            TestStep cur = db.get(patch.getId());
            if (cur == null) return 0;
            if (patch.getStepDetail() != null) cur.setStepDetail(HealJson.toMap(patch.getStepDetail()));
            if (patch.getOrderIndex() != null) cur.setOrderIndex(patch.getOrderIndex());
            return 1;
        });
        when(testStepMapper.delete(any())).thenAnswer(inv -> {
            for (Integer id : new ArrayList<>(createdInsertIds)) {
                db.remove(id);
            }
            createdInsertIds.clear();
            return 1;
        });
    }

    private static LocatorCandidate loc(String type, String value) {
        LocatorCandidate c = new LocatorCandidate();
        c.setType(type);
        c.setValue(value);
        return c;
    }

    private static TestStep row(int id, String stepType, int order, Map<String, Object> detail) {
        TestStep s = new TestStep();
        s.setId(id);
        s.setStepType(stepType);
        s.setStepName(stepType + "-" + id);
        s.setParentId(0);
        s.setOrderIndex(order);
        s.setProjectId("1");
        s.setScenarioId("10");
        s.setIsDisable(0);
        s.setStepDetail(detail);
        return s;
    }

    private static Map<String, Object> customDto(String type, String value) {
        return new LinkedHashMap<>(Map.of(
                "locatorSource", "CUSTOM",
                "customLocator", Map.of("elementName", "测试元素", "locatorType", type, "locatorValue", value,
                        "locatorChain", List.of(Map.of("type", type, "value", value, "score", 95.0))),
                "locator", Map.of()));
    }

    @Test
    void patchedStepsInsertPreAndRestorePostAroundOriginalTargetSibling() {
        List<TestStep> source = List.of(
                row(10, "OPEN_PAGE", 1, new LinkedHashMap<>(Map.of("stepType", "OPEN_PAGE", "url", "http://x"))),
                row(20, "CLICK", 2, new LinkedHashMap<>(Map.of("stepType", "CLICK", "element", customDto("CSS", "#old")))),
                row(30, "CLICK", 3, new LinkedHashMap<>(Map.of("stepType", "CLICK", "element", customDto("CSS", "#other")))));

        FramePatchService.PatchedBuild build = framePatchService.buildPatchedSteps(source, 20, "ACTION_ELEMENT",
                "element", null, null, "按钮", List.of(Map.of("type", "CSS", "value", "#new-btn")),
                List.of(loc("CSS", "iframe#outer")), List.of(loc("CSS", "iframe#outer"), loc("CSS", "iframe#inner")));

        List<TestStep> patched = build.patchedSteps();
        assertEquals(5, patched.size());
        List<Integer> order = new ArrayList<>();
        for (TestStep s : patched) {
            order.add(s.getId());
            assertEquals(order.size(), s.getOrderIndex(), "同级 orderIndex 必须连续递增");
        }
        int idx10 = order.indexOf(10);
        int idx20 = order.indexOf(20);
        int idx30 = order.indexOf(30);
        assertTrue(idx10 < idx20 && idx20 < idx30, "原步骤前后相对顺序不变");
        assertTrue(order.get(idx20 - 1) < 0, "目标前紧邻插入切入步骤");
        assertTrue(order.get(idx20 + 1) < 0, "目标后紧邻插入恢复步骤");

        TestStep target = patched.stream().filter(s -> ObjectsEq(s.getId(), 20)).findFirst().orElseThrow();
        Map<String, Object> detail = HealJson.toMap(target.getStepDetail());
        assertEquals("CUSTOM", ElementDtoPathSupport.findTargetElementMap(detail, "ACTION_ELEMENT", "element", null, null).get("locatorSource"));
        assertEquals("#new-btn", HealJson.toMap(ElementDtoPathSupport.findTargetElementMap(
                detail, "ACTION_ELEMENT", "element", null, null).get("customLocator")).get("locatorValue"));
        assertEquals(3, build.insertedPreview().size());
    }

    @Test
    void frameChainDiffExitsBeforeEnteringDifferentBranch() {
        List<TestStep> source = List.of(row(20, "CLICK", 1,
                new LinkedHashMap<>(Map.of("stepType", "CLICK", "element", customDto("CSS", "#old")))));
        FramePatchService.PatchedBuild build = framePatchService.buildPatchedSteps(source, 20, "ACTION_ELEMENT",
                "element", null, null, "按钮", List.of(Map.of("type", "CSS", "value", "#new-btn")),
                List.of(loc("CSS", "iframe#a")), List.of(loc("CSS", "iframe#b")));

        List<TestStep> inserted = build.patchedSteps().stream().filter(s -> s.getId() < 0).toList();
        assertEquals(4, inserted.size(), "A→B 需要先 EXIT A 再 ENTER B，恢复时再 EXIT B 再 ENTER A");
        assertEquals("EXIT", HealJson.toMap(inserted.get(0).getStepDetail()).get("switchIframeType"));
        assertEquals("ELEMENT", HealJson.toMap(inserted.get(1).getStepDetail()).get("switchIframeType"));
        assertEquals("EXIT", HealJson.toMap(inserted.get(2).getStepDetail()).get("switchIframeType"));
        assertEquals("ELEMENT", HealJson.toMap(inserted.get(3).getStepDetail()).get("switchIframeType"));
    }

    @Test
    void currentStepScopeWritesCustomLocatorAndRollbackRestoresOriginalDetail() {
        Map<String, Object> originalDetail = HealJson.toMap("""
                {
                  "element": {"locatorSource":"LIBRARY","locator":{"id":9,"locatorType":"CSS","locatorValue":"#main"}},
                  "assertList": [
                    {"element":{"locatorSource":"CUSTOM","customLocator":{"locatorType":"CSS","locatorValue":"#a0"}}},
                    {"element":{"locatorSource":"LIBRARY","locator":{"id":8,"locatorType":"CSS","locatorValue":"#a1"}}}
                  ]
                }
                """);
        db.put(20, row(20, "CLICK", 1, originalDetail));
        String originalJson = JsonbEnvelopeUtils.toCleanJson(db.get(20).getStepDetail());

        Map<String, Object> targetEl = ElementDtoPathSupport.findTargetElementMap(originalDetail, "ASSERT_ELEMENT",
                "element", "POST_ASSERT", 1);
        LocatorHealProposalStore.Proposal p = baseProposal("s-cur", null, "CURRENT_STEP");
        p.setTargetType("ASSERT_ELEMENT");
        p.setAssertLocation("POST_ASSERT");
        p.setAssertIndex(1);
        p.setTargetFingerprint(HealJson.locatorFingerprint(targetEl));
        p.setNewChain(List.of(Map.of("type", "ROLE", "value", "textbox::新输入", "score", 100.0)));
        store.save(p);

        applyService.applyInternal("s-cur", "CURRENT_STEP", 1, "user1", false);
        Map<String, Object> after = HealJson.toMap(db.get(20).getStepDetail());
        Map<String, Object> healedEl = ElementDtoPathSupport.findTargetElementMap(after, "ASSERT_ELEMENT",
                "element", "POST_ASSERT", 1);
        assertEquals("CUSTOM", healedEl.get("locatorSource"));
        assertEquals("textbox::新输入", HealJson.toMap(healedEl.get("customLocator")).get("locatorValue"));
        assertEquals("#main", HealJson.toMap(HealJson.toMap(after.get("element")).get("locator")).get("locatorValue"),
                "动作主操作元素不受后置断言定位采纳影响");

        applyService.rollbackInternal("s-cur", 1, "user1", false);
        assertEquals(HealJson.canonical(HealJson.toMap(originalJson)),
                HealJson.canonical(HealJson.toMap(db.get(20).getStepDetail())));
    }

    @Test
    void libraryScopeUpdatesByElementIdAndRejectsCrossProject() {
        Element lib = new Element();
        lib.setId(88);
        lib.setProjectId("1");
        lib.setElementType("ELEMENT");
        lib.setLocatorType("CSS");
        lib.setLocatorValue("#old-lib");
        lib.setLocatorChain(List.of(loc("CSS", "#old-lib")));
        when(elementMapper.selectById(88)).thenReturn(lib);
        when(elementMapper.updateById(any(Element.class))).thenReturn(1);

        db.put(20, row(20, "CLICK", 1, new LinkedHashMap<>(Map.of("stepType", "CLICK", "element",
                Map.of("locatorSource", "LIBRARY", "locator", Map.of("id", 88, "locatorType", "CSS", "locatorValue", "#old-lib"))))));
        LocatorHealProposalStore.Proposal p = baseProposal("s-lib", null, "LIBRARY");
        p.setLocatorSource("LIBRARY");
        p.setElementId(88);
        p.setTargetFingerprint("");
        p.setNewChain(List.of(Map.of("type", "ROLE", "value", "button::新库定位", "score", 100.0)));
        store.save(p);

        applyService.applyInternal("s-lib", "LIBRARY", 1, "user1", false);
        verify(elementMapper).updateById(argThat((Element e) -> "button::新库定位".equals(e.getLocatorValue())
                && e.getLocatorChain().size() == 2
                && "#old-lib".equals(e.getLocatorChain().get(1).getValue())));

        applyService.rollbackInternal("s-lib", 1, "user1", false);
        verify(elementMapper, times(2)).updateById(argThat((Element e) -> "#old-lib".equals(e.getLocatorValue())));

        lib.setProjectId("2");
        LocatorHealProposalStore.Proposal cross = baseProposal("s-cross", null, "LIBRARY");
        cross.setElementId(88);
        store.save(cross);
        assertThrows(Exception.class, () -> applyService.applyInternal("s-cross", "LIBRARY", 1, "user1", false));
    }

    @Test
    void crossIframePatchAppliesOnlyWhenVerifiedAndRollsBackCleanly() {
        Map<String, Object> detail = new LinkedHashMap<>(Map.of("stepType", "CLICK", "element", customDto("CSS", "#old")));
        db.put(10, row(10, "OPEN_PAGE", 1, new LinkedHashMap<>(Map.of("stepType", "OPEN_PAGE", "url", "http://x"))));
        db.put(20, row(20, "CLICK", 2, detail));
        db.put(30, row(30, "CLICK", 3, new LinkedHashMap<>(Map.of("stepType", "CLICK", "element", customDto("CSS", "#next")))));
        List<TestStep> before = db.values().stream().map(FramePatchService::copyStep).toList();
        String baseFp = FramePatchService.sceneFingerprint(before);

        List<Map<String, Object>> newChain = List.of(Map.of("type", "CSS", "value", "#new-btn", "score", 100.0));
        FramePatchService.PatchedBuild build = framePatchService.buildPatchedSteps(before, 20, "ACTION_ELEMENT",
                "element", null, null, "按钮", newChain,
                List.of(loc("CSS", "iframe#outer")), List.of(loc("CSS", "iframe#outer"), loc("CSS", "iframe#inner")));

        LocatorHealProposalStore.Proposal p = baseProposal("s-patch", "IFRAME", "CURRENT_STEP");
        p.setPatchKind("IFRAME");
        p.setVerifyStatus("VERIFYING");
        store.save(p);
        assertThrows(Exception.class, () -> applyService.applyInternal("s-patch", "CURRENT_STEP", 1, "user1", false));

        p.setVerifyStatus("VERIFIED");
        p.setNewChain(List.of(Map.of("type", "CSS", "value", "#new-btn", "score", 100.0)));
        p.setCurrentRootChain(List.of(loc("CSS", "iframe#outer")));
        p.setTargetRootChain(List.of(loc("CSS", "iframe#outer"), loc("CSS", "iframe#inner")));
        p.setBaseSceneFingerprint(baseFp);
        p.setPatchedSteps(build.patchedSteps());

        Map<String, Object> applied = applyService.applyInternal("s-patch", "CURRENT_STEP", 1, "user1", false);
        assertEquals("APPLIED", applied.get("status"));
        assertEquals(5, db.size(), "两个迁移步骤落库后总步骤数增加 2");
        assertEquals(2, p.getInsertedStepIds().size());
        assertEquals("backup-file-1", p.getBackupFileId());
        assertNotNull(p.getAppliedSceneFingerprint());

        applyService.rollbackInternal("s-patch", 1, "user1", false);
        assertEquals(3, db.size());
        assertTrue(p.getInsertedStepIds().stream().noneMatch(db::containsKey), "新增步骤 ID 被精确删除");
        assertEquals(baseFp, FramePatchService.sceneFingerprint(new ArrayList<>(db.values())), "回滚后场景指纹与补丁前一致");
    }

    @Test
    void patchAdoptBlockedByCleanReplayFailureUnlessForced() {
        db.put(10, row(10, "OPEN_PAGE", 1, new LinkedHashMap<>(Map.of("stepType", "OPEN_PAGE", "url", "http://x"))));
        db.put(20, row(20, "CLICK", 2, new LinkedHashMap<>(Map.of("stepType", "CLICK", "element", customDto("CSS", "#login")))));
        List<TestStep> before = db.values().stream().map(FramePatchService::copyStep).toList();

        FramePatchService.PatchedBuild build = framePatchService.buildPatchedSteps(before, 20, "ACTION_ELEMENT",
                "element", null, null, "登录", List.of(Map.of("type", "CSS", "value", "#login")),
                List.of(), List.of(loc("CSS", "iframe#login")), 20, false, false);

        LocatorHealProposalStore.Proposal p = baseProposal("s-gate", "IFRAME", "CURRENT_STEP");
        p.setPatchKind("IFRAME");
        p.setHealResultStatus("FRAME_PATCH_RUNTIME_APPLIED");
        p.setVerifyStatus("VERIFIED");
        p.setUpdateTargetLocator(false);
        p.setReuseExistingExit(true);
        p.setBoundaryAfterStepId(20);
        p.setNewChain(List.of(Map.of("type", "CSS", "value", "#login")));
        p.setCurrentRootChain(List.of());
        p.setTargetRootChain(List.of(loc("CSS", "iframe#login")));
        p.setBaseSceneFingerprint(FramePatchService.sceneFingerprint(before));
        store.save(p);

        doReturn(Map.of("passed", false, "failedStepName", "点击登录", "errorMessage", "Timeout 12000ms exceeded"))
                .when(framePatchService).verifyPatchedStepsHeadless(any(), anyList());

        Exception ex = assertThrows(Exception.class,
                () -> applyService.applyInternal("s-gate", "CURRENT_STEP", 1, "user1", false));
        assertTrue(String.valueOf(ex.getMessage()).contains("干净回放验证未通过"), "干净回放未通过时拒绝直接落库");
        assertEquals(2, db.size(), "校验失败时事务不落任何新步骤");
        assertEquals("PENDING", p.getStatus());

        Map<String, Object> forced = applyService.applyInternal("s-gate", "CURRENT_STEP", 1, "user1", false, true);
        assertEquals("APPLIED", forced.get("status"), "force=true 时允许用户确认后强制落库");
        assertEquals(3, db.size());
    }

    @Test
    void runtimeAppliedIframePatchAppliesWithoutCleanReplay() {
        db.put(10, row(10, "OPEN_PAGE", 1, new LinkedHashMap<>(Map.of("stepType", "OPEN_PAGE", "url", "http://x"))));
        db.put(20, row(20, "CLICK", 2, new LinkedHashMap<>(Map.of("stepType", "CLICK", "element", customDto("CSS", "#login")))));
        List<TestStep> before = db.values().stream().map(FramePatchService::copyStep).toList();

        FramePatchService.PatchedBuild build = framePatchService.buildPatchedSteps(before, 20, "ACTION_ELEMENT",
                "element", null, null, "登录", List.of(Map.of("type", "CSS", "value", "#login")),
                List.of(), List.of(loc("CSS", "iframe#login")), 20, false, false);

        LocatorHealProposalStore.Proposal live = baseProposal("s-live", "IFRAME", "CURRENT_STEP");
        live.setPatchKind("IFRAME");
        live.setHealResultStatus("FRAME_PATCH_RUNTIME_APPLIED");
        live.setVerifyStatus("VERIFYING");
        live.setUpdateTargetLocator(false);
        live.setReuseExistingExit(true);
        live.setBoundaryAfterStepId(20);
        live.setNewChain(List.of(Map.of("type", "CSS", "value", "#login")));
        live.setCurrentRootChain(List.of());
        live.setTargetRootChain(List.of(loc("CSS", "iframe#login")));
        live.setBaseSceneFingerprint(FramePatchService.sceneFingerprint(before));
        live.setPatchedSteps(build.patchedSteps());
        store.save(live);

        Map<String, Object> applied = applyService.applyInternal("s-live", "CURRENT_STEP", 1, "user1", false);
        assertEquals("APPLIED", applied.get("status"), "现场已继续的补丁不依赖后台干净回放即可采纳");
        assertEquals(3, db.size(), "reuseExistingExit=false 且 emitPostExit=false 时只落 1 个切入步骤");
    }

    @Test
    void multiLegPatchCompressesLcaTransitionsAndRecordsExactBeforeAnchors() {
        List<TestStep> source = List.of(
                row(10, "OPEN_PAGE", 1, new LinkedHashMap<>(Map.of("stepType", "OPEN_PAGE", "url", "http://x"))),
                row(13, "KEYBOARD", 2, new LinkedHashMap<>(Map.of("stepType", "KEYBOARD", "element", customDto("CSS", "#acc")))),
                row(14, "KEYBOARD", 3, new LinkedHashMap<>(Map.of("stepType", "KEYBOARD", "element", customDto("CSS", "#pwd")))),
                row(17, "CLICK", 4, new LinkedHashMap<>(Map.of("stepType", "CLICK", "element", customDto("CSS", "#ok")))),
                row(18, "CLICK", 5, new LinkedHashMap<>(Map.of("stepType", "CLICK", "element", customDto("CSS", "#saveB")))),
                row(19, "CLICK", 6, new LinkedHashMap<>(Map.of("stepType", "CLICK", "element", customDto("CSS", "#outside")))));

        FrameLeg legA = new FrameLeg(13, List.of(loc("CSS", "iframe#A")),
                "ACTION_ELEMENT", "element", null, null, "输入账号", null);
        FrameLeg legB = new FrameLeg(17, List.of(loc("CSS", "iframe#B")),
                "ACTION_ELEMENT", "element", null, null, "点击确定",
                List.of(Map.of("type", "CSS", "value", "#ok-in-B", "score", 100.0)));

        FramePatchService.PatchedBuild build = framePatchService.buildPatchedStepsForLegs(
                source, 13, "ACTION_ELEMENT", "element", null, null, "输入账号",
                List.of(Map.of("type", "CSS", "value", "#acc-should-not-apply")),
                List.of(), List.of(legA, legB), 18, false, true);

        List<Integer> ids = build.patchedSteps().stream().map(TestStep::getId).toList();
        assertEquals(10, ids.size());
        assertEquals(10, ids.get(0));
        assertTrue(ids.get(1) < 0, "切入 A 在第 13 步前");
        assertEquals(13, ids.get(2));
        assertEquals(14, ids.get(3));
        assertTrue(ids.get(4) < 0, "A→B 兄弟切换先退 1 层 EXIT（放在第 17 步前）");
        assertTrue(ids.get(5) < 0, "再进 B 的 ENTER 紧跟其后");
        assertEquals(17, ids.get(6));
        assertEquals(18, ids.get(7));
        assertTrue(ids.get(8) < 0, "整段结束后 B→MAIN 恢复退出放在第 18 步之后、第 19 步之前");
        assertEquals(19, ids.get(9));

        List<Map<String, Object>> inserted = build.insertedPreview().stream()
                .filter(m -> Boolean.TRUE.equals(m.get("inserted"))).toList();
        assertEquals(List.of(13, 17, 17, 19), inserted.stream().map(m -> m.get("beforeStepId")).toList(),
                "预览 beforeStepId 精确对应后端落库位置");
        assertEquals(List.of("ENTER", "EXIT", "ENTER", "RESTORE_EXIT"),
                inserted.stream().map(m -> m.get("phase")).toList());

        Map<String, Object> d13 = HealJson.toMap(build.patchedSteps().get(2).getStepDetail());
        assertEquals("#acc", HealJson.toMap(HealJson.toMap(d13.get("element")).get("customLocator")).get("locatorValue"),
                "首步 preserveInner 时不改内层定位");
        Map<String, Object> d17 = HealJson.toMap(build.patchedSteps().get(6).getStepDetail());
        assertEquals("#ok-in-B", HealJson.toMap(HealJson.toMap(d17.get("element")).get("customLocator")).get("locatorValue"),
                "第二段腿起点步骤写入其跨 iframe 新内层定位");

        FramePatchService.PatchedBuild reuseExitBuild = framePatchService.buildPatchedStepsForLegs(
                source, 13, "ACTION_ELEMENT", "element", null, null, "输入账号",
                null, List.of(), List.of(legA, legB), 18, false, false);
        List<Integer> reuseIds = reuseExitBuild.patchedSteps().stream().map(TestStep::getId).toList();
        assertEquals(9, reuseIds.size(), "复用原退出时不再生成末尾退出步骤");
        assertEquals(19, reuseIds.get(8), "第 18 步后直接接原步骤 19");
    }

    @Test
    void partialPatchItemApplyAndDismissOnlyAffectThatSingleItem() {
        db.put(10, row(10, "OPEN_PAGE", 1, new LinkedHashMap<>(Map.of("stepType", "OPEN_PAGE", "url", "http://x"))));
        db.put(13, row(13, "KEYBOARD", 2, new LinkedHashMap<>(Map.of("stepType", "KEYBOARD", "element", customDto("CSS", "#acc")))));
        db.put(14, row(14, "KEYBOARD", 3, new LinkedHashMap<>(Map.of("stepType", "KEYBOARD", "element", customDto("CSS", "#pwd")))));
        db.put(17, row(17, "CLICK", 4, new LinkedHashMap<>(Map.of("stepType", "CLICK", "element", customDto("CSS", "#ok")))));

        FrameLeg leg0 = new FrameLeg(13, List.of(loc("CSS", "iframe#A")),
                "ACTION_ELEMENT", "element", null, null, "输入账号",
                List.of(Map.of("type", "CSS", "value", "#acc-new", "score", 100.0)));
        FrameLeg leg1 = new FrameLeg(17, List.of(loc("CSS", "iframe#B")),
                "ACTION_ELEMENT", "element", null, null, "点击确定",
                List.of(Map.of("type", "CSS", "value", "#ok-new", "score", 100.0)));

        LocatorHealProposalStore.Proposal p = baseProposal("s-partial", "IFRAME", "CURRENT_STEP");
        p.setStepId(13);
        p.setVerifyStatus("VERIFIED");
        p.setHealResultStatus("FRAME_PATCH_RUNTIME_APPLIED");
        p.setCurrentRootChain(List.of());
        p.setTargetRootChain(List.of(loc("CSS", "iframe#B")));
        p.setNewChain(List.of(Map.of("type", "CSS", "value", "#acc-new", "score", 100.0)));
        p.setFrameLegs(List.of(leg0, leg1));
        p.setReuseExistingExit(true);
        p.setBoundaryAfterStepId(17);
        p.setSessionId(null);
        store.save(p);
        framePatchService.prepareImmediatePreview(p);

        assertEquals(3, p.getInsertedStepsPreview().stream()
                .filter(m -> Boolean.TRUE.equals(m.get("inserted"))).count(), "首段 1 个切入 + 第二段 退A/切B 共 3 个临时步骤");
        assertEquals(2, p.getPatchLocatorItems().size(), "13 和 17 各有 1 个待采纳内层定位项");
        assertEquals(5, p.remainingItemCount());

        applyService.applyPatchItemInternal("s-partial", "LOC:17", 1, "user1");
        assertEquals(4, db.size(), "只采纳第 17 步定位时不新增任何步骤");
        Map<String, Object> detail17 = HealJson.toMap(db.get(17).getStepDetail());
        assertEquals("#ok-new", HealJson.toMap(HealJson.toMap(detail17.get("element")).get("customLocator")).get("locatorValue"));
        Map<String, Object> detail13Before = HealJson.toMap(db.get(13).getStepDetail());
        assertEquals("#acc", HealJson.toMap(HealJson.toMap(detail13Before.get("element")).get("customLocator")).get("locatorValue"),
                "第 13 步定位不受第 17 步单项采纳影响");
        assertEquals(1, p.getPatchLocatorItems().size());
        assertEquals(3, p.getInsertedStepsPreview().stream()
                .filter(m -> Boolean.TRUE.equals(m.get("inserted"))).count(), "临时步骤预览不受影响");

        applyService.dismissPatchItemInternal("s-partial", "LEG1:0", 1);
        assertEquals(4, db.size(), "忽略临时项不写库");
        List<String> remainKeysAfterDismiss = p.getInsertedStepsPreview().stream()
                .filter(m -> Boolean.TRUE.equals(m.get("inserted"))).map(m -> String.valueOf(m.get("itemKey"))).toList();
        assertEquals(List.of("LEG0:0", "LEG1:1"), remainKeysAfterDismiss, "只忽略 LEG1:0，其余临时项保留");

        applyService.applyPatchItemInternal("s-partial", "LEG0:0", 1, "user1");
        assertEquals(5, db.size(), "单独采纳 LEG0:0 只落 1 个 IFRAME 步骤");
        long iframeRowsBeforeFull = db.values().stream().filter(s -> "IFRAME".equals(s.getStepType())).count();
        assertEquals(1, iframeRowsBeforeFull);
        List<String> remainKeysAfterOneTemp = p.getInsertedStepsPreview().stream()
                .filter(m -> Boolean.TRUE.equals(m.get("inserted"))).map(m -> String.valueOf(m.get("itemKey"))).toList();
        assertEquals(List.of("LEG1:1"), remainKeysAfterOneTemp, "已单独采纳的临时项不再出现在剩余预览里");
        assertEquals("PENDING", p.getStatus());

        Map<String, Object> fullApplied = applyService.applyInternal("s-partial", "CURRENT_STEP", 1, "user1", false);
        assertEquals("APPLIED", fullApplied.get("status"));
        long iframeRowsAfterFull = db.values().stream().filter(s -> "IFRAME".equals(s.getStepType())).count();
        assertEquals(2, iframeRowsAfterFull, "后续全量采纳只落剩余 1 个临时项，不重复插已采纳项、也不带回已忽略项");
        Map<String, Object> detail13After = HealJson.toMap(db.get(13).getStepDetail());
        assertEquals("#acc-new", HealJson.toMap(HealJson.toMap(detail13After.get("element")).get("customLocator")).get("locatorValue"),
                "剩余的 LOC:13 定位项被正确落库");
    }

    @Test
    void multiLegLcaUsesRealFrameIdentitiesAndActualEndCurrentFrame() {
        List<TestStep> source = List.of(
                row(20, "KEYBOARD", 1, new LinkedHashMap<>(Map.of("stepType", "KEYBOARD", "element", customDto("CSS", "#acc")))),
                row(21, "CLICK", 2, new LinkedHashMap<>(Map.of("stepType", "CLICK", "element", customDto("CSS", "#btn")))));

        LocatorCandidate aCss1 = loc("CSS", "iframe#a");
        LocatorCandidate aCss2 = loc("CSS", "iframe[id='a']");
        LocatorCandidate bCss = loc("CSS", "#innerB");
        LocatorCandidate aCssAlt = loc("CSS", "iframe[name='aFrame']");

        FrameLeg leg0 = new FrameLeg(20, List.of(aCss1), "ACTION_ELEMENT", "element",
                null, null, "输入账号", null, List.of("FRAME_A_0"), List.of(List.of(aCss1, aCssAlt)));
        FrameLeg leg1 = new FrameLeg(21, List.of(aCss2, bCss), "ACTION_ELEMENT", "element",
                null, null, "点内层", null, List.of("FRAME_A_0", "FRAME_B_1"), List.of(List.of(aCss2), List.of(bCss)));

        FramePatchService.PatchedBuild build = framePatchService.buildPatchedStepsForLegs(
                source, 20, "ACTION_ELEMENT", "element", null, null, "输入账号",
                null, List.of(), List.of(leg0, leg1), 21, false, true,
                new FramePatchService.LevelCtx(List.of(), List.of(), null),
                new FramePatchService.LevelCtx(List.of(), List.of(), null));

        List<Integer> tempPos = new ArrayList<>();
        List<TestStep> steps = build.patchedSteps();
        for (int i = 0; i < steps.size(); i++) if (steps.get(i).getId() < 0) tempPos.add(i);
        assertEquals(2, tempPos.size(), "外层 Frame 身份相同不重退重进（仅首步切A + 第二步前切内层B），边界结束已在主页面不再补恢复EXIT");
        List<Map<String, Object>> tempPreview = build.insertedPreview().stream()
                .filter(m -> Boolean.TRUE.equals(m.get("inserted"))).toList();
        assertEquals(List.of("LEG0:0", "LEG1:0"), tempPreview.stream().map(m -> String.valueOf(m.get("itemKey"))).toList());

        Map<String, Object> outerStepDetail = HealJson.toMap(steps.get(tempPos.get(0)).getStepDetail());
        Map<String, Object> outerEl = (Map<String, Object>) outerStepDetail.get("element");
        Map<String, Object> outerCustom = (Map<String, Object>) outerEl.get("customLocator");
        assertEquals(2, ((List<?>) outerCustom.get("locatorChain")).size(), "外层 A 切入步骤携带多候选 locatorChain");
    }

    private static boolean ObjectsEq(Object a, Object b) {
        return a == null ? b == null : a.equals(b);
    }

    @Test
    void lookaheadBoundaryWrapsCoveredStepsWithSingleIframePairAndAllowsLaterFailure() {
        List<TestStep> source = List.of(
                row(20, "KEYBOARD", 1, new LinkedHashMap<>(Map.of("stepType", "KEYBOARD", "element", customDto("CSS", "#old-account")))),
                row(21, "KEYBOARD", 2, new LinkedHashMap<>(Map.of("stepType", "KEYBOARD", "element", customDto("CSS", "#pwd")))),
                row(22, "CLICK", 3, new LinkedHashMap<>(Map.of("stepType", "CLICK", "element", customDto("CSS", "#in-btn")))),
                row(23, "CLICK", 4, new LinkedHashMap<>(Map.of("stepType", "CLICK", "element", customDto("CSS", "#outside")))));

        // 原内层定位仍可用 -> updateTargetLocator=false，只插一对 iframe 包住 20,21,22，在 23 之前退出
        FramePatchService.PatchedBuild build = framePatchService.buildPatchedSteps(source, 20, "ACTION_ELEMENT",
                "element", null, null, "账号", List.of(Map.of("type", "CSS", "value", "#new-account")),
                List.of(), List.of(loc("CSS", "iframe#login")), 22, false);

        List<TestStep> ordered = build.patchedSteps();
        assertEquals(6, ordered.size(), "1 个切入 + 4 个原步骤 + 1 个退出 = 6");
        assertTrue(ordered.get(0).getId() < 0);
        assertEquals(20, ordered.get(1).getId());
        assertEquals(21, ordered.get(2).getId());
        assertEquals(22, ordered.get(3).getId());
        assertTrue(ordered.get(4).getId() < 0, "EXIT 临时步骤在 22 之后");
        assertEquals(23, ordered.get(5).getId(), "外部步骤 23 在 EXIT 之后");
        assertEquals(2, build.insertedPreview().stream().filter(m -> Boolean.TRUE.equals(m.get("inserted"))).count(),
                "恰好只有切入和退出 2 个真实插入步骤，不是每个步骤都插一对");

        Map<String, Object> targetDetail = HealJson.toMap(ordered.get(1).getStepDetail());
        Map<String, Object> targetEl = ElementDtoPathSupport.findTargetElementMap(targetDetail, "ACTION_ELEMENT", "element", null, null);
        assertEquals("#old-account", HealJson.toMap(targetEl.get("customLocator")).get("locatorValue"),
                "updateTargetLocator=false 时不改动目标内层定位");

        // 片段验证：负 ID 临时步骤 + 20,21,22 均 SUCCESS，后续步骤 23 FAILURE 不影响本补丁通过
        java.util.List<com.mokatest.platform.demos.result.StepResult> results = new ArrayList<>();
        int[] req = {ordered.get(0).getId(), 20, 21, 22, ordered.get(4).getId()};
        for (int id : req) results.add(resultWithStatus(id, com.mokatest.platform.demos.domain.ui.uiEnum.StepExecutionType.SUCCESS));
        results.add(resultWithStatus(23, com.mokatest.platform.demos.domain.ui.uiEnum.StepExecutionType.FAILURE));
        assertTrue(FramePatchService.patchScopeSucceeded(results, List.of(req[0], 20, 21, 22, req[4])),
                "后续未覆盖步骤 23 失败不应阻断本补丁片段通过");
        results.get(2).getResult().setStatus(com.mokatest.platform.demos.domain.ui.uiEnum.StepExecutionType.FAILURE);
        assertFalse(FramePatchService.patchScopeSucceeded(results, List.of(req[0], 20, 21, 22, req[4])),
                "被覆盖步骤 21 失败则片段验证不通过");
    }

    @Test
    void reuseExistingExitEmitsOnlySingleEnterStepWithoutExtraExit() {
        List<TestStep> source = List.of(
                row(20, "KEYBOARD", 1, new LinkedHashMap<>(Map.of("stepType", "KEYBOARD", "element", customDto("CSS", "#acc")))),
                row(21, "IFRAME", 2, new LinkedHashMap<>(Map.of("stepType", "IFRAME", "switchIframeType", "EXIT"))));
        FramePatchService.PatchedBuild build = framePatchService.buildPatchedSteps(source, 20, "ACTION_ELEMENT",
                "element", null, null, "账号", List.of(Map.of("type", "CSS", "value", "#new")),
                List.of(), List.of(loc("CSS", "iframe#login")), 20, false, false);

        long insertedCount = build.patchedSteps().stream().filter(s -> s.getId() != null && s.getId() < 0).count();
        assertEquals(1, insertedCount, "复用原 EXIT 时补丁只包含 1 个切入临时步骤，不额外生成退出步骤");
        assertEquals(20, build.patchedSteps().get(1).getId(), "原 20 步骤保持原位，其后直接是原 IFRAME EXIT");
    }

    @Test
    void inMemoryPatchedStepDetailToStringIsValidJsonForStepStrategies() {
        Map<String, Object> openDetail = new LinkedHashMap<>();
        openDetail.put("stepType", "OPEN_PAGE");
        openDetail.put("url", "https://v1.chaoxing.com/");
        List<TestStep> source = List.of(
                row(10, "OPEN_PAGE", 1, openDetail),
                row(20, "CLICK", 2, new LinkedHashMap<>(Map.of("stepType", "CLICK", "element", customDto("CSS", "#old")))),
                row(21, "KEYBOARD", 3, new LinkedHashMap<>(Map.of("stepType", "KEYBOARD", "element", customDto("CSS", "#pwd")))));
        FramePatchService.PatchedBuild build = framePatchService.buildPatchedSteps(source, 20, "ACTION_ELEMENT",
                "element", null, null, "按钮", List.of(Map.of("type", "CSS", "value", "#new")),
                List.of(), List.of(loc("CSS", "iframe#login")), null, true);

        com.google.gson.Gson gson = new com.google.gson.Gson();
        for (TestStep s : build.patchedSteps()) {
            String asText = s.getStepDetail().toString();
            Map<?, ?> parsed = gson.fromJson(asText, Map.class);
            assertNotNull(parsed, "stepDetail.toString() 必须是合法 JSON 文本而非 Java Map.toString: " + asText);
            if ("OPEN_PAGE".equals(s.getStepType())) {
                var dto = gson.fromJson(asText,
                        com.mokatest.platform.demos.domain.ui.dto.step.OpenPageStepDTO.class);
                assertEquals("https://v1.chaoxing.com/", dto.getUrl());
            }
        }
    }

    private static com.mokatest.platform.demos.result.StepResult resultWithStatus(
            int stepId, com.mokatest.platform.demos.domain.ui.uiEnum.StepExecutionType status) {
        com.mokatest.platform.demos.step.stepImpl.ClickStep s =
                new com.mokatest.platform.demos.step.stepImpl.ClickStep(null,
                        com.mokatest.platform.demos.domain.ui.uiEnum.click.ClickType.SINGLE_CLICK);
        s.setId(stepId);
        com.mokatest.platform.demos.result.StepResult r = new com.mokatest.platform.demos.result.StepResult(s);
        com.mokatest.platform.demos.result.BaseStepResult b = new com.mokatest.platform.demos.result.BaseStepResult();
        b.setStatus(status);
        r.setResult(b);
        return r;
    }

    private LocatorHealProposalStore.Proposal baseProposal(String id, String patchKind, String scope) {
        LocatorHealProposalStore.Proposal p = new LocatorHealProposalStore.Proposal();
        p.setSuggestionId(id);
        p.setPatchId(id);
        p.setProjectId(1);
        p.setSceneId(10);
        p.setStepId(20);
        p.setStepName("测试步骤");
        p.setTargetType("ACTION_ELEMENT");
        p.setElementField("element");
        p.setElementName("按钮");
        p.setPatchKind(patchKind);
        p.setScopeUsed(scope);
        p.setCreatedAt(System.currentTimeMillis());
        p.setExpiresAt(System.currentTimeMillis() + 60000);
        p.setStatus("PENDING");
        return p;
    }
}
