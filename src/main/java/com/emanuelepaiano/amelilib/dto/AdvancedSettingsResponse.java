package com.emanuelepaiano.amelielib.dto;

/**
 * AM4 (TAM4.3): impostazioni avanzate correnti.
 * AM12 (TAM12.1): + `csvDelimiter` (default `,`).
 * AM13: + `appName` (default `Amelielib`), `appTagline` (default
 * `la libreria di amelie`) e `logo` (data URL PNG o `null`).
 */
public record AdvancedSettingsResponse(
        Integer loanDays,
        String csvDelimiter,
        String appName,
        String appTagline,
        String logo) {
}
