package com.mokatest.platform.demos.ai.apicase.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import cn.dev33.satoken.util.SaResult;
import com.mokatest.platform.demos.ai.apicase.dto.ApiCaseAdoptRequest;
import com.mokatest.platform.demos.ai.apicase.dto.ApiCaseAppendRequest;
import com.mokatest.platform.demos.ai.apicase.dto.ApiCaseDraft;
import com.mokatest.platform.demos.ai.apicase.dto.ApiCaseGenerateRequest;
import com.mokatest.platform.demos.ai.apicase.dto.ApiCaseTrialRunRequest;
import com.mokatest.platform.demos.ai.apicase.service.AiApiCaseGenService;
import com.mokatest.platform.demos.ai.apicase.service.ApiCaseTypeCatalog;
import com.mokatest.platform.demos.ai.stream.AiUiMessageStreamWriter;
import com.mokatest.platform.demos.exception.BusinessException;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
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
import java.util.Map;
import java.util.function.Supplier;

/**
 * AI 生成单接口测试用例：指定接口 + 入参 -> 对话增量改草稿池（同步去重）-> 可选试跑 -> 勾选采纳。
 * SSE 统一输出 Vercel UI Message Stream v1（data-* JSON 帧 + [DONE]）。
 */
@RestController
@RequestMapping("/ai/apiCase")
public class AiApiCaseController {

    private final AiApiCaseGenService service;

    public AiApiCaseController(AiApiCaseGenService service) {
        this.service = service;
    }

    /** 可勾选的用例类型目录（分组树，含细分小项 code 与说明） */
    @SaCheckPermission("auto:api:view")
    @GetMapping("/caseTypes")
    public SaResult caseTypes() {
        return SaResult.ok().setData(ApiCaseTypeCatalog.treeView());
    }

    @SaCheckPermission("auto:api:create")
    @PostMapping(value = "/generate", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> generate(@RequestBody(required = false) ApiCaseGenerateRequest body,
                                                 HttpServletResponse response) {
        setSseHeaders(response);
        return guardStream(() -> service.generateStream(body));
    }

    @SaCheckPermission("auto:api:create")
    @PostMapping(value = "/append", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> append(@RequestBody(required = false) ApiCaseAppendRequest body,
                                               HttpServletResponse response) {
        setSseHeaders(response);
        return guardStream(() -> service.appendStream(body));
    }

    @SaCheckPermission("auto:api:create")
    @PostMapping(value = "/regenerate", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> regenerate(@RequestParam(required = false) String recordNo,
                                                   HttpServletResponse response) {
        setSseHeaders(response);
        return guardStream(() -> service.regenerateStream(recordNo));
    }

    @SaCheckPermission("auto:api:view")
    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> stream(@RequestBody(required = false) Map<String, Object> body,
                                               HttpServletResponse response) {
        setSseHeaders(response);
        Object no = body != null ? body.get("recordNo") : null;
        return guardStream(() -> service.attachStream(no != null ? String.valueOf(no) : null));
    }

    @SaCheckPermission("auto:api:create")
    @PostMapping("/stop")
    public SaResult stop(@RequestParam(required = false) String recordNo) {
        return service.stop(recordNo);
    }

    @SaCheckPermission("auto:api:view")
    @GetMapping("/records")
    public SaResult records(@RequestParam(required = false) Integer apiId) {
        return service.listRecords(apiId);
    }

    @SaCheckPermission("auto:api:view")
    @GetMapping("/record/{recordNo}")
    public SaResult record(@PathVariable("recordNo") String recordNo) {
        return service.getRecord(recordNo);
    }

    @SaCheckPermission("auto:api:create")
    @PutMapping("/record/{recordNo}/drafts")
    public SaResult saveDrafts(@PathVariable("recordNo") String recordNo,
                               @RequestBody(required = false) List<ApiCaseDraft> drafts) {
        return service.saveDrafts(recordNo, drafts);
    }

    @SaCheckPermission(value = {"auto:api:create", "auto:api:execute"}, mode = SaMode.AND)
    @PostMapping("/trialRun")
    public SaResult trialRun(@RequestBody(required = false) ApiCaseTrialRunRequest body) {
        return service.trialRun(body);
    }

    @SaCheckPermission("auto:api:create")
    @PostMapping("/adopt")
    public SaResult adopt(@RequestBody(required = false) ApiCaseAdoptRequest body) {
        return service.adopt(body);
    }

    @SaCheckPermission("auto:api:create")
    @PostMapping("/deleteRecord")
    public SaResult deleteRecord(@RequestParam(required = false) String recordNo) {
        return service.deleteRecord(recordNo);
    }

    private Flux<ServerSentEvent<String>> guardStream(Supplier<Flux<ServerSentEvent<String>>> supplier) {
        try {
            return supplier.get();
        } catch (Exception e) {
            String msg = e instanceof BusinessException ? e.getMessage()
                    : StringUtils.defaultIfBlank(e.getMessage(), "生成请求失败，请稍后重试");
            AiUiMessageStreamWriter writer = new AiUiMessageStreamWriter();
            writer.start("err", null);
            writer.error(StringUtils.abbreviate(msg, 500));
            writer.finish("error", null);
            writer.done();
            writer.complete();
            return writer.stream();
        }
    }

    private static void setSseHeaders(HttpServletResponse response) {
        if (response != null) {
            response.setHeader("Content-Type", "text/event-stream;charset=UTF-8");
            response.setHeader("x-vercel-ai-ui-message-stream", "v1");
            response.setHeader("Cache-Control", "no-cache, no-transform");
            response.setHeader("X-Accel-Buffering", "no");
        }
    }
}
