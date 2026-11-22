package com.emanuelepaiano.amelielib.dto;

import com.emanuelepaiano.amelielib.model.Role;

import java.time.LocalDateTime;

/**
 * AM2 (TAM2.4): risposta per la lista e la lettura utenti.
 * La password non esce mai (nessun hash/salt nella risposta).
 */
public record UserResponse(Long id, String username, Role role, boolean active, LocalDateTime createdAt) {
}
