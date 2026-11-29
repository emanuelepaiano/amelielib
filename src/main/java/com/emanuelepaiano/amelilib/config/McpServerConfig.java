package com.emanuelepaiano.amelielib.config;

import com.emanuelepaiano.amelielib.mcp.LibraryMcpTools;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.transport.HttpServletStreamableServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * AG1: MCP (Model Context Protocol) server core.
 * Exposes the library business tools (books, members, loans) to AI agents
 * over the Streamable HTTP transport at {@code POST /mcp} (GET opens the
 * SSE stream, DELETE terminates the session).
 * Access control (404 when the agent module is disabled, Bearer token when
 * enabled) is enforced by {@link McpAccessFilter}.
 */
@Configuration
public class McpServerConfig {

    /** MCP endpoint path (Streamable HTTP). */
    public static final String MCP_ENDPOINT = "/mcp";

    @Bean
    public HttpServletStreamableServerTransportProvider mcpTransport() {
        return HttpServletStreamableServerTransportProvider.builder()
                .mcpEndpoint(MCP_ENDPOINT)
                .build();
    }

    @Bean
    public McpSyncServer mcpServer(HttpServletStreamableServerTransportProvider transport,
                                   LibraryMcpTools tools) {
        return McpServer.sync(transport)
                .serverInfo("amelilib", "2.2.0")
                .capabilities(McpSchema.ServerCapabilities.builder()
                        .tools(true)
                        .build())
                .tools(tools.specifications().toArray(new McpServerFeatures.SyncToolSpecification[0]))
                .build();
    }

    @Bean
    public ServletRegistrationBean<HttpServletStreamableServerTransportProvider> mcpServlet(
            HttpServletStreamableServerTransportProvider transport) {
        return new ServletRegistrationBean<>(transport, MCP_ENDPOINT);
    }
}
