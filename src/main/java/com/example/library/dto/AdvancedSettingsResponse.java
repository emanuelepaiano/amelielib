package com.example.library.dto;

/** AM4 (TAM4.3): impostazioni avanzate correnti. AM12 (TAM12.1): + `csvDelimiter` (default `,`). */
public record AdvancedSettingsResponse(
        Integer loanDays,
        String csvDelimiter) {
}
