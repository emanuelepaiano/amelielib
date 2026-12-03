package com.emanuelepaiano.amelielib.config;

import com.emanuelepaiano.amelielib.model.Role;
import com.emanuelepaiano.amelielib.service.AuthService;
import com.emanuelepaiano.amelielib.service.AuthService.AuthenticatedUser;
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
 * FE9: protegge ogni endpoint `/api/**` (tranne `POST /api/auth/login` e
 * `GET /api/brand`, AM14 — identità dell'app mostrata anche in login)
 * richiedendo l'header `Authorization: Bearer <token>`.
 * Token assente/non valido → 401 con il body JSON standard
 * `{timestamp, status, error, message}`.
 * AM2: l'utente autenticato è esposto alla request (attributo
 * {@link #CURRENT_USER_ATTR}) e gli endpoint {@code /api/admin/**} (e
 * {@code /api/notifications/**}, NS2) sono riservati al ruolo ADMIN — gli
 * altri ruoli ricevono 403 con lo stesso body JSON standard.
 * `app.auth.enabled=false` disabilita il filtro (usato dalla suite di test
 * ermetica, che non copre l'autenticazione).
 */
@Component
public class AuthFilter extends OncePerRequestFilter {

    /** Attributo request con l'utente autenticato ({@link AuthenticatedUser}). */
    public static final String CURRENT_USER_ATTR = "authenticatedUser";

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
        // Pubblici: il login e l'identità dell'app (AM14: la schermata di
        // login mostra nome/slogan/logo prima dell'autenticazione).
        return path.equals("/api/auth/login") || path.equals("/api/brand");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String token = tokenFrom(request.getHeader("Authorization"));
        AuthenticatedUser user = authService.validate(token).orElse(null);
        if (user == null) {
            writeError(response, HttpServletResponse.SC_UNAUTHORIZED, "Unauthorized",
                    "Non autenticato: token assente o non valido");
            return;
        }
        // AM2: espone l'utente autenticato ai controller (es. guard degli
        // endpoint /api/admin/** e cambio password propria).
        request.setAttribute(CURRENT_USER_ATTR, user);
        if (requiresAdmin(request.getRequestURI()) && user.role() != Role.ADMIN) {
            writeError(response, HttpServletResponse.SC_FORBIDDEN, "Forbidden",
                    "Ruolo insufficiente: richiede Administrator");
            return;
        }
        chain.doFilter(request, response);
    }

    /**
     * Solo i ruoli diversi da ADMIN sono bloccati su /api/admin/** e
     * /api/notifications/** (NS2: le notifiche email sono un'operazione
     * da amministratore).
     */
    private static boolean requiresAdmin(String path) {
        return path.startsWith("/api/admin/") || path.startsWith("/api/notifications/");
    }

    private void writeError(HttpServletResponse response, int status, String error,
                            String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        ErrorBody body = new ErrorBody(LocalDateTime.now(), status, error, message);
        response.getWriter().write(objectMapper.writeValueAsString(body));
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
