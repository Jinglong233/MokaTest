package com.mokatest.platform.demos.qa.ai.requirementreview.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.util.SaResult;
import com.mokatest.platform.demos.qa.ai.requirementreview.dto.RequirementReviewFindingUpdate;
import com.mokatest.platform.demos.qa.ai.requirementreview.dto.RequirementReviewRequest;
import com.mokatest.platform.demos.qa.ai.requirementreview.service.AiRequirementReviewService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.List;

/**
 * AI 需求评审接口。
 */
@RestController
@RequestMapping("/qa/ai/requirement-review")
@RequiredArgsConstructor
public class AiRequirementReviewController {

    private final AiRequirementReviewService reviewService;

    /** 发起需求评审（SSE） */
    @SaCheckPermission("qa:ai:use")
    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> stream(@RequestBody(required = false) RequirementReviewRequest request,
                                                HttpServletResponse response) {
        Flux<ServerSentEvent<String>> flux = reviewService.stream(request);
        setSseHeaders(response);
        return flux;
    }

    /** 流式重连或查询评审进度（SSE） */
    @SaCheckPermission("qa:ai:use")
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> reconnect(@RequestParam("reviewNo") String reviewNo,
                                                   HttpServletResponse response) {
        Flux<ServerSentEvent<String>> flux = reviewService.reconnect(reviewNo);
        setSseHeaders(response);
        return flux;
    }

    /** 停止评审 */
    @SaCheckPermission("qa:ai:use")
    @PostMapping("/stop")
    public SaResult stop(@RequestParam("reviewNo") String reviewNo) {
        return reviewService.stop(reviewNo);
    }

    /** 查询需求下的评审记录列表 */
    @SaCheckPermission("qa:ai:use")
    @GetMapping("/records")
    public SaResult listRecords(@RequestParam(value = "requirementId", required = false) Integer requirementId) {
        return reviewService.listRecords(requirementId);
    }

    /** 查询评审详情 */
    @SaCheckPermission("qa:ai:use")
    @GetMapping("/record/{reviewNo}")
    public SaResult getRecord(@PathVariable("reviewNo") String reviewNo) {
        return reviewService.getRecord(reviewNo);
    }

    /** 保存问题处理结果 */
    @SaCheckPermission("qa:ai:use")
    @PutMapping("/record/{reviewNo}/findings")
    public SaResult saveFindings(@PathVariable("reviewNo") String reviewNo,
                                 @RequestBody(required = false) List<RequirementReviewFindingUpdate> updates) {
        return reviewService.saveFindings(reviewNo, updates);
    }

    /** 删除评审记录 */
    @SaCheckPermission("qa:ai:use")
    @DeleteMapping("/record/{reviewNo}")
    public SaResult deleteRecord(@PathVariable("reviewNo") String reviewNo) {
        return reviewService.deleteRecord(reviewNo);
    }

    private static void setSseHeaders(HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-cache, no-transform");
        response.setHeader("X-Accel-Buffering", "no");
        response.setContentType("text/event-stream;charset=UTF-8");
    }
}
