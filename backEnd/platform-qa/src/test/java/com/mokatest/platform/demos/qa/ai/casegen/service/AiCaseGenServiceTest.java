package com.mokatest.platform.demos.qa.ai.casegen.service;

import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.util.SaResult;
import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.mokatest.platform.demos.ai.service.AiChatClientProvider;
import com.mokatest.platform.demos.ai.service.AiUsageRecorder;
import com.mokatest.platform.demos.config.saTokenConfig.ProjectContextHolder;
import com.mokatest.platform.demos.exception.BusinessException;
import com.mokatest.platform.demos.qa.ai.casegen.domain.AiCaseGenRecord;
import com.mokatest.platform.demos.qa.ai.casegen.dto.CaseGenAdoptRequest;
import com.mokatest.platform.demos.qa.ai.casegen.dto.CaseGenCasesRequest;
import com.mokatest.platform.demos.qa.ai.casegen.dto.CaseGenConfirmRequest;
import com.mokatest.platform.demos.qa.ai.casegen.dto.CaseGenPointsRequest;
import com.mokatest.platform.demos.qa.ai.casegen.mapper.AiCaseGenRecordMapper;
import com.mokatest.platform.demos.qa.ai.casegen.stream.AiCaseGenStreamRegistry;
import com.mokatest.platform.demos.qa.ai.casegen.stream.AiCaseGenStreamState;
import com.mokatest.platform.demos.qa.ai.common.RequirementContextSnapshotService;
import com.mokatest.platform.demos.qa.common.ProjectEntityGuard;
import com.mokatest.platform.demos.qa.domain.Requirement;
import com.mokatest.platform.demos.qa.domain.TestCase;
import com.mokatest.platform.demos.qa.knowledge.service.KnowledgeRetrievalService;
import com.mokatest.platform.demos.qa.mapper.RequirementMapper;
import com.mokatest.platform.demos.qa.service.TestCaseService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.http.codec.ServerSentEvent;
import reactor.core.publisher.Flux;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AiCaseGenServiceTest {

    private AiCaseGenRecordMapper recordMapper;
    private RequirementMapper requirementMapper;
    private AiChatClientProvider chatClientProvider;
    private AiUsageRecorder usageRecorder;
    private KnowledgeRetrievalService knowledgeRetrievalService;
    private TestCaseService testCaseService;
    private AiCaseGenStreamRegistry registry;
    private AiCaseGenService service;
    private AiCaseGenRecord insertedRecord;

    @BeforeEach
    void setUp() {
        recordMapper = mock(AiCaseGenRecordMapper.class);
        requirementMapper = mock(RequirementMapper.class);
        chatClientProvider = mock(AiChatClientProvider.class);
        usageRecorder = mock(AiUsageRecorder.class);
        knowledgeRetrievalService = mock(KnowledgeRetrievalService.class);
        when(knowledgeRetrievalService.retrieveForRequirement(any(), any(), any())).thenReturn(List.of());
        testCaseService = mock(TestCaseService.class);
        registry = new AiCaseGenStreamRegistry();
        ExecutorService executor = mock(ExecutorService.class);
        doAnswer(invocation -> {
            ((Runnable) invocation.getArgument(0)).run();
            return null;
        }).when(executor).execute(any(Runnable.class));
        service = new AiCaseGenService(recordMapper, requirementMapper, chatClientProvider, usageRecorder,
                new RequirementContextSnapshotService(requirementMapper, knowledgeRetrievalService),
                testCaseService, registry, executor, new AiCaseGenPromptService());
        ProjectContextHolder.setProjectId(1);
    }

    @AfterEach
    void tearDown() {
        ProjectContextHolder.clear();
    }

    @Test
    void pointsStreamCreatesTaskWithSnapshotAndStreamsEvents() {
        Requirement requirement = requirement(8, 1, "登录需求", "支持账号密码登录", "P1");
        when(requirementMapper.selectById(8)).thenReturn(requirement);
        when(requirementMapper.selectList(any())).thenReturn(List.of());
        OpenAiChatModel chatModel = mock(OpenAiChatModel.class);
        when(chatModel.getOptions()).thenReturn(OpenAiChatOptions.builder().model("test-model").build());
        when(chatClientProvider.getChatClient(1)).thenReturn(org.springframework.ai.chat.client.ChatClient.create(chatModel));
        String modelJson = "{\"testPoints\":[{\"title\":\"正常登录\",\"description\":\"验证登录\","
                + "\"quotes\":[\"支持账号密码登录\"]}]}";
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(chunk(modelJson), finishChunk()));
        when(recordMapper.insert(any(AiCaseGenRecord.class))).thenAnswer(invocation -> {
            AiCaseGenRecord record = invocation.getArgument(0);
            record.setId(100L);
            insertedRecord = record;
            return 1;
        });
        when(recordMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        when(recordMapper.selectOne(any())).thenAnswer(invocation -> insertedRecord);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsInt).thenReturn(7);
            CaseGenPointsRequest request = new CaseGenPointsRequest();
            request.setRequirementId(8);

            List<ServerSentEvent<String>> events = service.pointsStream(request).collectList().block();
            assertThat(events).isNotNull();
            assertThat(events).extracting(ServerSentEvent::event)
                    .contains("record", "stage", "delta", "result");
            ServerSentEvent<String> delta = events.stream()
                    .filter(e -> "delta".equals(e.event())).findFirst().orElseThrow();
            assertThat(delta.data()).contains("正常登录");
            ServerSentEvent<String> result = events.stream()
                    .filter(e -> "result".equals(e.event())).findFirst().orElseThrow();
            assertThat(result.data()).contains("\"recordNo\"", "\"testPointsDraft\"").doesNotContain("\"result\"");
        }

        ArgumentCaptor<AiCaseGenRecord> insertCaptor = ArgumentCaptor.forClass(AiCaseGenRecord.class);
        verify(recordMapper).insert(insertCaptor.capture());
        AiCaseGenRecord inserted = insertCaptor.getValue();
        assertThat(inserted.getRecordNo()).startsWith("cg_");
        assertThat(inserted.getRequirementId()).isEqualTo(8);
        assertThat(inserted.getStatus()).isEqualTo(AiCaseGenService.STATUS_POINTS_GENERATING);
        assertThat(inserted.getInputSnapshot()).contains("requirementFingerprint", "登录需求");
        assertThat(inserted.getInputSnapshot()).contains("relatedRequirements", "knowledge");

        ArgumentCaptor<UpdateWrapper<AiCaseGenRecord>> updateCaptor = ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(recordMapper).update(isNull(), updateCaptor.capture());
        assertThat(updateCaptor.getValue().getSqlSet()).contains("test_points_draft", "status");
        assertThat(updateCaptor.getValue().getParamNameValuePairs().values())
                .anyMatch(value -> String.valueOf(value).contains("正常登录"));
        verify(usageRecorder).record(any(), any(), any(), eq(AiUsageRecorder.SCENE_CASE_GEN_POINTS),
                any(), any(), any(), any(), anyLong(), eq(true), any(), any());
    }

    @Test
    void pointsStreamFeedsValidationErrorIntoSecondAttempt() {
        Requirement requirement = requirement(8, 1, "登录需求", "支持账号密码登录", "P1");
        when(requirementMapper.selectById(8)).thenReturn(requirement);
        when(requirementMapper.selectList(any())).thenReturn(List.of());
        OpenAiChatModel chatModel = mock(OpenAiChatModel.class);
        when(chatModel.getOptions()).thenReturn(OpenAiChatOptions.builder().model("test-model").build());
        when(chatClientProvider.getChatClient(1)).thenReturn(org.springframework.ai.chat.client.ChatClient.create(chatModel));
        String badJson = "{\"testPoints\":[{\"title\":\"编造场景\",\"description\":\"\","
                + "\"quotes\":[\"需求里没有这句话\"]}]}";
        String goodJson = "{\"testPoints\":[{\"title\":\"正常登录\",\"description\":\"验证登录\","
                + "\"quotes\":[\"支持账号密码登录\"]}]}";
        when(chatModel.stream(any(Prompt.class)))
                .thenReturn(Flux.just(chunk(badJson), finishChunk()), Flux.just(chunk(goodJson), finishChunk()));
        when(recordMapper.insert(any(AiCaseGenRecord.class))).thenAnswer(invocation -> {
            AiCaseGenRecord record = invocation.getArgument(0);
            record.setId(101L);
            insertedRecord = record;
            return 1;
        });
        when(recordMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        when(recordMapper.selectOne(any())).thenAnswer(invocation -> insertedRecord);

        CaseGenPointsRequest request = new CaseGenPointsRequest();
        request.setRequirementId(8);
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsInt).thenReturn(7);
            service.pointsStream(request).collectList().block();
        }

        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel, times(2)).stream(promptCaptor.capture());
        assertThat(userText(promptCaptor.getAllValues().get(0))).doesNotContain("上次校验错误");
        assertThat(userText(promptCaptor.getAllValues().get(1)))
                .contains("上次校验错误", "原文摘录在需求与知识内容中不存在");
    }

    @Test
    void casesStreamPassesGeneratedCaseSummaryToNextPoint() {
        AiCaseGenRecord record = newRecord("cg_cases");
        record.setStatus(AiCaseGenService.STATUS_POINTS_CONFIRMED);
        record.setRequirementId(9);
        record.setInputSnapshot(snapshotWithCurrentFingerprint(9));
        record.setTestPointsConfirmed("[{\"tpId\":\"tp1\",\"title\":\"正常登录\",\"included\":true,"
                + "\"sort\":0,\"caseStatus\":\"READY\"},{\"tpId\":\"tp2\",\"title\":\"密码错误\","
                + "\"included\":true,\"sort\":1,\"caseStatus\":\"PENDING\"}]");
        record.setCaseDrafts("[{\"draftId\":\"draft1\",\"tpId\":\"tp1\",\"caseName\":\"账号密码登录通过\","
                + "\"testSteps\":[{\"step\":\"输入账号密码\",\"expected\":\"登录成功\"}],"
                + "\"caseType\":\"FUNCTION\",\"priority\":\"P1\",\"status\":\"ACTIVE\"}]");
        when(recordMapper.selectOne(any())).thenReturn(record);
        when(requirementMapper.selectById(9)).thenReturn(requirement(9, 1, "登录需求", "支持登录", "P1"));
        when(recordMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        OpenAiChatModel chatModel = mock(OpenAiChatModel.class);
        when(chatModel.getOptions()).thenReturn(OpenAiChatOptions.builder().model("test-model").build());
        when(chatClientProvider.getChatClient(1)).thenReturn(org.springframework.ai.chat.client.ChatClient.create(chatModel));
        String modelJson = "{\"cases\":[{\"caseName\":\"密码错误提示\",\"testSteps\":"
                + "[{\"step\":\"输入错误密码\",\"expected\":\"提示密码错误\"}],\"priority\":\"P1\"}]}";
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(chunk(modelJson), finishChunk()));

        CaseGenCasesRequest request = new CaseGenCasesRequest();
        request.setRecordNo("cg_cases");
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsInt).thenReturn(7);
            service.casesStream(request).collectList().block();
        }

        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(promptCaptor.capture());
        assertThat(userText(promptCaptor.getValue())).contains("已生成用例", "账号密码登录通过");
    }

    @Test
    void adoptRejectsUncoveredIncludedPointsWithoutConfirm() {
        AiCaseGenRecord record = uncoveredRecord("cg_uncovered");
        record.setStatus(AiCaseGenService.STATUS_CASES_PENDING_REVIEW);
        record.setRequirementId(9);
        record.setInputSnapshot(snapshotWithCurrentFingerprint(9));
        when(recordMapper.selectOne(any())).thenReturn(record);
        when(requirementMapper.selectById(9)).thenReturn(requirement(9, 1, "登录需求", "支持登录", "P1"));

        CaseGenAdoptRequest request = new CaseGenAdoptRequest();
        request.setRecordNo("cg_uncovered");
        request.setDraftIds(List.of("draft1"));
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsInt).thenReturn(7);
            assertThatThrownBy(() -> service.adopt(request))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("尚无有效用例");
        }
        verify(testCaseService, never()).saveOrUpdateCase(any(TestCase.class));
    }

    @Test
    void adoptWithConfirmUncoveredCompletesAndReturnsUncoveredPoints() {
        AiCaseGenRecord record = uncoveredRecord("cg_uncovered_ok");
        record.setStatus(AiCaseGenService.STATUS_CASES_PENDING_REVIEW);
        record.setRequirementId(9);
        record.setInputSnapshot(snapshotWithCurrentFingerprint(9));
        when(recordMapper.selectOne(any())).thenReturn(record);
        when(requirementMapper.selectById(9)).thenReturn(requirement(9, 1, "登录需求", "支持登录", "P1"));
        when(testCaseService.saveOrUpdateCase(any(TestCase.class))).thenReturn(SaResult.ok().setData(1002));
        when(recordMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);

        CaseGenAdoptRequest request = new CaseGenAdoptRequest();
        request.setRecordNo("cg_uncovered_ok");
        request.setDraftIds(List.of("draft1"));
        request.setConfirmUncovered(true);
        SaResult result;
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsInt).thenReturn(7);
            result = service.adopt(request);
        }

        assertThat(result.getCode()).isEqualTo(200);
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) result.getData();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> uncovered = (List<Map<String, Object>>) data.get("uncovered");
        assertThat(uncovered).hasSize(1);
        assertThat(uncovered.get(0).get("title")).isEqualTo("密码错误");
    }

    @Test
    void confirmRejectsWhenRequirementChangedWithoutConfirmOutdated() {
        AiCaseGenRecord record = newRecord("cg_changed");
        record.setStatus(AiCaseGenService.STATUS_POINTS_PENDING_CONFIRM);
        record.setRequirementId(9);
        record.setInputSnapshot("{\"requirementFingerprint\":\"old-fp\",\"requirement\":{\"title\":\"旧需求\"}}");
        record.setTestPointsDraft("[{\"tpId\":\"tp1\",\"title\":\"测试点\",\"included\":true,\"sort\":0}]");
        when(recordMapper.selectOne(any())).thenReturn(record);
        when(requirementMapper.selectById(9)).thenReturn(requirement(9, 1, "新需求", "描述", "P1"));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsInt).thenReturn(7);
            assertThatThrownBy(() -> service.confirmTestPoints("cg_changed", new CaseGenConfirmRequest()))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("需求已更新");
        }
    }

    @Test
    void adoptCreatesFormalCasesAndWritesAdoptedId() {
        AiCaseGenRecord record = draftReadyRecord("cg_adopt1");
        record.setStatus(AiCaseGenService.STATUS_CASES_PENDING_REVIEW);
        record.setRequirementId(9);
        record.setInputSnapshot(snapshotWithCurrentFingerprint(9));
        when(recordMapper.selectOne(any())).thenReturn(record);
        when(requirementMapper.selectById(9)).thenReturn(requirement(9, 1, "登录需求", "支持登录", "P1"));
        when(testCaseService.saveOrUpdateCase(any(TestCase.class))).thenReturn(SaResult.ok().setData(1001));
        when(recordMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);

        CaseGenAdoptRequest request = new CaseGenAdoptRequest();
        request.setRecordNo("cg_adopt1");
        request.setDraftIds(List.of("draft1"));
        SaResult result;
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsInt).thenReturn(7);
            result = service.adopt(request);
        }

        assertThat(result.getCode()).isEqualTo(200);
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) result.getData();
        assertThat(data.get("status")).isEqualTo(AiCaseGenService.STATUS_COMPLETED);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> adopted = (List<Map<String, Object>>) data.get("adopted");
        assertThat(adopted).hasSize(1);
        assertThat(adopted.get(0).get("caseId")).isEqualTo(1001);

        ArgumentCaptor<TestCase> caseCaptor = ArgumentCaptor.forClass(TestCase.class);
        verify(testCaseService).saveOrUpdateCase(caseCaptor.capture());
        TestCase saved = caseCaptor.getValue();
        assertThat(saved.getCaseName()).isEqualTo("正常登录");
        assertThat(saved.getCaseType()).isEqualTo("FUNCTION");
        assertThat(saved.getPriority()).isEqualTo("P1");
        assertThat(saved.getRequirementId()).isEqualTo(9);
        assertThat(saved.getTestSteps()).hasSize(1);
        assertThat(saved.getTestSteps().get(0).getExpected()).isEqualTo("登录成功");

        ArgumentCaptor<UpdateWrapper<AiCaseGenRecord>> updateCaptor = ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(recordMapper).update(isNull(), updateCaptor.capture());
        assertThat(updateCaptor.getValue().getSqlSet()).contains("case_drafts", "status", "adopt_time");
        assertThat(updateCaptor.getValue().getParamNameValuePairs().values())
                .anyMatch(value -> String.valueOf(value).contains("\"adoptedCaseId\":1001"));
    }

    @Test
    void adoptCompletedTaskIsIdempotentForAlreadyAdoptedDrafts() {
        AiCaseGenRecord record = draftReadyRecord("cg_done");
        record.setStatus(AiCaseGenService.STATUS_COMPLETED);
        record.setCaseDrafts("[{\"draftId\":\"draft1\",\"tpId\":\"tp1\",\"caseName\":\"正常登录\","
                + "\"preCondition\":\"已注册账号\",\"testSteps\":[{\"step\":\"输入账号密码并登录\","
                + "\"expected\":\"登录成功\"}],\"caseType\":\"FUNCTION\",\"priority\":\"P1\","
                + "\"status\":\"ACTIVE\",\"adoptedCaseId\":1001}]");
        record.setRequirementId(9);
        when(recordMapper.selectOne(any())).thenReturn(record);
        when(recordMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);

        CaseGenAdoptRequest request = new CaseGenAdoptRequest();
        request.setRecordNo("cg_done");
        request.setDraftIds(List.of("draft1"));
        SaResult result;
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsInt).thenReturn(7);
            result = service.adopt(request);
        }

        assertThat(result.getCode()).isEqualTo(200);
        verify(testCaseService, never()).saveOrUpdateCase(any(TestCase.class));
        verify(recordMapper, never()).update(isNull(), any(UpdateWrapper.class));
    }

    @Test
    void stopRejectsMismatchedTpIdAndStopsMatchingPoint() {
        AiCaseGenRecord record = newRecord("cg_run");
        record.setStatus(AiCaseGenService.STATUS_CASES_GENERATING);
        when(recordMapper.selectOne(any())).thenReturn(record);
        AiCaseGenStreamState state = new AiCaseGenStreamState("cg_run", AiCaseGenStreamState.KIND_CASES,
                "tp1", 1, null, 7);
        state.setCurrentTpId("tp1");
        registry.register(state);

        assertThatThrownBy(() -> service.stop("cg_run", "tp2"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("指定测试点当前未在生成");
        assertThat(state.isStopRequested()).isFalse();

        SaResult result = service.stop("cg_run", "tp1");
        assertThat(result.getCode()).isEqualTo(200);
        assertThat(state.isStopRequested()).isTrue();
    }

    @Test
    void deleteRejectsCompletedRecord() {
        AiCaseGenRecord record = draftReadyRecord("cg_completed");
        record.setStatus(AiCaseGenService.STATUS_COMPLETED);
        when(recordMapper.selectOne(any())).thenReturn(record);

        assertThatThrownBy(() -> service.deleteRecord("cg_completed"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已完成的任务不能删除");
        verify(recordMapper, never()).update(isNull(), any(UpdateWrapper.class));
    }

    // ==================== 测试数据辅助 ====================

    private static Requirement requirement(Integer id, Integer projectId, String title, String desc, String priority) {
        Requirement requirement = new Requirement();
        requirement.setId(id);
        requirement.setProjectId(projectId);
        requirement.setTitle(title);
        requirement.setDescription(desc);
        requirement.setPriority(priority);
        return requirement;
    }

    private static AiCaseGenRecord newRecord(String recordNo) {
        AiCaseGenRecord record = new AiCaseGenRecord();
        record.setId(1L);
        record.setRecordNo(recordNo);
        record.setProjectId(1);
        record.setStatus(AiCaseGenService.STATUS_POINTS_PENDING_CONFIRM);
        record.setInputSnapshot("{}");
        record.setTestPointsDraft("[]");
        record.setTestPointsConfirmed("[]");
        record.setCaseDrafts("[]");
        return record;
    }

    private static AiCaseGenRecord draftReadyRecord(String recordNo) {
        AiCaseGenRecord record = newRecord(recordNo);
        record.setCaseDrafts("[{\"draftId\":\"draft1\",\"tpId\":\"tp1\",\"caseName\":\"正常登录\","
                + "\"preCondition\":\"已注册账号\",\"testSteps\":[{\"step\":\"输入账号密码并登录\","
                + "\"expected\":\"登录成功\"}],\"caseType\":\"FUNCTION\",\"priority\":\"P1\",\"status\":\"ACTIVE\"}]");
        return record;
    }

    private static String snapshotWithCurrentFingerprint(Integer requirementId) {
        Requirement current = requirement(requirementId, 1, "登录需求", "支持登录", "P1");
        return JSON.toJSONString(Map.of("requirementFingerprint", fingerprint(current)));
    }

    private static String fingerprint(Requirement requirement) {
        try {
            String content = requirement.getTitle() + "\n" + requirement.getDescription() + "\n"
                    + requirement.getPriority();
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(content.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static AiCaseGenRecord uncoveredRecord(String recordNo) {
        AiCaseGenRecord record = newRecord(recordNo);
        record.setTestPointsConfirmed("[{\"tpId\":\"tp1\",\"title\":\"正常登录\",\"included\":true,"
                + "\"sort\":0,\"caseStatus\":\"READY\"},{\"tpId\":\"tp2\",\"title\":\"密码错误\","
                + "\"included\":true,\"sort\":1,\"caseStatus\":\"FAILED\"}]");
        record.setCaseDrafts("[{\"draftId\":\"draft1\",\"tpId\":\"tp1\",\"caseName\":\"正常登录\","
                + "\"preCondition\":\"已注册账号\",\"testSteps\":[{\"step\":\"输入账号密码并登录\","
                + "\"expected\":\"登录成功\"}],\"caseType\":\"FUNCTION\",\"priority\":\"P1\",\"status\":\"ACTIVE\"}]");
        return record;
    }

    private static String userText(Prompt prompt) {
        return prompt.getInstructions().stream()
                .filter(message -> message instanceof UserMessage)
                .map(message -> ((UserMessage) message).getText())
                .findFirst()
                .orElse("");
    }

    private static ChatResponse chunk(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }

    private static ChatResponse finishChunk() {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(""),
                ChatGenerationMetadata.builder().finishReason("stop").build())));
    }
}
