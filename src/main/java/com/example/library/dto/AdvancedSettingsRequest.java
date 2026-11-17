package com.example.library.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * AM4 (TAM4.3): richiesta di aggiornamento delle impostazioni avanzate.
 * `loanDays` = durata predefinita del prestito in giorni (≥ 1): si applica
 * ai nuovi check-out senza `dueDate` esplicita.
 */
public record AdvancedSettingsRequest(
        @NotNull @Min(1)
        Integer loanDays) {
}
