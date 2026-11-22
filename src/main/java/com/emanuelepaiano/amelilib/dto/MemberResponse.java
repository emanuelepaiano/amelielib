package com.emanuelepaiano.amelielib.dto;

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
        String street,
        String zipCode,
        String city,
        String province,
        LocalDate registrationDate,
        boolean active) {
}
