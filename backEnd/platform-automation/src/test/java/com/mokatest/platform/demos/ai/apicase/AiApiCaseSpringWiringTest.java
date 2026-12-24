package com.mokatest.platform.demos.ai.apicase;

import com.mokatest.platform.demos.ai.apicase.controller.AiApiCaseController;
import com.mokatest.platform.demos.ai.apicase.mapper.AiApiCaseGenRecordMapper;
import com.mokatest.platform.demos.ai.apicase.service.AiApiCaseGenService;
import com.mokatest.platform.demos.ai.apicase.service.AiApiCasePromptService;
import com.mokatest.platform.demos.ai.apicase.service.ApiCaseDraftMaterializer;
import com.mokatest.platform.demos.ai.apicase.service.ApiCaseDraftValidator;
import com.mokatest.platform.demos.ai.apicase.service.ApiCaseFormatValidator;
import com.mokatest.platform.demos.ai.apicase.service.ApiCasePoolMerger;
import com.mokatest.platform.demos.ai.apicase.stream.AiApiCaseStreamRegistry;
import com.mokatest.platform.demos.ai.service.AiChatClientProvider;
import com.mokatest.platform.demos.ai.service.AiUsageRecorder;
import com.mokatest.platform.demos.api.mapper.ApiRequestMapper;
import com.mokatest.platform.demos.api.mapper.EnvironmentMapper;
import com.mokatest.platform.demos.api.service.ApiRequestService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 验证 Spring 容器能真实完成全部构造器依赖装配（防 Boot 4 无 ObjectMapper Bean 之类的启动失败）。
 */
class AiApiCaseSpringWiringTest {

    @Test
    void controllerAndServiceWiredBySpringContext() {
        try (AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean(AiApiCaseGenRecordMapper.class,
                    () -> Mockito.mock(AiApiCaseGenRecordMapper.class));
            ctx.registerBean(ApiRequestMapper.class, () -> Mockito.mock(ApiRequestMapper.class));
            ctx.registerBean(EnvironmentMapper.class, () -> Mockito.mock(EnvironmentMapper.class));
            ctx.registerBean(ApiRequestService.class, () -> Mockito.mock(ApiRequestService.class));
            ctx.registerBean(AiChatClientProvider.class, () -> Mockito.mock(AiChatClientProvider.class));
            ctx.registerBean(AiUsageRecorder.class, () -> Mockito.mock(AiUsageRecorder.class));
            ctx.register(BeansConfig.class, AiApiCasePromptService.class, ApiCaseDraftValidator.class,
                    ApiCaseFormatValidator.class, ApiCaseDraftMaterializer.class,
                    ApiCasePoolMerger.class, AiApiCaseStreamRegistry.class,
                    AiApiCaseGenService.class, AiApiCaseController.class);
            ctx.refresh();

            assertNotNull(ctx.getBean(AiApiCaseController.class));
            assertNotNull(ctx.getBean(AiApiCaseGenService.class));
        }
    }

    @Configuration
    static class BeansConfig {
        @Bean(name = "aiExecutor", destroyMethod = "shutdown")
        ExecutorService aiExecutor() {
            return Executors.newSingleThreadExecutor();
        }

        @Bean(name = "aiScheduler", destroyMethod = "shutdown")
        java.util.concurrent.ScheduledExecutorService aiScheduler() {
            return Executors.newSingleThreadScheduledExecutor();
        }
    }
}
