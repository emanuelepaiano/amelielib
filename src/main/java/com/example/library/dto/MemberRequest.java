package com.example.library.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import java.time.LocalDate;

/**
 * Corpo di richiesta per creare o aggiornare un iscritto.
 * registrationDate e active sono opzionali: in assenza il service applica i
 * default (registrazione di oggi, iscritto attivo). I campi extra nel body
 * sono ignorati per compatibilità. Le date sono ISO-8601 (yyyy-MM-dd).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record MemberRequest(
        @NotBlank String firstName,
        @NotBlank String lastName,
        @NotBlank @Email String email,
        String phone,
        LocalDate registrationDate,
        Boolean active) {
}
