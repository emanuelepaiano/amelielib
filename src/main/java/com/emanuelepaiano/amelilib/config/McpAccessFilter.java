package com.emanuelepaiano.amelielib.config;

import com.emanuelepaiano.amelielib.service.AgentEnabledProvider;
import com.emanuelepaiano.amelielib.service.AuthService;
import com.emanuelepaiano.amelielib.service.AuthService.AuthenticatedUser;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;

/**
 * AG1: access control for the MCP endpoint ({@code /mcp}).
 * When the agent module is disabled ({@code amelilib.agent.enabled=false},
 * the default) the endpoint answers 404 — the MCP servlet is never reached.
 * When enabled, a valid {@code Authorization: Bearer <token>} is required
 * (401 otherwise), mirroring the {@link AuthFilter} contract for
 * {@code /api/**}. The authenticated user is exposed to the request as
 * {@link AuthFilter#CURRENT_USER_ATTR}.
 */
@Component
public class McpAccessFilter extends OncePerRequestFilter {

    private final AuthService authService;
    private final AgentEnabledProvider agentEnabled;
    private final ObjectMapper objectMapper;

    public McpAccessFilter(AuthService authService, AgentEnabledProvider agentEnabled,
                           ObjectMapper objectMapper) {
        this.authService = authService;
        this.agentEnabled = agentEnabled;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !isMcpPath(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        if (!agentEnabled.enabled()) {
            writeError(response, HttpServletResponse.SC_NOT_FOUND, "Not Found",
                    "Endpoint MCP disabilitato");
            return;
        }
        AuthenticatedUser user = authService
                .validate(AuthFilter.tokenFrom(request.getHeader("Authorization")))
                .orElse(null);
        if (user == null) {
            writeError(response, HttpServletResponse.SC_UNAUTHORIZED, "Unauthorized",
                    "Non autenticato: token assente o non valido");
            return;
        }
        request.setAttribute(AuthFilter.CURRENT_USER_ATTR, user);
        chain.doFilter(request, response);
    }

    private static boolean isMcpPath(String path) {
        return path.equals("/mcp") || path.startsWith("/mcp/");
    }

    private void writeError(HttpServletResponse response, int status, String error,
                            String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        ErrorBody body = new ErrorBody(LocalDateTime.now(), status, error, message);
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }

    private record ErrorBody(LocalDateTime timestamp, int status, String error, String message) {}
}
