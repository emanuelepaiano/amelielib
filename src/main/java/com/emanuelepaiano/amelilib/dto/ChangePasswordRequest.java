package com.emanuelepaiano.amelielib.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * AM2 (TAM2.3): cambio password propria — la vecchia password da verificare
 * e la nuova password impostare.
 */
public record ChangePasswordRequest(
        @NotBlank(message = "oldPassword è obbligatoria") String oldPassword,
        @NotBlank(message = "newPassword è obbligatoria") String newPassword) {
}
