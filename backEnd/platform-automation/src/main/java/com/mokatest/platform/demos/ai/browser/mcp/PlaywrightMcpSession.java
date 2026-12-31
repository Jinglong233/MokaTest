package com.mokatest.platform.demos.ai.browser.mcp;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapperSupplier;
import io.modelcontextprotocol.spec.McpSchema;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.tool.ToolCallback;

import java.net.http.HttpRequest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 单个浏览器会话对应的 Playwright MCP HTTP 客户端（一个有状态会话独占一个实例）。
 */
public class PlaywrightMcpSession implements AutoCloseable {

    private final McpSyncClient client;
    private final Map<String, ToolCallback> toolCallbacks;
    private final AtomicBoolean closed = new AtomicBoolean(false);

    private PlaywrightMcpSession(McpSyncClient client, Map<String, ToolCallback> toolCallbacks) {
        this.client = client;
        this.toolCallbacks = toolCallbacks;
    }

    public static PlaywrightMcpSession open(Config config) {
        McpServerLauncher.ensureRunning(config.baseUrl(), config.endpoint());
        McpJsonMapper jsonMapper = new JacksonMcpJsonMapperSupplier().get();
        HttpClientStreamableHttpTransport.Builder transportBuilder =
                HttpClientStreamableHttpTransport.builder(config.baseUrl())
                        .endpoint(config.endpoint())
                        .connectTimeout(config.connectTimeout())
                        .jsonMapper(jsonMapper);
        if (config.bearerToken() != null && !config.bearerToken().isBlank()) {
            transportBuilder.requestBuilder(HttpRequest.newBuilder()
                    .header("Authorization", "Bearer " + config.bearerToken()));
        }
        HttpClientStreamableHttpTransport transport = transportBuilder.build();
        McpSyncClient client = McpClient.sync(transport)
                .requestTimeout(config.requestTimeout())
                .initializationTimeout(config.initializationTimeout())
                .build();
        try {
            client.initialize();
            ToolCallback[] callbacks = new SyncMcpToolCallbackProvider(client).getToolCallbacks();
            Map<String, ToolCallback> callbackMap = new java.util.LinkedHashMap<>();
            for (ToolCallback callback : callbacks) {
                callbackMap.put(callback.getToolDefinition().name(), callback);
            }
            return new PlaywrightMcpSession(client, Map.copyOf(callbackMap));
        } catch (RuntimeException e) {
            client.close();
            throw e;
        }
    }

    public List<String> toolNames() {
        return List.copyOf(toolCallbacks.keySet());
    }

    public McpReply callTool(String name, Map<String, Object> arguments) {
        if (closed.get()) {
            throw new IllegalStateException("MCP 会话已关闭");
        }
        McpSchema.CallToolResult result = client.callTool(
                new McpSchema.CallToolRequest(name, arguments == null ? Map.of() : arguments));
        return McpReply.from(result);
    }

    /** 供前端直播预览调用（不进模型上下文）：返回当前页 JPEG base64，失败返回 null。 */
    public String takeJpegScreenshotBase64() {
        if (closed.get() || !client.isInitialized()) return null;
        try {
            McpSchema.CallToolResult result = client.callTool(new McpSchema.CallToolRequest(
                    "browser_take_screenshot", Map.of("type", "jpeg", "scale", "css")));
            if (result != null && !Boolean.TRUE.equals(result.isError()) && result.content() != null) {
                for (McpSchema.Content content : result.content()) {
                    if (content instanceof McpSchema.ImageContent img && img.data() != null) return img.data();
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    public void closeBrowserQuietly() {
        if (client.isInitialized()) {
            try {
                client.callTool(new McpSchema.CallToolRequest("browser_close", Map.of()));
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            closeBrowserQuietly();
            try {
                client.close();
            } catch (Exception ignored) {
            }
        }
    }

    public record Config(String baseUrl, String endpoint, Duration connectTimeout,
                         Duration requestTimeout, Duration initializationTimeout,
                         String bearerToken) {
        public Config {
            if (baseUrl == null || baseUrl.isBlank()) {
                throw new IllegalArgumentException("MCP baseUrl 不能为空");
            }
            baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
            if (endpoint == null || endpoint.isBlank()) {
                endpoint = "/mcp";
            }
            if (connectTimeout == null) {
                connectTimeout = Duration.ofSeconds(10);
            }
            if (requestTimeout == null) {
                requestTimeout = Duration.ofSeconds(60);
            }
            if (initializationTimeout == null) {
                initializationTimeout = Duration.ofSeconds(45);
            }
        }

        public static Config of(String baseUrl) {
            return new Config(baseUrl, "/mcp", null, null, null, null);
        }
    }

    public record McpReply(boolean error, String text, int nonTextContentCount) {
        static McpReply from(McpSchema.CallToolResult result) {
            List<String> texts = new ArrayList<>();
            int nonText = 0;
            if (result.content() != null) {
                for (McpSchema.Content content : result.content()) {
                    if (content instanceof McpSchema.TextContent textContent) {
                        texts.add(textContent.text());
                    } else {
                        nonText++;
                    }
                }
            }
            return new McpReply(Boolean.TRUE.equals(result.isError()),
                    String.join("\n", texts), nonText);
        }
    }
}
