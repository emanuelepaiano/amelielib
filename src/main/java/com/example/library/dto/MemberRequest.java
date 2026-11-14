package com.example.library.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.LocalDate;

/**
 * Corpo di richiesta per creare un iscritto.
 * registrationDate e active sono opzionali: in assenza il service applica i
 * default (registrazione di oggi, iscritto attivo). I campi extra nel body
 * sono ignorati per compatibilità.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record MemberRequest(
        String firstName,
        String lastName,
        String email,
        String phone,
        LocalDate registrationDate,
        Boolean active) {
}
