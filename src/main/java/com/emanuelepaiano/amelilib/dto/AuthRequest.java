package com.emanuelepaiano.amelielib.dto;

import jakarta.validation.constraints.NotBlank;

public record AuthRequest(
        @NotBlank(message = "username è obbligatorio") String username,
        @NotBlank(message = "password è obbligatoria") String password) {
}
