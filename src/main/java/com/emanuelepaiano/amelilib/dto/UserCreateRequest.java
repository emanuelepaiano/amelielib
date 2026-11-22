package com.emanuelepaiano.amelielib.dto;

import com.emanuelepaiano.amelielib.model.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * AM2 (TAM2.4): creazione di un utente (solo Administrator).
 * La password è conservata solo come hash con salt (mai in chiaro).
 */
public record UserCreateRequest(
        @NotBlank(message = "username è obbligatorio") String username,
        @NotBlank(message = "password è obbligatoria") String password,
        @NotNull(message = "role è obbligatorio") Role role) {
}
