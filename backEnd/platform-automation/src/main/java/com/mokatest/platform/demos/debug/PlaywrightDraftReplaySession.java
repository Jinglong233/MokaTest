package com.mokatest.platform.demos.debug;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.Tracing;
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

    public PlaywrightDraftReplaySession withLiveToken(String liveToken) {
        this.liveToken = liveToken;
        return this;
    }

    @Override
    public void notifyStepStarted(Integer stepId, String stepName) {
        com.mokatest.platform.demos.ai.browser.DraftLiveProgressStore.onStepStarted(liveToken, stepId);
    }

    @Override
    public void notifyStepFinished(StepResult stepResult) {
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
            context.tracing().start(new Tracing.StartOptions()
                    .setTitle("AI草稿平台原生回放")
                    .setScreenshots(true).setSnapshots(true).setSources(true));
            tracing = true;

            Page firstPage = context.newPage();
            allPages.add(firstPage);
            setupPageListeners(firstPage);
            this.stepResults = initialStepResults(this.testSteps);

            boolean failed = false;
            for (StepTreeNode node : testSteps) {
                if (node.getStepEntity().getIsDisable() != null && node.getStepEntity().getIsDisable() == 1) {
                    continue;
                }
                if (allPages.isEmpty()) {
                    break;
                }
                StepResult result = node.getExecutableStep().execute(this);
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
