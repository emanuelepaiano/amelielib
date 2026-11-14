package com.example.library.dto;

import java.time.LocalDate;

/**
 * Rappresentazione di un iscritto restituita dagli endpoint.
 */
public record MemberResponse(
        Long id,
        String firstName,
        String lastName,
        String email,
        String phone,
        LocalDate registrationDate,
        boolean active) {
}
