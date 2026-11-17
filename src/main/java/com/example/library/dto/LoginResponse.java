package com.example.library.dto;

import com.example.library.model.Role;

import java.time.LocalDateTime;

/**
 * FE9: risposta del login. Il `token` va inviato negli endpoint protetti
 * nell'header `Authorization: Bearer <token>`.
 * AM2: `role` è l'enum {@link Role} (serializzata per nome, JSON invariato).
 */
public record LoginResponse(String token, String username, Role role, LocalDateTime expiresAt) {
}
