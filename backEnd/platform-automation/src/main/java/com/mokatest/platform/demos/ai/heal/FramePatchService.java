package com.mokatest.platform.demos.ai.heal;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.mokatest.platform.demos.ai.browser.BrowserExploreModels;
import com.mokatest.platform.demos.ai.browser.LocatorParser;
import com.mokatest.platform.demos.config.DebugWebSocketHandler;
import com.mokatest.platform.demos.debug.PlaywrightDraftReplaySession;
import com.mokatest.platform.demos.domain.ui.LocatorCandidate;
import com.mokatest.platform.demos.domain.ui.SceneSetting;
import com.mokatest.platform.demos.domain.ui.TestStep;
import com.mokatest.platform.demos.mapper.TestStepMapper;
import com.mokatest.platform.demos.step.Node.StepBuilder;
import com.mokatest.platform.demos.step.Node.StepTreeNode;
import com.mokatest.platform.demos.storage.FileStorageService;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Slf4j
@Service
@RequiredArgsConstructor
public class FramePatchService {

    private final TestStepMapper testStepMapper;
    private final FileStorageService fileStorageService;
    private final StepBuilder stepBuilder;
    private final LocatorHealProposalStore proposalStore;

    private final ExecutorService verifyExecutor = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "ai-locator-frame-patch-verify");
        t.setDaemon(true);
        return t;
    });
    private final java.util.Set<String> verifyingInFlight = java.util.concurrent.ConcurrentHashMap.newKeySet();

    @PreDestroy
    public void shutdown() {
        verifyExecutor.shutdownNow();
    }

    public List<TestStep> loadSceneSteps(Integer sceneId) {
        QueryWrapper<TestStep> qw = new QueryWrapper<>();
        qw.eq("scenario_id", String.valueOf(sceneId));
        List<TestStep> list = testStepMapper.selectList(qw);
        return list == null ? new ArrayList<>() : list;
    }

    public List<LocatorCandidate> computeRootFrameChain(com.microsoft.playwright.Page page,
                                                         com.microsoft.playwright.Frame targetFrame) {
        List<List<LocatorCandidate>> groups = computeRootFrameCandidateGroups(page, targetFrame);
        if (groups == null) return null;
        List<LocatorCandidate> chain = new ArrayList<>();
        for (List<LocatorCandidate> g : groups) chain.add(g.get(0));
        return chain;
    }

    public List<String> computeFrameIdentities(com.microsoft.playwright.Page page,
                                               com.microsoft.playwright.Frame targetFrame) {
        List<com.microsoft.playwright.Frame> rootToLeaf = rootFramesTo(page, targetFrame);
        if (rootToLeaf == null) return null;
        List<String> ids = new ArrayList<>();
        for (com.microsoft.playwright.Frame f : rootToLeaf) {
            String url = safeFrameUrl(f);
            if (!HealJson.isBlank(url)) {
                int q = url.indexOf('?');
                int h = url.indexOf('#');
                int cut = q >= 0 && h >= 0 ? Math.min(q, h) : Math.max(q, h);
                if (cut >= 0) url = url.substring(0, cut);
            }
            ids.add(url + "#" + f.name() + "#" + ids.size());
        }
        return ids;
    }

    public List<List<LocatorCandidate>> computeRootFrameCandidateGroups(com.microsoft.playwright.Page page,
                                                                        com.microsoft.playwright.Frame targetFrame) {
        List<com.microsoft.playwright.Frame> rootToLeaf = rootFramesTo(page, targetFrame);
        if (rootToLeaf == null) return null;
        List<List<LocatorCandidate>> groups = new ArrayList<>();
        com.microsoft.playwright.Frame parent = page.mainFrame();
        for (com.microsoft.playwright.Frame child : rootToLeaf) {
            List<LocatorCandidate> cands = findFrameContainerCandidates(parent, child);
            if (cands.isEmpty()) return null;
            groups.add(cands);
            parent = child;
        }
        return groups;
    }

    private List<com.microsoft.playwright.Frame> rootFramesTo(com.microsoft.playwright.Page page,
                                                             com.microsoft.playwright.Frame targetFrame) {
        if (page == null || targetFrame == null || targetFrame.isDetached()) return null;
        List<com.microsoft.playwright.Frame> rootToLeaf = new ArrayList<>();
        com.microsoft.playwright.Frame cur = targetFrame;
        while (cur != null && !cur.equals(page.mainFrame())) {
            rootToLeaf.add(cur);
            cur = cur.parentFrame();
        }
        if (cur == null && !targetFrame.equals(page.mainFrame())) return null;
        Collections.reverse(rootToLeaf);
        return rootToLeaf;
    }

    private List<LocatorCandidate> findFrameContainerCandidates(com.microsoft.playwright.Frame parent,
                                                                com.microsoft.playwright.Frame child) {
        List<LocatorCandidate> found = new ArrayList<>();
        try {
            com.microsoft.playwright.ElementHandle handle = child.frameElement();
            if (handle == null) return found;
            String id = safeAttr(handle, "id");
            String name = safeAttr(handle, "name");
            String src = safeAttr(handle, "src");
            String title = safeAttr(handle, "title");
            List<String> selectors = new ArrayList<>();
            if (!HealJson.isBlank(id)) selectors.add("iframe[id=\"" + escapeAttr(id.trim()) + "\"]");
            if (!HealJson.isBlank(name)) selectors.add("iframe[name=\"" + escapeAttr(name.trim()) + "\"]");
            if (!HealJson.isBlank(title)) selectors.add("iframe[title=\"" + escapeAttr(title.trim()) + "\"]");
            if (!HealJson.isBlank(src)) {
                String cleanSrc = src.trim();
                if (!cleanSrc.startsWith("about:")) {
                    if (cleanSrc.length() <= 200 && !cleanSrc.contains(" ")) {
                        selectors.add("iframe[src=\"" + escapeAttr(cleanSrc) + "\"]");
                    } else {
                        String prefix = cleanSrc.split("\\s+")[0];
                        int q = prefix.indexOf('?');
                        if (q > 30) prefix = prefix.substring(0, q);
                        if (prefix.length() >= 20) {
                            selectors.add("iframe[src^=\"" + escapeAttr(prefix) + "\"]");
                        }
                    }
                }
            }
            String structuralCss = structuralCssPath(handle);
            if (!HealJson.isBlank(structuralCss)) selectors.add(structuralCss);
            for (String selector : selectors) {
                try {
                    com.microsoft.playwright.Locator loc = parent.locator(selector);
                    if (loc.count() != 1) continue;
                    com.microsoft.playwright.ElementHandle candidate = loc.elementHandle(
                            new com.microsoft.playwright.Locator.ElementHandleOptions().setTimeout(1500));
                    if (candidate == null) continue;
                    com.microsoft.playwright.Frame contentFrame = candidate.contentFrame();
                    if (contentFrame != null && (contentFrame.equals(child)
                            || (Objects.equals(contentFrame.name(), child.name())
                            && Objects.equals(contentFrame.url(), child.url())))) {
                        LocatorCandidate out = new LocatorCandidate();
                        out.setType("CSS");
                        out.setValue(selector);
                        out.setScore(selector.equals(structuralCss) ? 85.0 : 95.0);
                        found.add(out);
                    }
                } catch (Exception ignoreOneSelector) {
                    // 单个候选选择器查询异常时继续尝试后续选择器
                }
            }
        } catch (Exception e) {
            log.warn("[AiHeal] 提取 iframe 容器多候选定位失败 frame={}: {}", safeFrameUrl(child), e.getMessage());
        }
        return found;
    }

    private static String structuralCssPath(com.microsoft.playwright.ElementHandle handle) {
        try {
            Object result = handle.evaluate(
                    "el => {"
                            + "const parts = []; let cur = el;"
                            + "while (cur && cur.nodeType === 1 && cur.tagName.toLowerCase() !== 'html') {"
                            + "  let part = cur.tagName.toLowerCase(); const parent = cur.parentElement;"
                            + "  if (parent) {"
                            + "    const same = Array.from(parent.children).filter(c => c.tagName === cur.tagName);"
                            + "    if (same.length > 1) part += ':nth-of-type(' + (same.indexOf(cur) + 1) + ')';"
                            + "  }"
                            + "  parts.unshift(part); const sel = parts.join(' > ');"
                            + "  try { if (document.querySelectorAll(sel).length === 1) return sel; } catch (e) {}"
                            + "  cur = parent;"
                            + "}"
                            + "return parts.join(' > ');"
                            + "}");
            return result instanceof String s && !s.isBlank() ? s : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static String safeAttr(com.microsoft.playwright.ElementHandle handle, String name) {
        try {
            return handle.getAttribute(name);
        } catch (Exception e) {
            return null;
        }
    }

    private static String safeFrameUrl(com.microsoft.playwright.Frame frame) {
        try {
            return frame.url();
        } catch (Exception e) {
            return "";
        }
    }

    private static String escapeAttr(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private record TransitionItem(String phase, String summary, Map<String, Object> detail) {
    }

    public record PatchedBuild(List<TestStep> patchedSteps, List<Map<String, Object>> insertedPreview) {
    }

    public record LevelCtx(List<LocatorCandidate> chain, List<String> ids,
                           List<List<LocatorCandidate>> groups) {
    }

    private List<TransitionItem> transitionItems(List<LocatorCandidate> from, List<LocatorCandidate> to,
                                                 boolean restoring) {
        return transitionItems(new LevelCtx(from, null, null), new LevelCtx(to, null, null), restoring);
    }

    private List<TransitionItem> transitionItems(LevelCtx from, LevelCtx to, boolean restoring) {
        List<TransitionItem> out = new ArrayList<>();
        List<LocatorCandidate> fromSafe = from.chain() == null ? List.of() : from.chain();
        List<LocatorCandidate> toSafe = to.chain() == null ? List.of() : to.chain();
        List<String> fromIds = from.ids() != null && from.ids().size() == fromSafe.size() ? from.ids() : null;
        List<String> toIds = to.ids() != null && to.ids().size() == toSafe.size() ? to.ids() : null;
        int common = 0;
        while (common < fromSafe.size() && common < toSafe.size()) {
            boolean same = fromIds != null && toIds != null
                    ? Objects.equals(fromIds.get(common), toIds.get(common))
                    : chainKey(fromSafe.get(common)).equals(chainKey(toSafe.get(common)));
            if (!same) break;
            common++;
        }
        for (int i = fromSafe.size() - 1; i >= common; i--) {
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("stepType", "IFRAME");
            detail.put("switchIframeType", "EXIT");
            detail.put("setting", BrowserExploreModels.defaultSetting());
            out.add(new TransitionItem(restoring ? "RESTORE_EXIT" : "EXIT", "退出 iframe 框架", detail));
        }
        for (int i = common; i < toSafe.size(); i++) {
            LocatorCandidate frameLoc = toSafe.get(i);
            Map<String, Object> elementDto = LocatorParser.elementDto(
                    new LocatorParser.PlatformLocator(frameLoc.getType().toUpperCase(), frameLoc.getValue()),
                    "iframe框架", null);
            List<List<LocatorCandidate>> groups = to.groups();
            if (groups != null && i < groups.size() && groups.get(i) != null && !groups.get(i).isEmpty()) {
                Map<String, Object> custom = HealJson.toMap(elementDto.get("customLocator"));
                custom.put("locatorChain", HealJson.fromLocatorCandidates(groups.get(i)));
                elementDto.put("customLocator", custom);
            }
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("stepType", "IFRAME");
            detail.put("switchIframeType", "ELEMENT");
            detail.put("element", elementDto);
            detail.put("setting", BrowserExploreModels.defaultSetting());
            out.add(new TransitionItem(restoring ? "RESTORE_ENTER" : "ENTER",
                    "切换到 iframe：" + frameLoc.getValue(), detail));
        }
        return out;
    }

    private static String chainKey(LocatorCandidate c) {
        return c.getType().toUpperCase() + "::" + c.getValue();
    }

    public PatchedBuild buildPatchedSteps(List<TestStep> sourceSteps, Integer targetStepId,
                                          String targetType, String elementField,
                                          String assertLocation, Integer assertIndex,
                                          String fallbackName, List<Map<String, Object>> targetNewChain,
                                          List<LocatorCandidate> currentRootChain,
                                          List<LocatorCandidate> targetRootChain) {
        return buildPatchedSteps(sourceSteps, targetStepId, targetType, elementField, assertLocation, assertIndex,
                fallbackName, targetNewChain, currentRootChain, targetRootChain, null, true);
    }

    public PatchedBuild buildPatchedSteps(List<TestStep> sourceSteps, Integer targetStepId,
                                          String targetType, String elementField,
                                          String assertLocation, Integer assertIndex,
                                          String fallbackName, List<Map<String, Object>> targetNewChain,
                                          List<LocatorCandidate> currentRootChain,
                                          List<LocatorCandidate> targetRootChain,
                                          Integer boundaryAfterStepId, boolean updateTargetLocator) {
        return buildPatchedSteps(sourceSteps, targetStepId, targetType, elementField, assertLocation, assertIndex,
                fallbackName, targetNewChain, currentRootChain, targetRootChain,
                boundaryAfterStepId, updateTargetLocator, true);
    }

    public PatchedBuild buildPatchedSteps(List<TestStep> sourceSteps, Integer targetStepId,
                                          String targetType, String elementField,
                                          String assertLocation, Integer assertIndex,
                                          String fallbackName, List<Map<String, Object>> targetNewChain,
                                          List<LocatorCandidate> currentRootChain,
                                          List<LocatorCandidate> targetRootChain,
                                          Integer boundaryAfterStepId, boolean updateTargetLocator,
                                          boolean emitPostExit) {
        List<TestStep> all = new ArrayList<>();
        TestStep target = null;
        for (TestStep src : sourceSteps) {
            TestStep copy = copyStep(src);
            all.add(copy);
            if (Objects.equals(src.getId(), targetStepId)) target = copy;
        }
        if (target == null) {
            throw new IllegalArgumentException("目标步骤不存在：" + targetStepId);
        }

        String newPrimary = "";
        if (updateTargetLocator) {
            Map<String, Object> detail = HealJson.toMap(target.getStepDetail());
            Map<String, Object> patchedTargetElement = ElementDtoPathSupport.applyCustomChainToTarget(
                    detail, targetType, elementField, assertLocation, assertIndex, targetNewChain, fallbackName);
            target.setStepDetail(HealJson.GSON.toJson(detail));
            Object customObj = patchedTargetElement.get("customLocator");
            Map<String, Object> customMap = HealJson.toMap(customObj);
            newPrimary = customMap != null ? String.valueOf(customMap.get("locatorValue")) : "";
        }

        List<TransitionItem> pre = transitionItems(currentRootChain, targetRootChain, false);
        List<TransitionItem> post = transitionItems(targetRootChain, currentRootChain, true);

        List<TestStep> preEntities = new ArrayList<>();
        List<TestStep> postEntities = new ArrayList<>();
        List<Map<String, Object>> preview = new ArrayList<>();
        int seq = 1;
        for (int ti = 0; ti < pre.size(); ti++) {
            TransitionItem item = pre.get(ti);
            int tempId = -100000 - seq++;
            preEntities.add(newPatchStep(target, item.detail(), tempId));
            Map<String, Object> pm = previewItem(item, true);
            pm.put("tempStepId", tempId);
            pm.put("itemKey", "PRE:" + ti);
            preview.add(pm);
        }
        Map<String, Object> targetPreview = new LinkedHashMap<>();
        targetPreview.put("phase", "TARGET");
        targetPreview.put("inserted", false);
        targetPreview.put("stepType", target.getStepType());
        targetPreview.put("stepName", target.getStepName());
        targetPreview.put("summary", updateTargetLocator
                ? "更新当前元素定位为：" + newPrimary : "保持原内层定位，仅调整 iframe 上下文");
        preview.add(targetPreview);
        if (emitPostExit) {
            for (int ti = 0; ti < post.size(); ti++) {
                TransitionItem item = post.get(ti);
                int tempId = -100000 - seq++;
                postEntities.add(newPatchStep(target, item.detail(), tempId));
                Map<String, Object> pm = previewItem(item, true);
                pm.put("tempStepId", tempId);
                pm.put("itemKey", "POST:" + ti);
                preview.add(pm);
            }
        }

        Map<Integer, List<TestStep>> groups = new TreeMap<>();
        for (TestStep s : all) {
            Integer pid = s.getParentId() == null ? 0 : s.getParentId();
            groups.computeIfAbsent(pid, k -> new ArrayList<>()).add(s);
        }
        List<TestStep> result = new ArrayList<>();
        for (Map.Entry<Integer, List<TestStep>> entry : groups.entrySet()) {
            List<TestStep> group = entry.getValue();
            group.sort(Comparator.comparing(s -> s.getOrderIndex() == null ? 0 : s.getOrderIndex()));
            int targetIdx = indexOfId(group, targetStepId);
            int boundaryIdx = boundaryAfterStepId != null ? indexOfId(group, boundaryAfterStepId) : -1;
            if (boundaryIdx < targetIdx) boundaryIdx = targetIdx;
            List<TestStep> ordered = new ArrayList<>();
            for (int i = 0; i < group.size(); i++) {
                TestStep s = group.get(i);
                if (i == targetIdx) {
                    ordered.addAll(preEntities);
                    ordered.add(s);
                    if (boundaryIdx == targetIdx) ordered.addAll(postEntities);
                } else if (i == boundaryIdx) {
                    ordered.add(s);
                    ordered.addAll(postEntities);
                } else {
                    ordered.add(s);
                }
            }
            for (int i = 0; i < ordered.size(); i++) ordered.get(i).setOrderIndex(i + 1);
            result.addAll(ordered);
        }
        return new PatchedBuild(result, preview);
    }

    /**
     * 按连续 iframe 会话的真实访问序列（多段腿）生成最小迁移补丁：
     * 相邻两段 Frame 通过 LCA 公共前缀压缩为最少的 EXIT + ENTER；第 i 段腿的新内层定位（若有）写入对应起始步骤。
     * 每个临时预览项都带 beforeStepId（紧随其后的真实步骤 ID，0 表示组末尾），保证前端预览与落库顺序完全一致。
     */
    public PatchedBuild buildPatchedStepsForLegs(List<TestStep> sourceSteps, Integer anchorStepId,
                                                String targetType, String elementField,
                                                String assertLocation, Integer assertIndex,
                                                String fallbackName, List<Map<String, Object>> targetNewChain,
                                                List<LocatorCandidate> startRootChain,
                                                List<FrameLeg> legs, Integer boundaryAfterStepId,
                                                boolean updateTargetLocator, boolean emitPostExit) {
        return buildPatchedStepsForLegs(sourceSteps, anchorStepId, targetType, elementField, assertLocation, assertIndex,
                fallbackName, targetNewChain, startRootChain, legs, boundaryAfterStepId, updateTargetLocator, emitPostExit,
                null, null);
    }

    public PatchedBuild buildPatchedStepsForLegs(List<TestStep> sourceSteps, Integer anchorStepId,
                                                String targetType, String elementField,
                                                String assertLocation, Integer assertIndex,
                                                String fallbackName, List<Map<String, Object>> targetNewChain,
                                                List<LocatorCandidate> startRootChain,
                                                List<FrameLeg> legs, Integer boundaryAfterStepId,
                                                boolean updateTargetLocator, boolean emitPostExit,
                                                LevelCtx startLevelCtx, LevelCtx endLevelCtx) {
        List<TestStep> all = new ArrayList<>();
        TestStep anchor = null;
        for (TestStep src : sourceSteps) {
            TestStep copy = copyStep(src);
            all.add(copy);
            if (Objects.equals(src.getId(), anchorStepId)) anchor = copy;
        }
        if (anchor == null) {
            throw new IllegalArgumentException("目标步骤不存在：" + anchorStepId);
        }

        LevelCtx startSafe = startLevelCtx != null && startLevelCtx.chain() != null
                ? startLevelCtx : new LevelCtx(startRootChain, null, null);
        LevelCtx prev = startSafe;
        Map<Integer, List<TestStep>> preByStepId = new LinkedHashMap<>();
        Map<Integer, String> phaseByTempId = new LinkedHashMap<>();
        Map<Integer, String> itemKeyByTempId = new LinkedHashMap<>();
        int seq = 1;

        if (legs != null) {
            for (int legIdx = 0; legIdx < legs.size(); legIdx++) {
                FrameLeg leg = legs.get(legIdx);
                Integer legAnchorId = leg.startStepId() != null ? leg.startStepId() : anchorStepId;
                LevelCtx legCtx = new LevelCtx(leg.rootChain(), leg.frameIdentities(), leg.levelCandidates());
                List<TransitionItem> legTransitions = transitionItems(prev, legCtx, false);
                for (int ti = 0; ti < legTransitions.size(); ti++) {
                    TransitionItem item = legTransitions.get(ti);
                    TestStep tmp = newPatchStep(anchor, item.detail(), -100000 - seq++);
                    preByStepId.computeIfAbsent(legAnchorId, k -> new ArrayList<>()).add(tmp);
                    phaseByTempId.put(tmp.getId(), item.phase());
                    itemKeyByTempId.put(tmp.getId(), "LEG" + legIdx + ":" + ti);
                }

                List<Map<String, Object>> innerChain = legIdx == 0
                        ? (updateTargetLocator ? targetNewChain : null)
                        : leg.newChain();
                if (innerChain != null && !innerChain.isEmpty()) {
                    TestStep legTarget = findStepInList(all, legAnchorId);
                    if (legTarget != null) {
                        Map<String, Object> detail = HealJson.toMap(legTarget.getStepDetail());
                        ElementDtoPathSupport.applyCustomChainToTarget(detail,
                                HealJson.isBlank(leg.targetType()) ? targetType : leg.targetType(),
                                HealJson.isBlank(leg.elementField()) ? elementField : leg.elementField(),
                                leg.assertLocation() != null ? leg.assertLocation() : assertLocation,
                                leg.assertIndex() != null ? leg.assertIndex() : assertIndex,
                                innerChain,
                                HealJson.isBlank(leg.fallbackName()) ? fallbackName : leg.fallbackName());
                        legTarget.setStepDetail(HealJson.GSON.toJson(detail));
                    }
                }
                prev = legCtx;
            }
        }

        List<TestStep> postEntities = new ArrayList<>();
        if (emitPostExit) {
            LevelCtx endFrom = endLevelCtx != null && endLevelCtx.chain() != null ? endLevelCtx : prev;
            List<TransitionItem> postTrans = transitionItems(endFrom, startSafe, true);
            for (int ti = 0; ti < postTrans.size(); ti++) {
                TransitionItem item = postTrans.get(ti);
                TestStep tmp = newPatchStep(anchor, item.detail(), -100000 - seq++);
                postEntities.add(tmp);
                phaseByTempId.put(tmp.getId(), item.phase());
                itemKeyByTempId.put(tmp.getId(), "POST:" + ti);
            }
        }

        Map<Integer, List<TestStep>> groups = new TreeMap<>();
        for (TestStep s : all) {
            Integer pid = s.getParentId() == null ? 0 : s.getParentId();
            groups.computeIfAbsent(pid, k -> new ArrayList<>()).add(s);
        }
        List<TestStep> result = new ArrayList<>();
        for (List<TestStep> group : groups.values()) {
            group.sort(Comparator.comparing(s -> s.getOrderIndex() == null ? 0 : s.getOrderIndex()));
            int anchorIdx = indexOfId(group, anchorStepId);
            if (anchorIdx < 0) {
                result.addAll(group);
                continue;
            }
            int boundaryIdx = boundaryAfterStepId != null ? indexOfId(group, boundaryAfterStepId) : -1;
            if (boundaryIdx < anchorIdx) boundaryIdx = anchorIdx;
            Map<Integer, List<TestStep>> preByIdx = new LinkedHashMap<>();
            for (Map.Entry<Integer, List<TestStep>> e : preByStepId.entrySet()) {
                int idx = indexOfId(group, e.getKey());
                if (idx < 0) idx = anchorIdx;
                preByIdx.computeIfAbsent(idx, k -> new ArrayList<>()).addAll(e.getValue());
            }
            List<TestStep> ordered = new ArrayList<>();
            for (int i = 0; i < group.size(); i++) {
                if (preByIdx.containsKey(i)) ordered.addAll(preByIdx.get(i));
                ordered.add(group.get(i));
                if (i == boundaryIdx) ordered.addAll(postEntities);
            }
            for (int i = 0; i < ordered.size(); i++) ordered.get(i).setOrderIndex(i + 1);
            result.addAll(ordered);
        }

        List<Map<String, Object>> preview = new ArrayList<>();
        for (int i = 0; i < result.size(); i++) {
            TestStep s = result.get(i);
            if (s.getId() == null || s.getId() >= 0) continue;
            Integer beforeStepId = 0;
            Integer pid = s.getParentId() == null ? 0 : s.getParentId();
            for (int j = i + 1; j < result.size(); j++) {
                Integer nextPid = result.get(j).getParentId() == null ? 0 : result.get(j).getParentId();
                if (!pid.equals(nextPid)) break;
                Integer nextId = result.get(j).getId();
                if (nextId != null && nextId > 0) {
                    beforeStepId = nextId;
                    break;
                }
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("phase", phaseByTempId.getOrDefault(s.getId(), "ENTER"));
            m.put("inserted", true);
            m.put("stepType", s.getStepType());
            m.put("stepName", s.getStepName());
            m.put("summary", s.getStepName());
            m.put("stepDetail", HealJson.toMap(s.getStepDetail()));
            m.put("beforeStepId", beforeStepId);
            m.put("tempStepId", s.getId());
            m.put("itemKey", itemKeyByTempId.get(s.getId()));
            preview.add(m);
        }
        Map<String, Object> targetPreview = new LinkedHashMap<>();
        targetPreview.put("phase", "TARGET");
        targetPreview.put("inserted", false);
        targetPreview.put("stepType", anchor.getStepType());
        targetPreview.put("stepName", anchor.getStepName());
        targetPreview.put("summary", updateTargetLocator ? "同步更新首步内层定位与 iframe 上下文" : "仅调整 iframe 上下文，保留原内层定位");
        preview.add(targetPreview);
        return new PatchedBuild(result, preview);
    }

    public static String locItemKey(Integer stepId) {
        return "LOC:" + stepId;
    }

    private static java.util.Set<String> skipItemKeys(LocatorHealProposalStore.Proposal p) {
        java.util.Set<String> skip = new java.util.HashSet<>();
        if (p.getDismissedItemKeys() != null) skip.addAll(p.getDismissedItemKeys());
        if (p.getAppliedItemKeys() != null) skip.addAll(p.getAppliedItemKeys());
        return skip;
    }

    /**
     * 生成补丁并剔除已单独采纳（appliedItemKeys）或已单独忽略（dismissedItemKeys）的项，
     * 保证剩余临时预览与全量落库都只包含尚未处理的项，不会重复插入或把忽略项带回来。
     */
    public PatchedBuild buildPatchForProposal(LocatorHealProposalStore.Proposal p, List<TestStep> current) {
        java.util.Set<String> skip = skipItemKeys(p);
        boolean allowAnchorLoc = p.isUpdateTargetLocator() && !skip.contains(locItemKey(p.getStepId()));

        List<FrameLeg> effLegs = null;
        if (p.getFrameLegs() != null && !p.getFrameLegs().isEmpty()) {
            effLegs = new ArrayList<>();
            for (FrameLeg leg : p.getFrameLegs()) {
                if (leg.newChain() != null && skip.contains(locItemKey(leg.startStepId()))) {
                    effLegs.add(new FrameLeg(leg.startStepId(), leg.rootChain(), leg.targetType(), leg.elementField(),
                            leg.assertLocation(), leg.assertIndex(), leg.fallbackName(), null,
                            leg.frameIdentities(), leg.levelCandidates()));
                } else {
                    effLegs.add(leg);
                }
            }
        }

        PatchedBuild raw;
        if (effLegs != null && !effLegs.isEmpty()) {
            LevelCtx startCtx = new LevelCtx(p.getCurrentRootChain(), p.getStartFrameIdentities(), p.getStartLevelCandidates());
            LevelCtx endCtx = p.getEndCurrentRootChain() != null
                    ? new LevelCtx(p.getEndCurrentRootChain(), p.getEndCurrentIdentities(), null) : null;
            raw = buildPatchedStepsForLegs(current, p.getStepId(), p.getTargetType(), p.getElementField(),
                    p.getAssertLocation(), p.getAssertIndex(), p.getElementName(), p.getNewChain(),
                    p.getCurrentRootChain(), effLegs, p.getBoundaryAfterStepId(),
                    allowAnchorLoc, !p.isReuseExistingExit(), startCtx, endCtx);
        } else {
            raw = buildPatchedSteps(current, p.getStepId(), p.getTargetType(), p.getElementField(),
                    p.getAssertLocation(), p.getAssertIndex(), p.getElementName(), p.getNewChain(),
                    p.getCurrentRootChain(), p.getTargetRootChain(), p.getBoundaryAfterStepId(), allowAnchorLoc,
                    !p.isReuseExistingExit());
        }

        List<Map<String, Object>> keptPreview = new ArrayList<>();
        java.util.Set<Integer> keepTempIds = new java.util.HashSet<>();
        for (Map<String, Object> m : raw.insertedPreview()) {
            Object key = m.get("itemKey");
            if (key != null && skip.contains(String.valueOf(key))) continue;
            if (Boolean.TRUE.equals(m.get("inserted")) && m.get("tempStepId") != null) {
                keepTempIds.add(Integer.valueOf(m.get("tempStepId").toString()));
            }
            keptPreview.add(m);
        }

        List<TestStep> keptSteps = new ArrayList<>();
        for (TestStep s : raw.patchedSteps()) {
            if (s.getId() != null && s.getId() < 0 && !keepTempIds.contains(s.getId())) continue;
            keptSteps.add(s);
        }
        Map<Integer, Integer> orderCounter = new LinkedHashMap<>();
        for (TestStep s : keptSteps) {
            Integer pid = s.getParentId() == null ? 0 : s.getParentId();
            s.setOrderIndex(orderCounter.merge(pid, 1, Integer::sum));
        }
        return new PatchedBuild(keptSteps, keptPreview);
    }

    private List<Map<String, Object>> buildRemainingLocatorItems(LocatorHealProposalStore.Proposal p,
                                                                List<TestStep> current) {
        java.util.Set<String> skip = skipItemKeys(p);
        List<Map<String, Object>> out = new ArrayList<>();
        if (p.getFrameLegs() != null && !p.getFrameLegs().isEmpty()) {
            for (FrameLeg leg : p.getFrameLegs()) {
                if (leg.newChain() == null || leg.newChain().isEmpty()) continue;
                if (skip.contains(locItemKey(leg.startStepId()))) continue;
                out.add(toLocatorItemMap(leg.startStepId(), leg.targetType(), leg.elementField(),
                        leg.assertLocation(), leg.assertIndex(), leg.fallbackName(), leg.newChain(), current));
            }
        } else if (p.isUpdateTargetLocator() && p.getNewChain() != null && !p.getNewChain().isEmpty()
                && !skip.contains(locItemKey(p.getStepId()))) {
            out.add(toLocatorItemMap(p.getStepId(), p.getTargetType(), p.getElementField(),
                    p.getAssertLocation(), p.getAssertIndex(), p.getElementName(), p.getNewChain(), current));
        }
        return out;
    }

    private Map<String, Object> toLocatorItemMap(Integer stepId, String targetType, String elementField,
                                                 String assertLocation, Integer assertIndex, String fallbackName,
                                                 List<Map<String, Object>> newChain, List<TestStep> current) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("itemKey", locItemKey(stepId));
        m.put("stepId", stepId);
        String stepName = fallbackName;
        String oldType = null;
        String oldValue = null;
        TestStep st = findStepInList(current, stepId);
        if (st != null) {
            stepName = st.getStepName();
            Map<String, Object> detail = HealJson.toMap(st.getStepDetail());
            Map<String, Object> targetMap = ElementDtoPathSupport.findTargetElementMap(detail, targetType, elementField,
                    assertLocation, assertIndex);
            Map<String, Object> custom = targetMap != null ? HealJson.toMap(targetMap.get("customLocator")) : null;
            if (custom != null) {
                oldType = custom.get("locatorType") != null ? String.valueOf(custom.get("locatorType")) : null;
                oldValue = custom.get("locatorValue") != null ? String.valueOf(custom.get("locatorValue")) : null;
            }
        }
        Map<String, Object> first = newChain.get(0);
        m.put("stepName", stepName != null ? stepName : "");
        m.put("targetType", targetType);
        m.put("elementField", HealJson.isBlank(elementField) ? "element" : elementField);
        m.put("assertLocation", assertLocation);
        m.put("assertIndex", assertIndex);
        m.put("fallbackName", fallbackName);
        m.put("newChain", newChain);
        m.put("oldType", oldType);
        m.put("oldValue", oldValue);
        m.put("newType", first.get("type"));
        m.put("newValue", first.get("value"));
        return m;
    }

    private static TestStep findStepInList(List<TestStep> list, Integer id) {
        for (TestStep s : list) {
            if (Objects.equals(s.getId(), id)) return s;
        }
        return null;
    }

    private static int indexOfId(List<TestStep> list, Integer id) {
        for (int i = 0; i < list.size(); i++) {
            if (Objects.equals(list.get(i).getId(), id)) return i;
        }
        return -1;
    }

    private static Map<String, Object> previewItem(TransitionItem item, boolean inserted) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("phase", item.phase());
        m.put("inserted", inserted);
        m.put("stepType", item.detail().get("stepType"));
        m.put("stepName", item.summary());
        m.put("summary", item.summary());
        m.put("stepDetail", item.detail());
        return m;
    }

    private static TestStep newPatchStep(TestStep base, Map<String, Object> detail, int tempId) {
        TestStep s = new TestStep();
        s.setId(tempId);
        s.setStepType("IFRAME");
        Object switchType = detail.get("switchIframeType");
        s.setStepName("EXIT".equals(switchType) ? "退出 iframe 框架（AI 自愈补丁）" : "切换到 iframe 框架（AI 自愈补丁）");
        s.setParentId(base.getParentId() == null ? 0 : base.getParentId());
        s.setScenarioId(base.getScenarioId());
        s.setProjectId(base.getProjectId());
        s.setIsDisable(0);
        s.setStepDetail(HealJson.GSON.toJson(detail));
        return s;
    }

    public static TestStep copyStep(TestStep src) {
        TestStep copy = new TestStep();
        copy.setId(src.getId());
        copy.setStepType(src.getStepType());
        copy.setStepName(src.getStepName());
        copy.setDescription(src.getDescription());
        copy.setParentId(src.getParentId());
        copy.setOrderIndex(src.getOrderIndex());
        copy.setProjectId(src.getProjectId());
        copy.setScenarioId(src.getScenarioId());
        copy.setIsDisable(src.getIsDisable());
        copy.setCreatedAt(src.getCreatedAt());
        copy.setUpdatedAt(src.getUpdatedAt());
        copy.setCreateUserId(src.getCreateUserId());
        copy.setUpdateUserId(src.getUpdateUserId());
        Map<String, Object> detail = HealJson.toMap(src.getStepDetail());
        copy.setStepDetail(detail != null ? HealJson.GSON.toJson(detail) : src.getStepDetail());
        return copy;
    }

    public static String sceneFingerprint(List<TestStep> steps) {
        List<TestStep> sorted = new ArrayList<>(steps);
        sorted.sort(Comparator
                .comparing((TestStep s) -> s.getParentId() == null ? 0 : s.getParentId())
                .thenComparing(s -> s.getOrderIndex() == null ? 0 : s.getOrderIndex())
                .thenComparing(s -> s.getId() == null ? 0 : s.getId()));
        List<Map<String, Object>> normalized = new ArrayList<>();
        for (TestStep s : sorted) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", s.getId());
            m.put("parentId", s.getParentId());
            m.put("orderIndex", s.getOrderIndex());
            m.put("isDisable", s.getIsDisable());
            m.put("stepType", s.getStepType());
            m.put("stepDetail", HealJson.toMap(s.getStepDetail()));
            normalized.add(m);
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(HealJson.canonical(normalized).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return HealJson.canonical(normalized).hashCode() + "";
        }
    }

    /**
     * 在提案首次推送前同步算好结构预览（纯读库与内存计算，不启动浏览器），
     * 使前端无需等待异步回放结束即可把临时 IFRAME 步骤插入步骤列表预览。
     */
    public void prepareImmediatePreview(LocatorHealProposalStore.Proposal p) {
        if (p == null || p.getSceneId() == null || p.getStepId() == null) return;
        try {
            List<TestStep> current = loadSceneSteps(p.getSceneId());
            if (current.isEmpty()) return;
            PatchedBuild build = buildPatchForProposal(p, current);
            p.setBaseSceneFingerprint(sceneFingerprint(current));
            p.setPatchedSteps(build.patchedSteps());
            p.setInsertedStepsPreview(build.insertedPreview());
            p.setPatchLocatorItems(buildRemainingLocatorItems(p, current));
        } catch (Exception e) {
            log.warn("[AiHeal] 预计算结构补丁预览失败 suggestionId={}: {}", p.getSuggestionId(), e.getMessage());
        }
    }

    public void submitVerification(String suggestionId) {
        if (suggestionId == null || !verifyingInFlight.add(suggestionId)) return;
        verifyExecutor.submit(() -> {
            try {
                runVerification(suggestionId);
            } finally {
                verifyingInFlight.remove(suggestionId);
            }
        });
    }

    private void runVerification(String suggestionId) {
        LocatorHealProposalStore.Proposal p = proposalStore.get(suggestionId);
        if (p == null || !"VERIFYING".equals(p.getVerifyStatus())) return;
        try {
            List<TestStep> current = loadSceneSteps(p.getSceneId());
            String baseFp = sceneFingerprint(current);
            PatchedBuild build = buildPatchForProposal(p, current);
            List<TestStep> patched = build.patchedSteps();
            List<StepTreeNode> nodes = stepBuilder.buildTreeFromSteps(patched);

            SceneSetting sceneSetting = p.getSceneSetting() != null
                    ? HealJson.GSON.fromJson(HealJson.GSON.toJson(p.getSceneSetting()), SceneSetting.class)
                    : new SceneSetting();
            if (sceneSetting.getSceneBrowserConfig() == null) {
                sceneSetting.setSceneBrowserConfig(new com.mokatest.platform.demos.domain.ui.SceneBrowserConfig());
            }
            sceneSetting.getSceneBrowserConfig().setRunningType(
                    com.mokatest.platform.demos.domain.ui.uiEnum.BrowserRunningType.HEADLESS);
            if (sceneSetting.getSetting() != null) {
                Integer timeout = sceneSetting.getSetting().getTimeout();
                if (timeout == null || timeout <= 0 || timeout > 15) {
                    sceneSetting.getSetting().setTimeout(15);
                }
            }

            synchronized (p) {
                p.setBaseSceneFingerprint(baseFp);
                p.setPatchedSteps(patched);
                p.setInsertedStepsPreview(build.insertedPreview());
            }

            PlaywrightDraftReplaySession session = new PlaywrightDraftReplaySession(
                    sceneSetting, p.getStorageStateJson(), p.getBaseVariables(), nodes, fileStorageService,
                    "locator-heal/patch/" + p.getProjectId() + "/" + p.getSuggestionId() + "/trace.zip");
            session.executeTest();

            List<Integer> requiredIds = new ArrayList<>();
            for (TestStep s : patched) {
                if (s.getId() != null && s.getId() < 0) requiredIds.add(s.getId());
            }
            if (p.getStepId() != null) requiredIds.add(p.getStepId());
            if (p.getCoveredStepIds() != null) {
                for (Integer id : p.getCoveredStepIds()) {
                    if (id != null && !requiredIds.contains(id)) requiredIds.add(id);
                }
            }
            // 只要求补丁组与前瞻覆盖的 iframe 片段步骤全部成功；后续未修复的独立步骤失败不阻断本补丁采纳
            boolean passed = patchScopeSucceeded(session.getStepResults(), requiredIds);
            synchronized (p) {
                p.setTraceFileId(session.getTraceFileId());
                p.setVerifyStatus(passed ? "VERIFIED" : "FAILED");
                p.setVerifyError(passed ? "" : HealJson.abbreviate(
                        session.getFailureMessage() == null ? "补丁片段回放未通过" : session.getFailureMessage(), 800));
                p.setVerifyNote(passed && !session.isPassed()
                        ? "补丁及关联 iframe 片段已回放通过；场景后续未覆盖步骤仍有待修复失败，可继续逐轮修复"
                        : "");
            }
        } catch (Exception e) {
            synchronized (p) {
                p.setVerifyStatus("FAILED");
                p.setVerifyError(HealJson.abbreviate(String.valueOf(e.getMessage()), 500));
            }
            log.warn("[AiHeal] 跨 iframe 补丁验证异常 suggestionId={}: {}", suggestionId, e.getMessage(), e);
        }
        pushPatchResult(p);
    }

    static boolean patchScopeSucceeded(List<com.mokatest.platform.demos.result.StepResult> results,
                                       List<Integer> requiredIds) {
        if (requiredIds == null || requiredIds.isEmpty()) return false;
        for (Integer id : requiredIds) {
            if (id == null || !singleStepSucceeded(results, id)) return false;
        }
        return true;
    }

    private static boolean singleStepSucceeded(List<com.mokatest.platform.demos.result.StepResult> results,
                                               Integer stepId) {
        if (results == null || stepId == null) return false;
        for (com.mokatest.platform.demos.result.StepResult r : results) {
            if (r == null) continue;
            if (r.getStep() != null && Objects.equals(r.getStep().getId(), stepId)) {
                if (r.getResult() != null && r.getResult().getStatus()
                        == com.mokatest.platform.demos.domain.ui.uiEnum.StepExecutionType.SUCCESS) {
                    return true;
                }
                if (r.getIterations() != null) {
                    for (com.mokatest.platform.demos.result.BaseStepResult it : r.getIterations().values()) {
                        if (it != null && it.getStatus()
                                == com.mokatest.platform.demos.domain.ui.uiEnum.StepExecutionType.SUCCESS) {
                            return true;
                        }
                    }
                }
            }
            if (singleStepSucceeded(r.getChildren(), stepId)) return true;
        }
        return false;
    }

    static boolean targetStepSucceeded(List<com.mokatest.platform.demos.result.StepResult> results, Integer targetStepId) {
        if (results == null || targetStepId == null) return false;
        for (com.mokatest.platform.demos.result.StepResult r : results) {
            if (r == null) continue;
            if (r.getStep() != null && Objects.equals(r.getStep().getId(), targetStepId)) {
                if (r.getResult() != null && r.getResult().getStatus()
                        == com.mokatest.platform.demos.domain.ui.uiEnum.StepExecutionType.SUCCESS) {
                    return true;
                }
                if (r.getIterations() != null) {
                    for (com.mokatest.platform.demos.result.BaseStepResult it : r.getIterations().values()) {
                        if (it != null && it.getStatus()
                                == com.mokatest.platform.demos.domain.ui.uiEnum.StepExecutionType.SUCCESS) {
                            return true;
                        }
                    }
                }
            }
            if (targetStepSucceeded(r.getChildren(), targetStepId)) return true;
        }
        return false;
    }

    public void pushPatchResult(LocatorHealProposalStore.Proposal p) {
        if (p.getSessionId() == null) return;
        try {
            Map<String, Object> msg = new LinkedHashMap<>();
            msg.put("type", "HEAL_PATCH_RESULT");
            msg.put("suggestionId", p.getSuggestionId());
            msg.put("patchKind", "IFRAME");
            msg.put("stepId", p.getStepId());
            msg.put("verifyStatus", p.getVerifyStatus());
            msg.put("verifyError", p.getVerifyError() == null ? "" : p.getVerifyError());
            msg.put("newType", p.getNewType());
            msg.put("newValue", p.getNewValue());
            if (p.getInsertedStepsPreview() != null) msg.put("insertedSteps", p.getInsertedStepsPreview());
            msg.put("boundaryAfterStepId", p.getBoundaryAfterStepId());
            msg.put("updateTargetLocator", p.isUpdateTargetLocator());
            msg.put("reuseExistingExit", p.isReuseExistingExit());
            msg.put("status", p.getStatus());
            msg.put("patchLocatorItems", p.getPatchLocatorItems() != null ? p.getPatchLocatorItems() : List.of());
            msg.put("remainingItemCount", p.remainingItemCount());
            if (p.getVerifyNote() != null) msg.put("verifyNote", p.getVerifyNote());
            if (p.getTraceFileId() != null) msg.put("traceFileId", p.getTraceFileId());
            DebugWebSocketHandler.sendToSession(p.getSessionId(), HealJson.GSON.toJson(msg));
        } catch (Exception e) {
            log.warn("[AiHeal] 推送跨 iframe 补丁验证结果失败 suggestionId={}: {}", p.getSuggestionId(), e.getMessage());
        }
    }

    /**
     * 采纳落库前对「库内最新步骤 + 本补丁合并后的完整步骤树」做一次无头干净回放片段校验（不启用 AI 自愈）。
     * 只要求启用状态的补丁临时步骤、锚点步骤及覆盖步骤全部 SUCCESS；IGNORE 策略失败的步骤仍判为未通过。
     */
    public Map<String, Object> verifyPatchedStepsHeadless(LocatorHealProposalStore.Proposal p, List<TestStep> patchedSteps) {
        Map<String, Object> out = new LinkedHashMap<>();
        try {
            List<TestStep> stepsToBuild = patchedSteps != null ? patchedSteps : List.of();
            List<StepTreeNode> nodes = stepBuilder.buildTreeFromSteps(stepsToBuild);

            SceneSetting sceneSetting = p.getSceneSetting() != null
                    ? HealJson.GSON.fromJson(HealJson.GSON.toJson(p.getSceneSetting()), SceneSetting.class)
                    : new SceneSetting();
            if (sceneSetting.getSceneBrowserConfig() == null) {
                sceneSetting.setSceneBrowserConfig(new com.mokatest.platform.demos.domain.ui.SceneBrowserConfig());
            }
            sceneSetting.getSceneBrowserConfig().setRunningType(
                    com.mokatest.platform.demos.domain.ui.uiEnum.BrowserRunningType.HEADLESS);
            if (sceneSetting.getSetting() == null) {
                sceneSetting.setSetting(new com.mokatest.platform.demos.domain.ui.Setting());
            }
            Integer timeout = sceneSetting.getSetting().getTimeout();
            if (timeout == null || timeout <= 0 || timeout > 12) sceneSetting.getSetting().setTimeout(12);

            PlaywrightDraftReplaySession session = new PlaywrightDraftReplaySession(
                    sceneSetting, p.getStorageStateJson(), p.getBaseVariables(), nodes, fileStorageService,
                    "locator-heal/preapply/" + p.getProjectId() + "/" + p.getSuggestionId() + "/trace.zip");
            session.executeTest();

            java.util.Set<Integer> enabledIds = new java.util.HashSet<>();
            List<Integer> requiredIds = new ArrayList<>();
            for (TestStep s : stepsToBuild) {
                if (s == null || s.getId() == null || (s.getIsDisable() != null && s.getIsDisable() == 1)) continue;
                enabledIds.add(s.getId());
                if (s.getId() < 0) requiredIds.add(s.getId());
            }
            if (p.getStepId() != null && enabledIds.contains(p.getStepId()) && !requiredIds.contains(p.getStepId())) {
                requiredIds.add(p.getStepId());
            }
            if (p.getCoveredStepIds() != null) {
                for (Integer id : p.getCoveredStepIds()) {
                    if (id != null && enabledIds.contains(id) && !requiredIds.contains(id)) requiredIds.add(id);
                }
            }

            boolean passed = !requiredIds.isEmpty() && patchScopeSucceeded(session.getStepResults(), requiredIds);
            String failedName = session.getFailedStepName();
            String failMsg = session.getFailureMessage();
            if (!passed) {
                for (Integer reqId : requiredIds) {
                    if (!singleStepSucceeded(session.getStepResults(), reqId)) {
                        String msg = findStepErrorMessage(session.getStepResults(), reqId);
                        if (failMsg == null || failMsg.isBlank()) failMsg = msg;
                        if ((failedName == null || failedName.isBlank()) && msg != null) failedName = "步骤#" + reqId;
                        break;
                    }
                }
            }
            out.put("passed", passed);
            out.put("failedStepName", failedName == null ? "" : failedName);
            out.put("errorMessage", HealJson.abbreviate(failMsg == null ? "补丁片段回放未通过" : failMsg, 600));
            return out;
        } catch (Exception e) {
            out.put("passed", false);
            out.put("failedStepName", "回放启动异常");
            out.put("errorMessage", HealJson.abbreviate(String.valueOf(e.getMessage()), 400));
            return out;
        }
    }

    private static String findStepErrorMessage(List<com.mokatest.platform.demos.result.StepResult> results, Integer stepId) {
        if (results == null) return null;
        for (com.mokatest.platform.demos.result.StepResult r : results) {
            if (r == null) continue;
            if (r.getStep() != null && Objects.equals(r.getStep().getId(), stepId)) {
                if (r.getResult() != null && r.getResult().getErrorMessage() != null) return r.getResult().getErrorMessage();
            }
        }
        return null;
    }

}
