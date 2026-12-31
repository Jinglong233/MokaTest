package com.mokatest.platform.demos.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.mokatest.platform.demos.ai.browser.BrowserSceneExploreService;
import com.mokatest.platform.demos.domain.ui.vo.ResponseVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * UI 场景页「AI 浏览器生成」任务接口。
 */
@RestController
@RequestMapping("/scene/ai-browser")
@RequiredArgsConstructor
public class BrowserSceneExploreController {

    private final BrowserSceneExploreService browserSceneExploreService;

    @SaCheckPermission("auto:scene:execute")
    @PostMapping("/tasks")
    public ResponseVO startTask(@RequestBody BrowserSceneExploreService.StartRequest request) {
        return ResponseVO.success(browserSceneExploreService.startTask(request));
    }

    @SaCheckPermission("auto:scene:view")
    @GetMapping("/tasks/{taskId}")
    public ResponseVO getTask(@PathVariable("taskId") String taskId) {
        return ResponseVO.success(browserSceneExploreService.getTaskView(taskId));
    }

    @SaCheckPermission("auto:scene:execute")
    @PostMapping("/tasks/{taskId}/cancel")
    public ResponseVO cancelTask(@PathVariable("taskId") String taskId) {
        return ResponseVO.success(browserSceneExploreService.cancelTask(taskId));
    }

    @SaCheckPermission("auto:scene:execute")
    @PostMapping("/tasks/{taskId}/replay")
    public ResponseVO replayTask(@PathVariable("taskId") String taskId,
                                 @RequestBody BrowserSceneExploreService.ReplayRequest request) {
        return ResponseVO.success(browserSceneExploreService.replayTask(taskId, request.getSteps(),
                request.getLiveToken(), request.getStepLocalIds(), request.getSceneSetting()));
    }

    @SaCheckPermission("auto:scene:view")
    @GetMapping("/draft/live-progress")
    public ResponseVO draftLiveProgress(@org.springframework.web.bind.annotation.RequestParam("token") String token) {
        return ResponseVO.success(com.mokatest.platform.demos.ai.browser.DraftLiveProgressStore.snapshot(token));
    }

    @SaCheckPermission("auto:scene:execute")
    @PostMapping("/draft/validate")
    public ResponseVO validateDraft(@RequestBody BrowserSceneExploreService.ValidateDraftRequest request) {
        return ResponseVO.success(browserSceneExploreService.validateDraft(request));
    }

    @SaCheckPermission("auto:scene:create")
    @PostMapping("/draft/save")
    public ResponseVO saveDraftDirect(@RequestBody BrowserSceneExploreService.SaveDraftDirectRequest request) {
        return ResponseVO.success(browserSceneExploreService.saveDraft(request));
    }

    @SaCheckPermission("auto:scene:create")
    @PostMapping("/tasks/{taskId}/save")
    public ResponseVO saveTask(@PathVariable("taskId") String taskId,
                               @RequestBody BrowserSceneExploreService.SaveRequest request) {
        Map<String, Object> result = browserSceneExploreService.saveTask(taskId, request);
        return ResponseVO.success(result);
    }
}
