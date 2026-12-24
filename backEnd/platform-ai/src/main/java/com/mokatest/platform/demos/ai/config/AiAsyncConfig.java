package com.mokatest.platform.demos.ai.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * AI 流式生成线程池。
 * 生成任务与请求线程隔离，避免长连接占用 Servlet 线程。
 */
@Configuration
public class AiAsyncConfig {

    @Bean(name = "aiExecutor", destroyMethod = "shutdown")
    public ExecutorService aiExecutor() {
        ThreadFactory factory = new ThreadFactory() {
            private final AtomicInteger seq = new AtomicInteger(1);

            @Override
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "ai-stream-" + seq.getAndIncrement());
                t.setDaemon(true);
                return t;
            }
        };
        return Executors.newFixedThreadPool(8, factory);
    }

    /** SSE 心跳调度器（: ping），随流生命周期注册/注销 */
    @Bean(name = "aiScheduler", destroyMethod = "shutdown")
    public ScheduledExecutorService aiScheduler() {
        return Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "ai-sse-heartbeat");
            t.setDaemon(true);
            return t;
        });
    }
}
