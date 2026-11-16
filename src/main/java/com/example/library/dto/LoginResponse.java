package com.example.library.dto;

import java.time.LocalDateTime;

/**
 * FE9: risposta del login. Il `token` va inviato negli endpoint protetti
 * nell'header `Authorization: Bearer <token>`.
 */
public record LoginResponse(String token, String username, String role, LocalDateTime expiresAt) {
}
