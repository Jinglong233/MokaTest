package com.mokatest.platform.demos.qa.ai.requirementreview.service;

import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.util.SaResult;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.mokatest.platform.demos.ai.service.AiChatClientProvider;
import com.mokatest.platform.demos.ai.service.AiUsageRecorder;
import com.mokatest.platform.demos.config.saTokenConfig.ProjectContextHolder;
import com.mokatest.platform.demos.exception.BusinessException;
import com.mokatest.platform.demos.qa.ai.common.RequirementContextSnapshotService;
import com.mokatest.platform.demos.qa.ai.requirementreview.domain.AiRequirementReview;
import com.mokatest.platform.demos.qa.ai.requirementreview.dto.RequirementReviewFindingUpdate;
import com.mokatest.platform.demos.qa.ai.requirementreview.dto.RequirementReviewRequest;
import com.mokatest.platform.demos.qa.ai.requirementreview.mapper.AiRequirementReviewMapper;
import com.mokatest.platform.demos.qa.ai.requirementreview.stream.RequirementReviewStreamRegistry;
import com.mokatest.platform.demos.qa.ai.requirementreview.stream.RequirementReviewStreamState;
import com.mokatest.platform.demos.qa.domain.Requirement;
import com.mokatest.platform.demos.qa.mapper.RequirementMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.http.codec.ServerSentEvent;
import reactor.core.publisher.Flux;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicReference;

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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AiRequirementReviewServiceTest {

    private AiRequirementReviewMapper reviewMapper;
    private RequirementMapper requirementMapper;
    private RequirementContextSnapshotService snapshotService;
    private AiChatClientProvider chatClientProvider;
    private AiUsageRecorder usageRecorder;
    private RequirementReviewStreamRegistry registry;
    private AiRequirementReviewService service;
    private AtomicReference<AiRequirementReview> storedReview;

    @BeforeEach
    void setUp() {
        reviewMapper = mock(AiRequirementReviewMapper.class);
        requirementMapper = mock(RequirementMapper.class);
        snapshotService = mock(RequirementContextSnapshotService.class);
        when(snapshotService.isRequirementChanged(any(), any(), any())).thenReturn(false);
        chatClientProvider = mock(AiChatClientProvider.class);
        usageRecorder = mock(AiUsageRecorder.class);
        registry = new RequirementReviewStreamRegistry();
        ExecutorService executor = mock(ExecutorService.class);
        doAnswer(invocation -> {
            ((Runnable) invocation.getArgument(0)).run();
            return null;
        }).when(executor).execute(any(Runnable.class));
        storedReview = new AtomicReference<>();
        service = new AiRequirementReviewService(reviewMapper, requirementMapper, snapshotService,
                chatClientProvider, usageRecorder, registry, executor, new RequirementReviewPromptService());
        ProjectContextHolder.setProjectId(1);
    }

    @AfterEach
    void tearDown() {
        ProjectContextHolder.clear();
    }

    @Test
    void streamCreatesReviewWithSnapshotAndStreamsEvents() {
        Requirement requirement = requirement(8, "登录需求", "支持账号密码登录");
        when(requirementMapper.selectById(8)).thenReturn(requirement);
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("requirement", Map.of("title", "登录需求"));
        snapshot.put("requirementFingerprint", "fp-1");
        snapshot.put("knowledge", List.of());
        when(snapshotService.buildSnapshot(1, requirement)).thenReturn(snapshot);
        when(reviewMapper.selectList(any())).thenReturn(List.of());
        OpenAiChatModel chatModel = mock(OpenAiChatModel.class);
        when(chatModel.getOptions()).thenReturn(OpenAiChatOptions.builder().model("test-model").build());
        when(chatClientProvider.getChatClient(1)).thenReturn(org.springframework.ai.chat.client.ChatClient.create(chatModel));
        String modelJson = "{\"findings\":[{\"category\":\"信息缺失\",\"severity\":\"MAJOR\","
                + "\"field\":\"description\",\"quote\":\"支持账号密码登录\",\"description\":\"未说明密码错误提示\","
                + "\"risk\":\"测试无法验证\",\"suggestionType\":\"CONFIRM\",\"question\":\"密码错误提示文案是什么\"}]}";
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(chunk(modelJson), finishChunk()));
        when(reviewMapper.insert(any(AiRequirementReview.class))).thenAnswer(invocation -> {
            AiRequirementReview review = invocation.getArgument(0);
            review.setId(100L);
            storedReview.set(review);
            return 1;
        });
        when(reviewMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        when(reviewMapper.selectOne(any())).thenAnswer(invocation -> storedReview.get());

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsInt).thenReturn(7);
            RequirementReviewRequest request = new RequirementReviewRequest();
            request.setRequirementId(8);

            List<ServerSentEvent<String>> events = service.stream(request).collectList().block();
            assertThat(events).isNotNull();
            assertThat(events).extracting(ServerSentEvent::event)
                    .contains("record", "stage", "delta", "result");
            ServerSentEvent<String> delta = events.stream()
                    .filter(e -> "delta".equals(e.event())).findFirst().orElseThrow();
            assertThat(delta.data()).contains("密码错误提示");
            ServerSentEvent<String> result = events.stream()
                    .filter(e -> "result".equals(e.event())).findFirst().orElseThrow();
            assertThat(result.data()).contains("\"reviewNo\"", "\"findings\"", "\"requirementChanged\"");
        }

        ArgumentCaptor<AiRequirementReview> insertCaptor = ArgumentCaptor.forClass(AiRequirementReview.class);
        verify(reviewMapper).insert(insertCaptor.capture());
        AiRequirementReview inserted = insertCaptor.getValue();
        assertThat(inserted.getReviewNo()).startsWith("rr_");
        assertThat(inserted.getRequirementId()).isEqualTo(8);
        assertThat(inserted.getStatus()).isEqualTo(AiRequirementReviewService.STATUS_RUNNING);
        assertThat(inserted.getInputSnapshot()).contains("requirementFingerprint", "登录需求");

        ArgumentCaptor<UpdateWrapper<AiRequirementReview>> updateCaptor = ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(reviewMapper).update(isNull(), updateCaptor.capture());
        assertThat(updateCaptor.getValue().getSqlSet()).contains("findings", "status");
        assertThat(updateCaptor.getValue().getParamNameValuePairs().values())
                .anyMatch(value -> String.valueOf(value).contains("密码错误提示"));
        verify(usageRecorder).record(any(), any(), any(), eq(AiUsageRecorder.SCENE_REQUIREMENT_REVIEW),
                any(), any(), any(), any(), anyLong(), eq(true), any(), any());
    }

    @Test
    void streamRejectsWhenRequirementAlreadyUnderReview() {
        Requirement requirement = requirement(8, "登录需求", "支持账号密码登录");
        when(requirementMapper.selectById(8)).thenReturn(requirement);
        AiRequirementReview running = review("rr_busy", 8, AiRequirementReviewService.STATUS_RUNNING);
        when(reviewMapper.selectList(any())).thenReturn(List.of(running));
        RequirementReviewStreamState state = new RequirementReviewStreamState("rr_busy", 1, null, 7);
        registry.register(state);
        when(snapshotService.isRequirementChanged(any(), any(), any())).thenReturn(false);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsInt).thenReturn(7);
            RequirementReviewRequest request = new RequirementReviewRequest();
            request.setRequirementId(8);
            assertThatThrownBy(() -> service.stream(request))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("该需求正在评审中");
        }
        verify(reviewMapper, never()).insert(any(AiRequirementReview.class));
    }

    @Test
    void saveFindingsUpdatesOnlyHandlingFields() {
        AiRequirementReview review = review("rr_done", 8, AiRequirementReviewService.STATUS_COMPLETED);
        review.setFindings("[{\"findingId\":\"rf_1\",\"category\":\"信息缺失\",\"severity\":\"MAJOR\","
                + "\"field\":\"description\",\"quote\":\"支持登录\",\"description\":\"缺少失败提示\","
                + "\"risk\":\"测试无法验证\",\"suggestionType\":\"CONFIRM\",\"question\":\"失败提示是什么\","
                + "\"status\":\"OPEN\"}]");
        when(reviewMapper.selectOne(any())).thenReturn(review);
        when(reviewMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);

        RequirementReviewFindingUpdate update = new RequirementReviewFindingUpdate();
        update.setFindingId("rf_1");
        update.setStatus("adopted");
        update.setConfirmAnswer("已补充失败提示");
        SaResult result;
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsInt).thenReturn(7);
            result = service.saveFindings("rr_done", List.of(update));
        }

        assertThat(result.getCode()).isEqualTo(200);
        ArgumentCaptor<UpdateWrapper<AiRequirementReview>> updateCaptor = ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(reviewMapper).update(isNull(), updateCaptor.capture());
        assertThat(updateCaptor.getValue().getSqlSet()).contains("findings");
        assertThat(updateCaptor.getValue().getParamNameValuePairs().values())
                .anyMatch(value -> String.valueOf(value).contains("\"status\":\"ADOPTED\""))
                .anyMatch(value -> String.valueOf(value).contains("已补充失败提示"))
                .anyMatch(value -> String.valueOf(value).contains("缺少失败提示"));
    }

    @Test
    void saveFindingsRejectsUnknownStatus() {
        AiRequirementReview review = review("rr_done", 8, AiRequirementReviewService.STATUS_COMPLETED);
        review.setFindings("[{\"findingId\":\"rf_1\",\"description\":\"缺少失败提示\",\"status\":\"OPEN\"}]");
        when(reviewMapper.selectOne(any())).thenReturn(review);
        RequirementReviewFindingUpdate update = new RequirementReviewFindingUpdate();
        update.setFindingId("rf_1");
        update.setStatus("INVALID");

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsInt).thenReturn(7);
            assertThatThrownBy(() -> service.saveFindings("rr_done", List.of(update)))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("处理状态不合法");
        }
        verify(reviewMapper, never()).update(isNull(), any(UpdateWrapper.class));
    }

    @Test
    void getRecordBuildsComparisonWithPreviousReview() {
        AiRequirementReview current = review("rr_new", 8, AiRequirementReviewService.STATUS_COMPLETED);
        current.setPreviousReviewId(5L);
        current.setFindings("[{\"findingId\":\"rf_a\",\"category\":\"信息缺失\",\"severity\":\"MAJOR\","
                + "\"description\":\"旧问题仍在\",\"status\":\"OPEN\",\"previousFindingId\":\"rf_old1\"},"
                + "{\"findingId\":\"rf_b\",\"category\":\"边界异常\",\"severity\":\"MINOR\","
                + "\"description\":\"新发现问题\",\"status\":\"OPEN\"}]");
        AiRequirementReview previous = review("rr_old", 8, AiRequirementReviewService.STATUS_COMPLETED);
        previous.setId(5L);
        previous.setFindings("[{\"findingId\":\"rf_old1\",\"category\":\"信息缺失\",\"severity\":\"MAJOR\","
                + "\"description\":\"旧问题仍在\",\"status\":\"OPEN\"},"
                + "{\"findingId\":\"rf_old2\",\"category\":\"表述歧义\",\"severity\":\"MAJOR\","
                + "\"description\":\"本轮未再检出的问题\",\"status\":\"OPEN\"}]");
        when(reviewMapper.selectOne(any())).thenReturn(current);
        when(reviewMapper.selectById(5L)).thenReturn(previous);

        SaResult result = service.getRecord("rr_new");

        assertThat(result.getCode()).isEqualTo(200);
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) result.getData();
        assertThat(data.get("previousReviewNo")).isEqualTo("rr_old");
        @SuppressWarnings("unchecked")
        Map<String, Object> comparison = (Map<String, Object>) data.get("comparison");
        assertThat((List<?>) comparison.get("newFindings")).hasSize(1);
        assertThat((List<?>) comparison.get("continuingFindings")).hasSize(1);
        assertThat((List<?>) comparison.get("notDetectedFindings")).hasSize(1);
        assertThat(comparison.get("previousReviewNo")).isEqualTo("rr_old");
    }

    @Test
    void stopRequestsActiveReviewStream() {
        AiRequirementReview review = review("rr_run", 8, AiRequirementReviewService.STATUS_RUNNING);
        when(reviewMapper.selectOne(any())).thenReturn(review);
        RequirementReviewStreamState state = new RequirementReviewStreamState("rr_run", 1, null, 7);
        registry.register(state);

        SaResult result = service.stop("rr_run");

        assertThat(result.getCode()).isEqualTo(200);
        assertThat(state.isStopRequested()).isTrue();
    }

    @Test
    void deleteRecordMarksLogicalDelete() {
        AiRequirementReview review = review("rr_done", 8, AiRequirementReviewService.STATUS_COMPLETED);
        when(reviewMapper.selectOne(any())).thenReturn(review);
        when(reviewMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);

        SaResult result = service.deleteRecord("rr_done");

        assertThat(result.getCode()).isEqualTo(200);
        ArgumentCaptor<UpdateWrapper<AiRequirementReview>> updateCaptor = ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(reviewMapper).update(isNull(), updateCaptor.capture());
        assertThat(updateCaptor.getValue().getSqlSet()).contains("is_deleted", "deleted_at");
    }

    // ==================== 测试数据辅助 ====================

    private static Requirement requirement(Integer id, String title, String desc) {
        Requirement requirement = new Requirement();
        requirement.setId(id);
        requirement.setProjectId(1);
        requirement.setTitle(title);
        requirement.setDescription(desc);
        requirement.setPriority("P1");
        return requirement;
    }

    private static AiRequirementReview review(String reviewNo, Integer requirementId, String status) {
        AiRequirementReview review = new AiRequirementReview();
        review.setId(1L);
        review.setReviewNo(reviewNo);
        review.setProjectId(1);
        review.setRequirementId(requirementId);
        review.setStatus(status);
        review.setInputSnapshot("{\"requirementFingerprint\":\"fp-1\"}");
        review.setFindings("[]");
        review.setIsDeleted(0);
        return review;
    }

    private static ChatResponse chunk(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }

    private static ChatResponse finishChunk() {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(""),
                ChatGenerationMetadata.builder().finishReason("stop").build())));
    }
}
