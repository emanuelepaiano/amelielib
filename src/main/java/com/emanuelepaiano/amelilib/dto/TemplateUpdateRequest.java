package com.emanuelepaiano.amelielib.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * NS2 (TNS2.1): template customization (subject + body; the id is immutable).
 */
public record TemplateUpdateRequest(
        @NotBlank @Size(max = 200) String subject,
        @NotBlank @Size(max = 4000) String body) {
}
