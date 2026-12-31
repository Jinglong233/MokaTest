package com.mokatest.platform.demos.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.mokatest.platform.demos.ai.heal.LocatorHealApplyService;
import com.mokatest.platform.demos.domain.ui.vo.ResponseVO;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/scene/locator-heal")
@RequiredArgsConstructor
public class LocatorHealController {

    private final LocatorHealApplyService locatorHealApplyService;

    @SaCheckPermission("auto:step:update")
    @PostMapping("/suggestions/{suggestionId}/apply")
    public ResponseVO apply(@PathVariable("suggestionId") String suggestionId,
                            @RequestBody(required = false) ApplyRequest request) {
        return ResponseVO.success(locatorHealApplyService.apply(suggestionId,
                request != null ? request.getScope() : null,
                request != null && Boolean.TRUE.equals(request.getForce())));
    }

    @SaCheckPermission("auto:step:update")
    @PostMapping("/suggestions/{suggestionId}/apply-item")
    public ResponseVO applyItem(@PathVariable("suggestionId") String suggestionId,
                                @RequestBody ItemRequest request) {
        return ResponseVO.success(locatorHealApplyService.applyPatchItem(suggestionId,
                request != null ? request.getItemKey() : null));
    }

    @SaCheckPermission("auto:step:update")
    @PostMapping("/suggestions/{suggestionId}/dismiss-item")
    public ResponseVO dismissItem(@PathVariable("suggestionId") String suggestionId,
                                  @RequestBody ItemRequest request) {
        return ResponseVO.success(locatorHealApplyService.dismissPatchItem(suggestionId,
                request != null ? request.getItemKey() : null));
    }

    @SaCheckPermission("auto:step:update")
    @PostMapping("/suggestions/{suggestionId}/rollback")
    public ResponseVO rollback(@PathVariable("suggestionId") String suggestionId) {
        return ResponseVO.success(locatorHealApplyService.rollback(suggestionId));
    }

    @Data
    public static class ApplyRequest {
        private String scope;
        private Boolean force;
    }

    @Data
    public static class ItemRequest {
        private String itemKey;
    }
}
