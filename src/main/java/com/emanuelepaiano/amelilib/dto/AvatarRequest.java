package com.emanuelepaiano.amelielib.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * AV1: body di {@code PUT /api/auth/avatar}.
 * {@code avatar} è un data URL base64 ({@code data:image/png|jpeg|webp|gif;base64,...}),
 * massimo 256 KB dopo il decoding.
 */
public record AvatarRequest(
        @NotBlank(message = "avatar è obbligatoria") String avatar
) {
}
