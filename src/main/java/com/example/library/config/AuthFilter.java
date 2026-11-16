package com.example.library.config;

import com.example.library.service.AuthService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;

/**
 * FE9: protegge ogni endpoint `/api/**` (tranne `POST /api/auth/login`)
 * richiedendo l'header `Authorization: Bearer <token>`.
 * Token assente/non valido → 401 con il body JSON standard
 * `{timestamp, status, error, message}`.
 * `app.auth.enabled=false` disabilita il filtro (usato dalla suite di test
 * ermetica, che non copre l'autenticazione).
 */
@Component
public class AuthFilter extends OncePerRequestFilter {

    private final AuthService authService;
    private final ObjectMapper objectMapper;
    private final boolean enabled;

    public AuthFilter(AuthService authService,
                      ObjectMapper objectMapper,
                      @Value("${app.auth.enabled:true}") boolean enabled) {
        this.authService = authService;
        this.objectMapper = objectMapper;
        this.enabled = enabled;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!enabled) {
            return true;
        }
        String path = request.getRequestURI();
        if (!path.startsWith("/api/")) {
            return true;
        }
        // Il login è l'unico endpoint di auth pubblico.
        return path.equals("/api/auth/login");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String token = tokenFrom(request.getHeader("Authorization"));
        if (authService.validate(token).isEmpty()) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");
            ErrorBody body = new ErrorBody(LocalDateTime.now(), 401,
                    "Unauthorized", "Non autenticato: token assente o non valido");
            response.getWriter().write(objectMapper.writeValueAsString(body));
            return;
        }
        chain.doFilter(request, response);
    }

    /** Estrae il token dall'header `Authorization` (formato `Bearer <token>`). */
    public static String tokenFrom(String authorization) {
        if (authorization == null) {
            return null;
        }
        String prefix = "Bearer ";
        if (!authorization.regionMatches(true, 0, prefix, 0, prefix.length())) {
            return null;
        }
        String token = authorization.substring(prefix.length()).trim();
        return token.isEmpty() ? null : token;
    }

    private record ErrorBody(LocalDateTime timestamp, int status, String error, String message) {}
}
