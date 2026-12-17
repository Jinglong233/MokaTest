package com.mokatest.platform.demos.qa.ai.casegen.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import cn.dev33.satoken.util.SaResult;
import com.mokatest.platform.demos.qa.ai.casegen.dto.CaseGenAdoptRequest;
import com.mokatest.platform.demos.qa.ai.casegen.dto.CaseGenCaseDraft;
import com.mokatest.platform.demos.qa.ai.casegen.dto.CaseGenCasesRequest;
import com.mokatest.platform.demos.qa.ai.casegen.dto.CaseGenConfirmRequest;
import com.mokatest.platform.demos.qa.ai.casegen.dto.CaseGenPointsRequest;
import com.mokatest.platform.demos.qa.ai.casegen.dto.CaseGenTestPoint;
import com.mokatest.platform.demos.qa.ai.casegen.service.AiCaseGenService;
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
 * AI 根据需求生成功能测试用例接口。
 */
@RestController
@RequestMapping("/qa/ai/case")
@RequiredArgsConstructor
public class AiCaseGenController {

    private final AiCaseGenService caseGenService;

    /** 生成测试点或按指令调整测试点草稿（SSE） */
    @SaCheckPermission("qa:ai:use")
    @PostMapping(value = "/points/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> pointsStream(@RequestBody(required = false) CaseGenPointsRequest request,
                                                      HttpServletResponse response) {
        Flux<ServerSentEvent<String>> flux = caseGenService.pointsStream(request);
        setSseHeaders(response);
        return flux;
    }

    /** 保存测试点草稿 */
    @SaCheckPermission("qa:ai:use")
    @PutMapping("/record/{recordNo}/testPoints")
    public SaResult saveTestPoints(@PathVariable("recordNo") String recordNo,
                                   @RequestBody(required = false) List<CaseGenTestPoint> testPoints) {
        return caseGenService.saveTestPoints(recordNo, testPoints);
    }

    /** 确认测试点 */
    @SaCheckPermission("qa:ai:use")
    @PostMapping("/record/{recordNo}/testPoints/confirm")
    public SaResult confirmTestPoints(@PathVariable("recordNo") String recordNo,
                                      @RequestBody(required = false) CaseGenConfirmRequest request) {
        return caseGenService.confirmTestPoints(recordNo, request);
    }

    /** 生成或调整用例草稿（SSE） */
    @SaCheckPermission("qa:ai:use")
    @PostMapping(value = "/cases/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> casesStream(@RequestBody(required = false) CaseGenCasesRequest request,
                                                     HttpServletResponse response) {
        Flux<ServerSentEvent<String>> flux = caseGenService.casesStream(request);
        setSseHeaders(response);
        return flux;
    }

    /** 保存用例草稿编辑结果 */
    @SaCheckPermission("qa:ai:use")
    @PutMapping("/record/{recordNo}/drafts")
    public SaResult saveDrafts(@PathVariable("recordNo") String recordNo,
                               @RequestBody(required = false) List<CaseGenCaseDraft> drafts) {
        return caseGenService.saveDrafts(recordNo, drafts);
    }

    /** 停止生成 */
    @SaCheckPermission("qa:ai:use")
    @PostMapping("/stop")
    public SaResult stop(@RequestParam("recordNo") String recordNo,
                         @RequestParam(value = "tpId", required = false) String tpId) {
        return caseGenService.stop(recordNo, tpId);
    }

    /** 流式重连或查询阶段结果（SSE） */
    @SaCheckPermission("qa:ai:use")
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> stream(@RequestParam("recordNo") String recordNo,
                                                @RequestParam(value = "tpId", required = false) String tpId,
                                                HttpServletResponse response) {
        Flux<ServerSentEvent<String>> flux = caseGenService.stream(recordNo, tpId);
        setSseHeaders(response);
        return flux;
    }

    /** 查询任务详情 */
    @SaCheckPermission("qa:ai:use")
    @GetMapping("/record/{recordNo}")
    public SaResult getRecord(@PathVariable("recordNo") String recordNo) {
        return caseGenService.getRecord(recordNo);
    }

    /** 查询需求下的用例生成任务列表 */
    @SaCheckPermission("qa:ai:use")
    @GetMapping("/records")
    public SaResult listRecords(@RequestParam(value = "requirementId", required = false) Integer requirementId) {
        return caseGenService.listRecords(requirementId);
    }

    /** 采纳用例草稿为正式用例 */
    @SaCheckPermission(value = {"qa:ai:use", "qa:testcase:create"}, mode = SaMode.AND)
    @PostMapping("/adopt")
    public SaResult adopt(@RequestBody(required = false) CaseGenAdoptRequest request) {
        return caseGenService.adopt(request);
    }

    /** 删除任务 */
    @SaCheckPermission("qa:ai:use")
    @DeleteMapping("/record/{recordNo}")
    public SaResult deleteRecord(@PathVariable("recordNo") String recordNo) {
        return caseGenService.deleteRecord(recordNo);
    }

    private static void setSseHeaders(HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-cache, no-transform");
        response.setHeader("X-Accel-Buffering", "no");
        response.setContentType("text/event-stream;charset=UTF-8");
    }
}
