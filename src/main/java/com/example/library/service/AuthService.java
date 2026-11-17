package com.example.library.service;

import com.example.library.exception.UnauthorizedException;
import com.example.library.model.Role;
import com.example.library.model.User;
import com.example.library.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * FE9: autenticazione minima in-house (senza Spring Security).
 * Login → token UUID in memoria con TTL; logout → invalidazione del token.
 * I token vivono in memoria: a ogni restart dell'app la sessione va rifatta
 * (documentato nel README).
 */
@Service
public class AuthService {

    /** Durata di vita del token (12 ore). */
    public static final Duration TOKEN_TTL = Duration.ofHours(12);

    private final UserRepository userRepository;
    private final Map<String, TokenRecord> tokens = new ConcurrentHashMap<>();

    public AuthService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public record AuthenticatedUser(String username, Role role) {}

    public record LoginResult(String token, String username, Role role, LocalDateTime expiresAt) {}

    /**
     * Verifica le credenziali e emette un token.
     * Utente inesistente o password errata → 401 "Credenziali non valide".
     */
    public LoginResult login(String username, String password) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UnauthorizedException("Credenziali non valide"));
        if (!PasswordHasher.matches(password, user.getSalt(), user.getPasswordHash())) {
            throw new UnauthorizedException("Credenziali non valide");
        }
        // AM2 (TAM2.4): un utente disattivato non può più autenticarsi
        if (!user.isActive()) {
            throw new UnauthorizedException("Utente disattivato");
        }
        evictExpired();
        Instant now = Instant.now();
        Instant expiry = now.plus(TOKEN_TTL);
        String token = UUID.randomUUID().toString();
        tokens.put(token, new TokenRecord(user.getUsername(), user.getRole(), expiry));
        return new LoginResult(token, user.getUsername(), user.getRole(),
                expiry.atZone(ZoneId.systemDefault()).toLocalDateTime());
    }

    /** Invalida il token (204 sia che esista sia che sia già scaduto: l'effetto è identico). */
    public void logout(String token) {
        if (token != null) {
            tokens.remove(token);
        }
    }

    /**
     * AM2 (TAM2.3): cambia la password dell'utente del token.
     * Token non valido → 401; vecchia password errata → 401.
     * Invalida tutti gli altri token dell'utente (il corrente resta valido).
     */
    public void changePassword(String token, String oldPassword, String newPassword) {
        AuthenticatedUser session = validate(token)
                .orElseThrow(() -> new UnauthorizedException("Non autenticato: token assente o non valido"));
        User user = userRepository.findByUsername(session.username())
                .orElseThrow(() -> new UnauthorizedException("Non autenticato"));
        if (!PasswordHasher.matches(oldPassword, user.getSalt(), user.getPasswordHash())) {
            throw new UnauthorizedException("Password attuale non corretta");
        }
        String salt = PasswordHasher.randomSalt();
        user.setSalt(salt);
        user.setPasswordHash(PasswordHasher.hash(newPassword, salt));
        userRepository.save(user);
        invalidateTokensForUser(session.username(), token);
    }

    /**
     * AM2: invalida tutti i token in memoria dell'utente (cambio ruolo,
     * disattivazione, reset password o delezione). Con {@code keepToken} il
     * token indicato resta valido (cambio password propria, TAM2.3).
     */
    public void invalidateTokensForUser(String username, String keepToken) {
        tokens.entrySet().removeIf(e ->
                !e.getKey().equals(keepToken) && e.getValue().username().equals(username));
    }

    /** Restituisce l'utente del token se valido e non scaduto, altrimenti vuoto. */
    public Optional<AuthenticatedUser> validate(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        TokenRecord record = tokens.get(token);
        if (record == null) {
            return Optional.empty();
        }
        if (Instant.now().isAfter(record.expiresAt())) {
            tokens.remove(token);
            return Optional.empty();
        }
        return Optional.of(new AuthenticatedUser(record.username(), record.role()));
    }

    private void evictExpired() {
        Instant now = Instant.now();
        tokens.entrySet().removeIf(e -> now.isAfter(e.getValue().expiresAt()));
    }

    private record TokenRecord(String username, Role role, Instant expiresAt) {}
}
