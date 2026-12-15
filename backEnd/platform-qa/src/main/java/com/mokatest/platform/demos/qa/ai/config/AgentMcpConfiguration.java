package com.mokatest.platform.demos.qa.ai.config;

import io.modelcontextprotocol.common.McpTransportContext;
import org.springframework.ai.mcp.customizer.McpServerCustomizer;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStreamableServerTransportProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.function.ServerRequest;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * MCP 外部调用上下文配置：把请求头里的登录凭证与项目ID带入工具调用上下文。
 */
@Configuration
public class AgentMcpConfiguration {

    @Bean
    public McpServerCustomizer<WebMvcStreamableServerTransportProvider.Builder> agentMcpContextCustomizer() {
        return builder -> builder.contextExtractor(AgentMcpConfiguration::extractTransportContext);
    }

    static McpTransportContext extractTransportContext(ServerRequest request) {
        Map<String, Object> context = new HashMap<>();
        putFirstHeader(context, request, "authorization");
        putFirstHeader(context, request, "x-project-id");
        putFirstHeader(context, request, "x-team-id");
        return McpTransportContext.create(context);
    }

    private static void putFirstHeader(Map<String, Object> context, ServerRequest request, String headerName) {
        List<String> values = request.headers().header(headerName);
        if (values != null && !values.isEmpty() && StringUtils.hasText(values.get(0))) {
            context.put(headerName, values.get(0));
        }
    }
}
