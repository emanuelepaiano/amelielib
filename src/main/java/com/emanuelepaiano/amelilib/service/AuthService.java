package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.dto.MeResponse;
import com.emanuelepaiano.amelielib.exception.BusinessException;
import com.emanuelepaiano.amelielib.exception.UnauthorizedException;
import com.emanuelepaiano.amelielib.model.Role;
import com.emanuelepaiano.amelielib.model.User;
import com.emanuelepaiano.amelielib.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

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

    // AV1: avatar utente — solo data URL base64 di tipi immagine comuni,
    // massimo 256 KB dopo il decoding
    public static final int MAX_AVATAR_BYTES = 256 * 1024;
    private static final Pattern AVATAR_DATA_URL = Pattern.compile(
            "^data:image/(png|jpeg|webp|gif);base64,[A-Za-z0-9+/=]+$");

    private final UserRepository userRepository;
    private final Map<String, TokenRecord> tokens = new ConcurrentHashMap<>();

    public AuthService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    // AG6 (TAG6.1): l'id dell'utente identifica il proprietario delle conversazioni
    public record AuthenticatedUser(Long id, String username, Role role) {}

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
        tokens.put(token, new TokenRecord(user.getId(), user.getUsername(), user.getRole(), expiry));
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
     * AV1: dati dell'utente del token (username, ruolo, avatar).
     * Token non valido → 401.
     */
    public MeResponse me(String token) {
        AuthenticatedUser session = currentSession(token);
        User user = userRepository.findByUsername(session.username())
                .orElseThrow(() -> new UnauthorizedException("Non autenticato"));
        return new MeResponse(user.getUsername(), user.getRole(), user.getAvatar());
    }

    /**
     * AV1: imposta l'avatar dell'utente del token.
     * Data URL non valida o immagine oltre 256 KB → 400.
     */
    public void saveAvatar(String token, String dataUrl) {
        AuthenticatedUser session = currentSession(token);
        User user = userRepository.findByUsername(session.username())
                .orElseThrow(() -> new UnauthorizedException("Non autenticato"));
        if (dataUrl == null || !AVATAR_DATA_URL.matcher(dataUrl).matches()) {
            throw new BusinessException("Avatar non valido: deve essere un'immagine PNG, JPEG, WebP o GIF");
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(dataUrl.substring(dataUrl.indexOf(',') + 1));
        } catch (IllegalArgumentException e) {
            throw new BusinessException("Avatar non valido: dati base64 non validi");
        }
        if (bytes.length == 0 || bytes.length > MAX_AVATAR_BYTES) {
            throw new BusinessException("Avatar non valido: dimensione massima 256 KB");
        }
        user.setAvatar(dataUrl);
        userRepository.save(user);
    }

    /**
     * AV1: rimuove l'avatar dell'utente del token (204 anche se già assente).
     */
    public void removeAvatar(String token) {
        AuthenticatedUser session = currentSession(token);
        User user = userRepository.findByUsername(session.username())
                .orElseThrow(() -> new UnauthorizedException("Non autenticato"));
        user.setAvatar(null);
        userRepository.save(user);
    }

    /** Restituisce l'utente del token o lancia 401 (token assente/non valido). */
    private AuthenticatedUser currentSession(String token) {
        return validate(token)
                .orElseThrow(() -> new UnauthorizedException("Non autenticato: token assente o non valido"));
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

    /**
     * AM11: invalida tutti i token in memoria (reset del database: tutti gli
     * utenti di business vengono eliminati e ricreato solo {@code admin}).
     */
    public void clearTokens() {
        tokens.clear();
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
        return Optional.of(new AuthenticatedUser(record.userId(), record.username(), record.role()));
    }

    private void evictExpired() {
        Instant now = Instant.now();
        tokens.entrySet().removeIf(e -> now.isAfter(e.getValue().expiresAt()));
    }

    private record TokenRecord(Long userId, String username, Role role, Instant expiresAt) {}
}
