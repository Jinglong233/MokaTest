package com.mokatest.platform.demos.service.impl;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.mokatest.platform.demos.domain.ui.PlanWebhook;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class WebhookNotifyServiceTest {

    private HttpServer server;
    private final AtomicReference<String> capturedBody = new AtomicReference<>();
    private final AtomicReference<String> capturedQuery = new AtomicReference<>();

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void feishuSignatureGoesIntoBodyNotUrl() throws Exception {
        String url = startServer("{\"code\":0,\"msg\":\"success\"}");
        PlanWebhook hook = hook("FEISHU", url, "SEC-test-secret");

        String error = new WebhookNotifyServiceImpl().testSend(hook);

        assertThat(error).isNull();
        assertThat(capturedQuery.get()).isNull();
        JsonObject body = new Gson().fromJson(capturedBody.get(), JsonObject.class);
        assertThat(body.get("msg_type").getAsString()).isEqualTo("text");
        assertThat(body.has("timestamp")).isTrue();
        assertThat(body.has("sign")).isTrue();
        assertThat(body.getAsJsonObject("content").get("text").getAsString())
                .contains("MokaTest Webhook 测试");
    }

    @Test
    void feishuPlatformErrorIsReturned() throws Exception {
        String url = startServer("{\"code\":19021,\"data\":{},\"msg\":\"sign match fail or timestamp is not within one hour from current time\"}");
        PlanWebhook hook = hook("FEISHU", url, "SEC-test-secret");

        String error = new WebhookNotifyServiceImpl().testSend(hook);

        assertThat(error).contains("19021", "sign match fail");
    }

    @Test
    void mislabeledTypeStillSurfacesPlatformError() throws Exception {
        // 类型配置成钉钉但实际是飞书地址时，也要把飞书返回的错误透出来
        String url = startServer("{\"code\":19021,\"msg\":\"sign match fail\"}");
        PlanWebhook hook = hook("DINGTALK", url, "SEC-test-secret");

        String error = new WebhookNotifyServiceImpl().testSend(hook);

        assertThat(error).contains("19021");
    }

    @Test
    void dingTalkErrcodeIsReturned() throws Exception {
        String url = startServer("{\"errcode\":310000,\"errmsg\":\"keywords not in content\"}");
        PlanWebhook hook = hook("DINGTALK", url, "");

        String error = new WebhookNotifyServiceImpl().testSend(hook);

        assertThat(error).contains("310000", "keywords not in content");
    }

    private String startServer(String responseBody) throws Exception {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/hook", exchange -> {
            capturedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            capturedQuery.set(exchange.getRequestURI().getQuery());
            byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        return "http://localhost:" + server.getAddress().getPort() + "/hook";
    }

    private static PlanWebhook hook(String type, String url, String secret) {
        PlanWebhook hook = new PlanWebhook();
        hook.setType(type);
        hook.setUrl(url);
        hook.setName("测试");
        hook.setSecret(secret);
        return hook;
    }
}