package com.emanuelepaiano.amelielib.dto;

import com.emanuelepaiano.amelielib.model.Role;

/**
 * AV1: risposta di {@code GET /api/auth/me} — dati dell'utente autenticato
 * (username, ruolo e avatar opzionale).
 */
public record MeResponse(
        String username,
        Role role,
        String avatar
) {}
