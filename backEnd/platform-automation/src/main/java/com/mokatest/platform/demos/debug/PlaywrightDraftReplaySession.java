package com.mokatest.platform.demos.debug;

import com.google.gson.JsonObject;
import com.microsoft.playwright.CDPSession;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Tracing;
import com.mokatest.platform.demos.ai.browser.BrowserLivePreviewStore;
import com.mokatest.platform.demos.domain.ui.SceneSetting;
import com.mokatest.platform.demos.domain.ui.uiEnum.StepErrorHandleStrategy;
import com.mokatest.platform.demos.domain.ui.uiEnum.StepExecutionType;
import com.mokatest.platform.demos.result.BaseStepResult;
import com.mokatest.platform.demos.result.StepResult;
import com.mokatest.platform.demos.step.Node.StepTreeNode;
import com.mokatest.platform.demos.storage.FileStorageService;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 内存草稿在平台原生 Java Playwright 步骤引擎上的单次干净回放会话（不写 scene/test_step/report 表）。
 */
@Getter
@Slf4j
public class PlaywrightDraftReplaySession extends TestExecutionContext {

    private final String storageState;
    private final FileStorageService fileStorageService;
    private final String traceStoragePath;

    private boolean passed = false;
    private int completedSteps = 0;
    private String failedStepName;
    private String failureMessage;
    private String traceFileId;
    private long durationMs;
    private String liveToken;

    private record LiveAckItem(CDPSession cdp, JsonObject params) {
    }

    private final Map<Page, String> liveTabIds = new LinkedHashMap<>();
    private final Map<Page, String> liveTitles = new LinkedHashMap<>();
    private final Map<Page, String> liveFrames = new LinkedHashMap<>();
    private final List<Page> pendingLivePages = new ArrayList<>();
    private final Deque<LiveAckItem> liveAckQueue = new ArrayDeque<>();
    private boolean drainingLiveAcks = false;
    private int liveTabSeq = 0;

    /** 全部在测试执行主线程上运行：Playwright Connection 的 HashMap 非线程安全，严禁后台线程调 CDPSession。 */
    private void attachLiveScreencast(Page page) {
        if (page == null || liveToken == null || liveToken.isBlank() || liveTabIds.containsKey(page)) return;
        try {
            liveTabIds.put(page, "java_tab_" + (liveTabSeq++));
            liveTitles.put(page, page.url());
            CDPSession cdp = context.newCDPSession(page);
            cdp.on("Page.screencastFrame", params -> {
                try {
                    String data = params.get("data").getAsString();
                    liveFrames.put(page, "data:image/jpeg;base64," + data);
                    JsonObject ackParams = new JsonObject();
                    ackParams.addProperty("sessionId", params.get("sessionId").getAsInt());
                    liveAckQueue.offerLast(new LiveAckItem(cdp, ackParams));
                    publishLiveTabs();
                    drainLiveAcks();
                } catch (Throwable ignored) {
                }
            });
            JsonObject cfg = new JsonObject();
            cfg.addProperty("format", "jpeg");
            cfg.addProperty("quality", 60);
            cfg.addProperty("maxWidth", 1280);
            cfg.addProperty("maxHeight", 800);
            cdp.send("Page.startScreencast", cfg);
            setupLiveClickHook(cdp, page);
            publishLiveTabs();
        } catch (Throwable ignored) {
        }
    }

    /** 点击演示钩子：挂在主线程的 CDPSession 上，binding 事件在主线程消息泵内回调，只写内存 Store。 */
    private void setupLiveClickHook(CDPSession cdp, Page page) {
        try {
            cdp.on("Runtime.bindingCalled", params -> {
                if (params != null) {
                    BrowserLivePreviewStore.onClickBinding(liveToken, liveTabIds.get(page),
                            params.get("name").getAsString(), params.get("payload").getAsString());
                }
            });
            JsonObject bind = new JsonObject();
            bind.addProperty("name", BrowserLivePreviewStore.CLICK_BINDING_NAME);
            cdp.send("Page.enable", new JsonObject());
            cdp.send("Runtime.enable", new JsonObject());
            cdp.send("Runtime.addBinding", bind);
            JsonObject doc = new JsonObject();
            doc.addProperty("source", BrowserLivePreviewStore.CLICK_HOOK_JS);
            cdp.send("Page.addScriptToEvaluateOnNewDocument", doc);
            JsonObject ev = new JsonObject();
            ev.addProperty("expression", BrowserLivePreviewStore.CLICK_HOOK_JS);
            cdp.send("Runtime.evaluate", ev);
        } catch (Throwable ignored) {
        }
    }

    private void flushPendingLivePages() {
        if (liveToken == null || liveToken.isBlank()) return;
        while (!pendingLivePages.isEmpty()) {
            Page p = pendingLivePages.remove(0);
            attachLiveScreencast(p);
        }
        refreshLiveTitles();
        publishLiveTabs();
    }

    private void refreshLiveTitles() {
        for (Map.Entry<Page, String> e : liveTabIds.entrySet()) {
            Page p = e.getKey();
            if (p.isClosed()) continue;
            try {
                String title = p.title();
                if (title != null && !title.isBlank()) liveTitles.put(p, title);
            } catch (Throwable ignored) {
            }
        }
    }

    /** 纯本地字段拼装（不发起 Playwright RPC），事件回调内也可安全调用。 */
    private void publishLiveTabs() {
        Page current = null;
        try {
            current = getCurrentPage();
        } catch (Throwable ignored) {
        }
        List<Map<String, Object>> tabs = new ArrayList<>();
        String activeTabId = null;
        for (Map.Entry<Page, String> e : liveTabIds.entrySet()) {
            Page p = e.getKey();
            if (p.isClosed()) continue;
            String tabId = e.getValue();
            boolean active = current != null && current.equals(p);
            if (active) activeTabId = tabId;
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("tabId", tabId);
            item.put("title", liveTitles.getOrDefault(p, p.url()));
            item.put("url", p.url());
            item.put("active", active);
            item.put("image", liveFrames.get(p));
            tabs.add(item);
        }
        if (!tabs.isEmpty()) {
            if (activeTabId == null) activeTabId = String.valueOf(tabs.get(0).get("tabId"));
            BrowserLivePreviewStore.updateTabs(liveToken, "REPLAYING", activeTabId, tabs);
        }
    }

    /** ack 会嵌套跑 processOneMessage，drainingLiveAcks 标志防止递归调用 send，栈深恒定。 */
    private void drainLiveAcks() {
        if (drainingLiveAcks) return;
        drainingLiveAcks = true;
        try {
            LiveAckItem item;
            while ((item = liveAckQueue.pollFirst()) != null) {
                try {
                    item.cdp().send("Page.screencastFrameAck", item.params());
                } catch (Throwable ignored) {
                }
            }
        } finally {
            drainingLiveAcks = false;
        }
    }

    public PlaywrightDraftReplaySession withLiveToken(String liveToken) {
        this.liveToken = liveToken;
        return this;
    }

    @Override
    public void notifyStepStarted(Integer stepId, String stepName) {
        flushPendingLivePages();
        com.mokatest.platform.demos.ai.browser.DraftLiveProgressStore.onStepStarted(liveToken, stepId);
    }

    @Override
    public void notifyStepFinished(StepResult stepResult) {
        flushPendingLivePages();
        com.mokatest.platform.demos.ai.browser.DraftLiveProgressStore.onStepFinished(liveToken, stepResult);
    }

    public PlaywrightDraftReplaySession(SceneSetting sceneSetting, String storageState,
                                        Map<String, Object> baseVariables, List<StepTreeNode> steps,
                                        FileStorageService fileStorageService, String traceStoragePath) {
        this.storageState = storageState;
        this.fileStorageService = fileStorageService;
        this.traceStoragePath = traceStoragePath;
        this.setLocatorHealDisabled(true);
        this.setSceneSetting(sceneSetting);
        if (baseVariables != null) {
            this.variables.putAll(baseVariables);
        }
        this.testSteps.addAll(steps);
    }

    @Override
    protected String resolveStorageState() {
        return storageState;
    }

    @Override
    public void executeTest() {
        long start = System.currentTimeMillis();
        boolean tracing = false;
        int enabledCount = 0;
        for (StepTreeNode n : testSteps) {
            if (n.getStepEntity().getIsDisable() == null || n.getStepEntity().getIsDisable() != 1) enabledCount++;
        }
        try {
            context = createContext();
            if (liveToken != null && !liveToken.isBlank()) context.onPage(p -> pendingLivePages.add(p));
            context.tracing().start(new Tracing.StartOptions()
                    .setTitle("AI草稿平台原生回放")
                    .setScreenshots(true).setSnapshots(true).setSources(true));
            tracing = true;

            Page firstPage = context.newPage();
            allPages.add(firstPage);
            setupPageListeners(firstPage);
            attachLiveScreencast(firstPage);
            this.stepResults = initialStepResults(this.testSteps);

            boolean failed = false;
            for (StepTreeNode node : testSteps) {
                if (node.getStepEntity().getIsDisable() != null && node.getStepEntity().getIsDisable() == 1) {
                    continue;
                }
                if (allPages.isEmpty()) {
                    break;
                }
                flushPendingLivePages();
                StepResult result = node.getExecutableStep().execute(this);
                if (!"WAIT".equalsIgnoreCase(String.valueOf(node.getStepEntity().getStepType()))) {
                    try {
                        Page activePage = getCurrentPage();
                        if (activePage != null) activePage.waitForTimeout(350);
                    } catch (Exception ignored) {
                    }
                }
                StepExecutionType status = result.getIterations().isEmpty()
                        ? result.getResult().getStatus()
                        : result.getIterations().get(result.getIterations().size()).getStatus();
                if (status == StepExecutionType.FAILURE) {
                    // 与 PlaywrightPlanSession / 调试策略一致：仅 STOP 终止后续步骤，IGNORE 继续执行且不计入整体失败
                    if (getStepErrorHandleStrategy() != StepErrorHandleStrategy.IGNORE) {
                        failed = true;
                        failedStepName = node.getStepEntity().getStepName();
                        BaseStepResult last = result.getIterations().isEmpty()
                                ? result.getResult()
                                : result.getIterations().get(result.getIterations().size());
                        failureMessage = last != null && last.getErrorMessage() != null
                                ? last.getErrorMessage() : "步骤执行失败";
                        break;
                    }
                }
                completedSteps++;
            }
            passed = !failed && completedSteps == enabledCount;
        } catch (Throwable t) {
            passed = false;
            failureMessage = t.getMessage() != null ? t.getMessage() : String.valueOf(t);
        } finally {
            durationMs = System.currentTimeMillis() - start;
            if (tracing && context != null) {
                Path traceFile = null;
                try {
                    traceFile = Files.createTempFile("moka-draft-trace-", ".zip");
                    context.tracing().stop(new Tracing.StopOptions().setPath(traceFile));
                    byte[] bytes = Files.readAllBytes(traceFile);
                    traceFileId = fileStorageService.upload(bytes, traceStoragePath);
                } catch (Exception e) {
                    log.warn("草稿回放 Trace 上传失败: {}", e.getMessage());
                } finally {
                    if (traceFile != null) {
                        try {
                            Files.deleteIfExists(traceFile);
                        } catch (Exception ignored) {
                        }
                    }
                }
            }
            try {
                closeContext();
            } catch (Exception ignored) {
            }
            try {
                closeBrowser();
            } catch (Exception ignored) {
            }
            try {
                closePlaywright();
            } catch (Exception ignored) {
            }
        }
    }
}
