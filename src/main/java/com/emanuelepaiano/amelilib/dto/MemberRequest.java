package com.emanuelepaiano.amelielib.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Corpo di richiesta per creare o aggiornare un iscritto.
 * registrationDate e active sono opzionali: in assenza il service applica i
 * default (registrazione di oggi, iscritto attivo). S48: i campi indirizzo
 * (street/zipCode/city/province) sono opzionali. I campi extra nel body sono
 * ignorati per compatibilità. Le date sono ISO-8601 (yyyy-MM-dd).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record MemberRequest(
        @NotBlank String firstName,
        @NotBlank String lastName,
        @NotBlank @Email String email,
        String phone,
        @Size(max = 200) String street,
        @Size(max = 10) String zipCode,
        @Size(max = 100) String city,
        @Size(max = 10) String province,
        LocalDate registrationDate,
        Boolean active) {
}
