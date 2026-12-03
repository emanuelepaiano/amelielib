package com.emanuelepaiano.amelielib.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * NS2 (TNS2.2): body of {@code POST /api/notifications/preview} — the
 * template to render and the member it is addressed to.
 */
public record PreviewRequest(
        @NotBlank String templateId,
        @NotNull Long memberId) {
}
