package com.mokatest.platform.demos.ai.heal;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.mokatest.platform.demos.config.saTokenConfig.ProjectContextHolder;
import com.mokatest.platform.demos.domain.ui.Element;
import com.mokatest.platform.demos.domain.ui.LocatorCandidate;
import com.mokatest.platform.demos.domain.ui.Scene;
import com.mokatest.platform.demos.domain.ui.TestStep;
import com.mokatest.platform.demos.domain.ui.uiEnum.DebuggerState;
import com.mokatest.platform.demos.element.ElementProcessor;
import com.mokatest.platform.demos.exception.BusinessException;
import com.mokatest.platform.demos.manager.DebugSessionManager;
import com.mokatest.platform.demos.mapper.ElementMapper;
import com.mokatest.platform.demos.mapper.SceneMapper;
import com.mokatest.platform.demos.mapper.TestStepMapper;
import com.mokatest.platform.demos.storage.FileStorageService;
import com.mokatest.platform.demos.util.JsonbEnvelopeUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Slf4j
@Service
@RequiredArgsConstructor
public class LocatorHealApplyService {

    private final LocatorHealProposalStore proposalStore;
    private final TestStepMapper testStepMapper;
    private final ElementMapper elementMapper;
    private final SceneMapper sceneMapper;
    private final DebugSessionManager debugSessionManager;
    private final FileStorageService fileStorageService;
    private final FramePatchService framePatchService;

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> apply(String suggestionId, String scope) {
        return apply(suggestionId, scope, false);
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> apply(String suggestionId, String scope, boolean force) {
        Integer projectId = ProjectContextHolder.getProjectId();
        String loginId = currentLoginId();
        return applyInternal(suggestionId, scope, projectId, loginId, true, force);
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> rollback(String suggestionId) {
        Integer projectId = ProjectContextHolder.getProjectId();
        String loginId = currentLoginId();
        return rollbackInternal(suggestionId, projectId, loginId, true);
    }

    Map<String, Object> applyInternal(String suggestionId, String scope, Integer projectId,
                                      String loginId, boolean checkPermissions) {
        return applyInternal(suggestionId, scope, projectId, loginId, checkPermissions, false);
    }

    Map<String, Object> applyInternal(String suggestionId, String scope, Integer projectId,
                                      String loginId, boolean checkPermissions, boolean force) {
        LocatorHealProposalStore.Proposal p = requireProposal(suggestionId, projectId);
        boolean isFramePatch = "IFRAME".equals(p.getPatchKind());
        String normalizedScope = isFramePatch ? "CURRENT_STEP"
                : ("LIBRARY".equalsIgnoreCase(scope) ? "LIBRARY" : "CURRENT_STEP");

        if ("APPLIED".equals(p.getStatus())) {
            return resultMap(p, normalizedScope, true);
        }
        boolean runtimeAppliedPatch = "FRAME_PATCH_RUNTIME_APPLIED".equals(p.getHealResultStatus());
        if (isFramePatch && !"VERIFIED".equals(p.getVerifyStatus()) && !runtimeAppliedPatch) {
            throw new BusinessException("跨 iframe 补丁尚未通过验证，不能应用");
        }
        requireSceneOwned(p);
        checkSceneNotRunning(p.getSceneId());
        if ("LIBRARY".equals(normalizedScope)) {
            if (checkPermissions) StpUtil.checkPermission("auto:element:update");
            if (p.getElementId() == null) {
                throw new BusinessException("该建议未关联公共元素 ID，只能应用到当前步骤");
            }
        }

        if (isFramePatch) {
            applyFramePatch(p, loginId, force);
        } else {
            applyLocatorSuggestion(p, normalizedScope, loginId);
        }

        p.setStatus("APPLIED");
        p.setScopeUsed(normalizedScope);
        log.info("[AiHeal] 采纳定位修复 suggestionId={} scope={} stepId={}", p.getSuggestionId(), normalizedScope, p.getStepId());
        return resultMap(p, normalizedScope, false);
    }

    Map<String, Object> rollbackInternal(String suggestionId, Integer projectId, String loginId,
                                         boolean checkPermissions) {
        LocatorHealProposalStore.Proposal p = requireProposal(suggestionId, projectId);
        if (!"APPLIED".equals(p.getStatus())) {
            throw new BusinessException("该建议当前未处于已应用状态，无需回滚");
        }
        requireSceneOwned(p);
        checkSceneNotRunning(p.getSceneId());

        if ("LIBRARY".equals(p.getScopeUsed())) {
            if (checkPermissions) StpUtil.checkPermission("auto:element:update");
            Element lib = requireLibraryElement(p);
            List<LocatorCandidate> originalChain = copyCandidates(p.getOriginalLibraryChain());
            lib.setLocatorChain(originalChain);
            if (originalChain.isEmpty()) {
                lib.setLocatorType(null);
                lib.setLocatorValue(null);
            } else {
                ElementProcessor.syncLocatorChain(lib);
            }
            lib.setUpdateUserId(loginId);
            elementMapper.updateById(lib);
        } else if ("IFRAME".equals(p.getPatchKind())) {
            List<TestStep> current = framePatchService.loadSceneSteps(p.getSceneId());
            if (!Objects.equals(FramePatchService.sceneFingerprint(current), p.getAppliedSceneFingerprint())) {
                throw new BusinessException("补丁应用后场景步骤又有改动，请手动检查回退，避免覆盖后续修改");
            }
            if (p.getInsertedStepIds() != null && !p.getInsertedStepIds().isEmpty()) {
                testStepMapper.delete(new QueryWrapper<TestStep>().in("id", p.getInsertedStepIds()));
            }
            if (p.getOriginalStepSnapshots() != null) {
                for (Map.Entry<Integer, Map<String, Object>> entry : p.getOriginalStepSnapshots().entrySet()) {
                    Map<String, Object> snap = entry.getValue();
                    Object detailJson = snap.get("stepDetailJson");
                    TestStep update = new TestStep();
                    update.setId(entry.getKey());
                    update.setOrderIndex(asInteger(snap.get("orderIndex")));
                    update.setStepDetail(detailJson != null ? HealJson.toMap(detailJson.toString()) : null);
                    update.setUpdateUserId(loginId);
                    testStepMapper.updateById(update);
                }
            }
        } else {
            TestStep dbStep = testStepMapper.selectById(p.getStepId());
            if (dbStep == null) throw new BusinessException("原步骤已被删除，无法回滚步骤定位");
            TestStep update = new TestStep();
            update.setId(dbStep.getId());
            update.setStepDetail(HealJson.toMap(p.getOriginalStepDetailJson()));
            update.setUpdateUserId(loginId);
            testStepMapper.updateById(update);
        }

        p.setStatus("PENDING");
        p.setScopeUsed(null);
        if ("IFRAME".equals(p.getPatchKind())) {
            p.getAppliedItemKeys().clear();
            p.getDismissedItemKeys().clear();
            p.setAppliedSceneFingerprint(null);
            p.setInsertedStepIds(new ArrayList<>());
            p.setOriginalStepSnapshots(new LinkedHashMap<>());
            framePatchService.prepareImmediatePreview(p);
            framePatchService.pushPatchResult(p);
        }
        log.info("[AiHeal] 回滚定位修复 suggestionId={}", suggestionId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("suggestionId", suggestionId);
        out.put("sceneId", p.getSceneId());
        out.put("rolledBack", true);
        return out;
    }

    private void applyLocatorSuggestion(LocatorHealProposalStore.Proposal p, String scope, String loginId) {
        TestStep dbStep = testStepMapper.selectById(p.getStepId());
        if (dbStep == null || !String.valueOf(p.getSceneId()).equals(dbStep.getScenarioId())
                || !String.valueOf(p.getProjectId()).equals(dbStep.getProjectId())) {
            throw new BusinessException("目标步骤不存在、已删除或不属于当前场景");
        }
        Map<String, Object> detail = HealJson.toMap(dbStep.getStepDetail());
        if (detail == null) throw new BusinessException("目标步骤参数为空");

        if ("CURRENT_STEP".equals(scope)) {
            Map<String, Object> targetMap = ElementDtoPathSupport.findTargetElementMap(detail, p.getTargetType(),
                    p.getElementField(), p.getAssertLocation(), p.getAssertIndex());
            if (targetMap == null) throw new BusinessException("步骤中的目标元素定位字段已不存在");
            verifyTargetUnchanged(targetMap, p.getTargetFingerprint());
            p.setOriginalStepDetailJson(JsonbEnvelopeUtils.toCleanJson(dbStep.getStepDetail()));
            ElementDtoPathSupport.applyCustomChainToTarget(detail, p.getTargetType(), p.getElementField(),
                    p.getAssertLocation(), p.getAssertIndex(), p.getNewChain(), p.getElementName());
            TestStep update = new TestStep();
            update.setId(dbStep.getId());
            update.setStepDetail(detail);
            update.setUpdateUserId(loginId);
            testStepMapper.updateById(update);
            return;
        }

        Element lib = requireLibraryElement(p);
        verifyTargetUnchangedByElement(targetMapOrNull(detail, p), p.getTargetFingerprint());
        p.setOriginalLibraryChain(copyCandidates(ElementProcessor.resolveChain(lib)));
        List<Map<String, Object>> libChainMaps = HealJson.fromLocatorCandidates(ElementProcessor.resolveChain(lib));
        List<Map<String, Object>> merged = HealJson.mergeChains(p.getNewChain(), libChainMaps);
        lib.setLocatorChain(HealJson.toLocatorCandidates(merged));
        ElementProcessor.syncLocatorChain(lib);
        lib.setUpdateUserId(loginId);
        elementMapper.updateById(lib);
    }

    private void applyFramePatch(LocatorHealProposalStore.Proposal p, String loginId, boolean force) {
        List<TestStep> current = framePatchService.loadSceneSteps(p.getSceneId());
        if (current.isEmpty()) {
            throw new BusinessException("场景步骤为空，无法应用补丁");
        }
        if (!Objects.equals(FramePatchService.sceneFingerprint(current), p.getBaseSceneFingerprint())) {
            log.info("[AiHeal] C 补丁基准指纹已变化，基于最新步骤重新对齐 suggestionId={}", p.getSuggestionId());
        }
        framePatchService.prepareImmediatePreview(p);
        current = framePatchService.loadSceneSteps(p.getSceneId());
        List<TestStep> patched = p.getPatchedSteps();
        if (patched == null || patched.isEmpty()) {
            throw new BusinessException("补丁步骤数据缺失，无法应用");
        }

        boolean hasPendingTempSteps = patched.stream().anyMatch(s -> s != null && s.getId() != null && s.getId() < 0);
        if (hasPendingTempSteps && !force) {
            Map<String, Object> check = framePatchService.verifyPatchedStepsHeadless(p, patched);
            if (!Boolean.TRUE.equals(check.get("passed"))) {
                String failedName = String.valueOf(check.getOrDefault("failedStepName", ""));
                String err = String.valueOf(check.getOrDefault("errorMessage", ""));
                log.warn("[AiHeal] 补丁采纳前干净回放未通过 suggestionId={} failedStep={}: {}",
                        p.getSuggestionId(), failedName, err);
                throw new BusinessException("干净回放验证未通过" +
                        (failedName.isBlank() ? "" : "（失败步骤「" + failedName + "」）") +
                        "：" + HealJson.abbreviate(err, 300) + "。可点「强制落库」或返回调整建议");
            }
            p.setVerifyStatus("VERIFIED");
            p.setVerifyError("");
        }

        try {
            byte[] backup = JsonbEnvelopeUtils.toCleanJson(current).getBytes(StandardCharsets.UTF_8);
            String backupId = fileStorageService.upload(backup,
                    "locator-heal/backup/" + p.getProjectId() + "/" + p.getSceneId() + "/" + p.getSuggestionId() + ".json");
            p.setBackupFileId(backupId);
        } catch (Exception e) {
            log.warn("[AiHeal] 上传补丁前备份失败（继续使用内存精确回滚记录） suggestionId={}: {}", p.getSuggestionId(), e.getMessage());
        }

        Map<Integer, TestStep> originalById = new HashMap<>();
        Map<Integer, Map<String, Object>> snapshots = p.getOriginalStepSnapshots() != null
                ? new LinkedHashMap<>(p.getOriginalStepSnapshots()) : new LinkedHashMap<>();
        for (TestStep s : current) {
            originalById.put(s.getId(), s);
            if (!snapshots.containsKey(s.getId())) {
                Map<String, Object> snap = new HashMap<>();
                snap.put("stepDetailJson", JsonbEnvelopeUtils.toCleanJson(s.getStepDetail()));
                snap.put("orderIndex", s.getOrderIndex());
                snapshots.put(s.getId(), snap);
            }
        }
        p.setOriginalStepSnapshots(snapshots);

        List<Integer> insertedIds = p.getInsertedStepIds() != null
                ? new ArrayList<>(p.getInsertedStepIds()) : new ArrayList<>();
        for (TestStep patchedStep : patched) {
            Integer pid = patchedStep.getId();
            if (pid == null || pid < 0) {
                TestStep insert = FramePatchService.copyStep(patchedStep);
                insert.setId(null);
                insert.setCreateUserId(loginId);
                insert.setUpdateUserId(loginId);
                insert.setStepDetail(HealJson.toMap(patchedStep.getStepDetail()));
                testStepMapper.insert(insert);
                insertedIds.add(insert.getId());
            } else {
                TestStep orig = originalById.get(pid);
                if (orig == null) continue;
                boolean orderChanged = !Objects.equals(orig.getOrderIndex(), patchedStep.getOrderIndex());
                boolean detailChanged = !Objects.equals(
                        JsonbEnvelopeUtils.toCleanJson(orig.getStepDetail()),
                        JsonbEnvelopeUtils.toCleanJson(patchedStep.getStepDetail()));
                if (orderChanged || detailChanged) {
                    TestStep update = new TestStep();
                    update.setId(pid);
                    if (orderChanged) update.setOrderIndex(patchedStep.getOrderIndex());
                    if (detailChanged) update.setStepDetail(HealJson.toMap(patchedStep.getStepDetail()));
                    update.setUpdateUserId(loginId);
                    testStepMapper.updateById(update);
                }
            }
        }
        p.setInsertedStepIds(insertedIds);
        List<TestStep> after = framePatchService.loadSceneSteps(p.getSceneId());
        p.setAppliedSceneFingerprint(FramePatchService.sceneFingerprint(after));
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> applyPatchItem(String suggestionId, String itemKey) {
        Integer projectId = ProjectContextHolder.getProjectId();
        String loginId = currentLoginId();
        return applyPatchItemInternal(suggestionId, itemKey, projectId, loginId);
    }

    Map<String, Object> applyPatchItemInternal(String suggestionId, String itemKey, Integer projectId, String loginId) {
        LocatorHealProposalStore.Proposal p = requireProposal(suggestionId, projectId);
        if (!"IFRAME".equals(p.getPatchKind())) {
            throw new BusinessException("非结构补丁不支持按临时步骤项采纳");
        }
        requireSceneOwned(p);
        checkSceneNotRunning(p.getSceneId());
        if (itemKey == null || itemKey.isBlank()) {
            throw new BusinessException("缺少要采纳的项标识 itemKey");
        }
        synchronized (p) {
            if ("PENDING".equals(p.getStatus())) {
                Map<String, Object> locItem = findMapByKey(p.getPatchLocatorItems(), itemKey);
                Map<String, Object> tempItem = findInsertedPreviewByKey(p.getInsertedStepsPreview(), itemKey);
                if (locItem == null && tempItem == null) {
                    throw new BusinessException("该项已处理或不在当前待采纳列表中，请刷新步骤后重试");
                }
                ensurePatchBackupAndSnapshots(p, loginId);

                if (locItem != null) {
                    applySinglePatchLocatorItem(p, locItem, loginId);
                } else {
                    applySinglePatchTempStep(p, tempItem, loginId);
                }
                if (!p.getAppliedItemKeys().contains(itemKey)) p.getAppliedItemKeys().add(itemKey);
            }
            framePatchService.prepareImmediatePreview(p);
            if ("PENDING".equals(p.getStatus()) && p.remainingItemCount() == 0) {
                p.setStatus("APPLIED");
                p.setScopeUsed("CURRENT_STEP");
                p.setAppliedSceneFingerprint(FramePatchService.sceneFingerprint(
                        framePatchService.loadSceneSteps(p.getSceneId())));
            }
            proposalStore.save(p);
        }
        framePatchService.pushPatchResult(p);
        return p.toPublicMessage();
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> dismissPatchItem(String suggestionId, String itemKey) {
        return dismissPatchItemInternal(suggestionId, itemKey, ProjectContextHolder.getProjectId());
    }

    Map<String, Object> dismissPatchItemInternal(String suggestionId, String itemKey, Integer projectId) {
        LocatorHealProposalStore.Proposal p = requireProposal(suggestionId, projectId);
        if (!"IFRAME".equals(p.getPatchKind())) {
            throw new BusinessException("非结构补丁不支持按临时步骤项忽略");
        }
        requireSceneOwned(p);
        if (itemKey == null || itemKey.isBlank()) {
            throw new BusinessException("缺少要忽略的项标识 itemKey");
        }
        synchronized (p) {
            if ("PENDING".equals(p.getStatus()) && !p.getDismissedItemKeys().contains(itemKey)) {
                p.getDismissedItemKeys().add(itemKey);
            }
            framePatchService.prepareImmediatePreview(p);
            if ("PENDING".equals(p.getStatus()) && p.remainingItemCount() == 0) {
                boolean anyApplied = p.getAppliedItemKeys() != null && !p.getAppliedItemKeys().isEmpty();
                p.setStatus(anyApplied ? "APPLIED" : "IGNORED");
                if (anyApplied) {
                    p.setScopeUsed("CURRENT_STEP");
                    p.setAppliedSceneFingerprint(FramePatchService.sceneFingerprint(
                            framePatchService.loadSceneSteps(p.getSceneId())));
                }
            }
            proposalStore.save(p);
        }
        framePatchService.pushPatchResult(p);
        return p.toPublicMessage();
    }

    private void applySinglePatchLocatorItem(LocatorHealProposalStore.Proposal p, Map<String, Object> locItem,
                                             String loginId) {
        Integer stepId = asInteger(locItem.get("stepId"));
        TestStep dbStep = testStepMapper.selectById(stepId);
        if (dbStep == null || !String.valueOf(p.getSceneId()).equals(dbStep.getScenarioId())) {
            throw new BusinessException("目标步骤不存在或已删除，无法采纳该项定位修复");
        }
        Map<String, Object> detail = HealJson.toMap(dbStep.getStepDetail());
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> newChain = (List<Map<String, Object>>) locItem.get("newChain");
        ElementDtoPathSupport.applyCustomChainToTarget(detail,
                (String) locItem.get("targetType"), (String) locItem.get("elementField"),
                (String) locItem.get("assertLocation"), asInteger(locItem.get("assertIndex")),
                newChain, (String) locItem.get("fallbackName"));
        TestStep update = new TestStep();
        update.setId(dbStep.getId());
        update.setStepDetail(detail);
        update.setUpdateUserId(loginId);
        testStepMapper.updateById(update);
        log.info("[AiHeal] 单独采纳补丁内定位项 suggestionId={} itemKey={} stepId={}",
                p.getSuggestionId(), locItem.get("itemKey"), stepId);
    }

    private void applySinglePatchTempStep(LocatorHealProposalStore.Proposal p, Map<String, Object> tempItem,
                                          String loginId) {
        Integer tempStepId = asInteger(tempItem.get("tempStepId"));
        TestStep tempStep = null;
        if (p.getPatchedSteps() != null) {
            for (TestStep s : p.getPatchedSteps()) {
                if (Objects.equals(s.getId(), tempStepId)) tempStep = s;
            }
        }
        if (tempStep == null) {
            throw new BusinessException("临时步骤数据缺失，无法单独采纳");
        }
        List<TestStep> current = framePatchService.loadSceneSteps(p.getSceneId());
        Integer pid = tempStep.getParentId() == null ? 0 : tempStep.getParentId();
        int maxOrder = 0;
        Integer beforeOrder = null;
        Integer beforeStepId = asInteger(tempItem.get("beforeStepId"));
        for (TestStep s : current) {
            Integer spid = s.getParentId() == null ? 0 : s.getParentId();
            if (!pid.equals(spid) || s.getOrderIndex() == null) continue;
            maxOrder = Math.max(maxOrder, s.getOrderIndex());
            if (beforeStepId != null && beforeStepId > 0 && Objects.equals(s.getId(), beforeStepId)) {
                beforeOrder = s.getOrderIndex();
            }
        }
        int newOrder = beforeOrder != null ? beforeOrder : maxOrder + 1;
        testStepMapper.update(null, new UpdateWrapper<TestStep>()
                .setSql("order_index = order_index + 1")
                .eq("scenario_id", String.valueOf(p.getSceneId()))
                .eq("parent_id", pid)
                .ge("order_index", newOrder));

        TestStep insert = FramePatchService.copyStep(tempStep);
        insert.setId(null);
        insert.setParentId(pid);
        insert.setOrderIndex(newOrder);
        insert.setCreateUserId(loginId);
        insert.setUpdateUserId(loginId);
        insert.setStepDetail(HealJson.toMap(tempStep.getStepDetail()));
        testStepMapper.insert(insert);
        if (p.getInsertedStepIds() == null) p.setInsertedStepIds(new ArrayList<>());
        p.getInsertedStepIds().add(insert.getId());
        log.info("[AiHeal] 单独采纳临时步骤 suggestionId={} itemKey={} tempId={} 新步骤id={} order={}",
                p.getSuggestionId(), tempItem.get("itemKey"), tempStepId, insert.getId(), newOrder);
    }

    private void ensurePatchBackupAndSnapshots(LocatorHealProposalStore.Proposal p, String loginId) {
        List<TestStep> current = framePatchService.loadSceneSteps(p.getSceneId());
        if (p.getBackupFileId() == null) {
            try {
                byte[] backup = JsonbEnvelopeUtils.toCleanJson(current).getBytes(StandardCharsets.UTF_8);
                p.setBackupFileId(fileStorageService.upload(backup,
                        "locator-heal/backup/" + p.getProjectId() + "/" + p.getSceneId() + "/" + p.getSuggestionId() + ".json"));
            } catch (Exception e) {
                log.warn("[AiHeal] 上传单项补丁前备份失败（继续使用内存快照） suggestionId={}: {}", p.getSuggestionId(), e.getMessage());
            }
        }
        if (p.getOriginalStepSnapshots() == null) p.setOriginalStepSnapshots(new LinkedHashMap<>());
        for (TestStep s : current) {
            if (!p.getOriginalStepSnapshots().containsKey(s.getId())) {
                Map<String, Object> snap = new HashMap<>();
                snap.put("stepDetailJson", JsonbEnvelopeUtils.toCleanJson(s.getStepDetail()));
                snap.put("orderIndex", s.getOrderIndex());
                p.getOriginalStepSnapshots().put(s.getId(), snap);
            }
        }
    }

    private static Map<String, Object> findMapByKey(List<Map<String, Object>> list, String key) {
        if (list == null || key == null) return null;
        for (Map<String, Object> m : list) {
            if (m != null && key.equals(String.valueOf(m.get("itemKey")))) return m;
        }
        return null;
    }

    private static Map<String, Object> findInsertedPreviewByKey(List<Map<String, Object>> list, String key) {
        Map<String, Object> m = findMapByKey(list, key);
        if (m != null && Boolean.FALSE.equals(m.get("inserted"))) return null;
        return m;
    }

    private Element requireLibraryElement(LocatorHealProposalStore.Proposal p) {
        if (p.getElementId() == null) throw new BusinessException("缺少公共元素 ID");
        Element lib = elementMapper.selectById(p.getElementId());
        if (lib == null || !String.valueOf(p.getProjectId()).equals(lib.getProjectId())) {
            throw new BusinessException("公共元素不存在或不属于当前项目");
        }
        if ("FOLDER".equals(String.valueOf(lib.getElementType()))) {
            throw new BusinessException("目标公共元素 ID 对应的是目录而非元素");
        }
        return lib;
    }

    private void verifyTargetUnchanged(Map<String, Object> targetMap, String expectedFingerprint) {
        if (expectedFingerprint != null && !expectedFingerprint.isBlank()
                && !expectedFingerprint.equals(HealJson.locatorFingerprint(targetMap))) {
            throw new BusinessException("目标步骤的定位在建议生成后已被修改，请重新调试确认后再采纳");
        }
    }

    private void verifyTargetUnchangedByElement(Map<String, Object> targetMap, String expectedFingerprint) {
        if (targetMap != null) verifyTargetUnchanged(targetMap, expectedFingerprint);
    }

    private Map<String, Object> targetMapOrNull(Map<String, Object> detail, LocatorHealProposalStore.Proposal p) {
        return ElementDtoPathSupport.findTargetElementMap(detail, p.getTargetType(), p.getElementField(),
                p.getAssertLocation(), p.getAssertIndex());
    }

    private LocatorHealProposalStore.Proposal requireProposal(String suggestionId, Integer projectId) {
        if (projectId == null) throw new BusinessException("缺少项目上下文（X-Project-Id）");
        LocatorHealProposalStore.Proposal p = proposalStore.get(suggestionId);
        if (p == null || !Objects.equals(p.getProjectId(), projectId)) {
            throw new BusinessException("修复建议不存在、已过期或不属于当前项目，请重新触发自愈");
        }
        return p;
    }

    private void requireSceneOwned(LocatorHealProposalStore.Proposal p) {
        Scene scene = sceneMapper.selectById(p.getSceneId());
        if (scene == null || !String.valueOf(p.getProjectId()).equals(scene.getProjectId())) {
            throw new BusinessException("场景不存在或不属于当前项目");
        }
    }

    private void checkSceneNotRunning(Integer sceneId) {
        DebuggerState state = debugSessionManager.getDebugStateBySceneId(sceneId);
        if (state == DebuggerState.RUNNING || state == DebuggerState.STEPPING) {
            throw new BusinessException("场景正在调试运行中，请先暂停后再修改步骤");
        }
    }

    private Map<String, Object> resultMap(LocatorHealProposalStore.Proposal p, String scope, boolean idempotent) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("suggestionId", p.getSuggestionId());
        out.put("scope", scope);
        out.put("sceneId", p.getSceneId());
        out.put("stepId", p.getStepId());
        out.put("status", p.getStatus());
        out.put("idempotent", idempotent);
        return out;
    }

    private static List<LocatorCandidate> copyCandidates(List<LocatorCandidate> source) {
        List<LocatorCandidate> out = new ArrayList<>();
        if (source == null) return out;
        for (LocatorCandidate c : source) {
            if (c == null) continue;
            LocatorCandidate copy = new LocatorCandidate();
            copy.setType(c.getType());
            copy.setValue(c.getValue());
            copy.setScore(c.getScore());
            out.add(copy);
        }
        return out;
    }

    private static String currentLoginId() {
        try {
            return StpUtil.getLoginIdAsString();
        } catch (Exception e) {
            return null;
        }
    }

    private static Integer asInteger(Object o) {
        if (o == null) return null;
        if (o instanceof Number n) return n.intValue();
        try {
            return Integer.valueOf(o.toString());
        } catch (Exception e) {
            return null;
        }
    }
}
