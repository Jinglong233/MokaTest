package com.mokatest.platform.demos.qa.ai.config;

import io.modelcontextprotocol.common.McpTransportContext;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.function.ServerRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AgentMcpConfigurationTest {

    @Test
    void extractsAuthorizationAndProjectHeaders() {
        ServerRequest request = mock(ServerRequest.class);
        ServerRequest.Headers headers = mock(ServerRequest.Headers.class);
        when(request.headers()).thenReturn(headers);
        when(headers.header("authorization")).thenReturn(List.of("token-1"));
        when(headers.header("x-project-id")).thenReturn(List.of("12"));
        when(headers.header("x-team-id")).thenReturn(List.of());

        McpTransportContext context = AgentMcpConfiguration.extractTransportContext(request);

        assertThat(context.get("authorization")).isEqualTo("token-1");
        assertThat(context.get("x-project-id")).isEqualTo("12");
        assertThat(context.get("x-team-id")).isNull();
    }
}
