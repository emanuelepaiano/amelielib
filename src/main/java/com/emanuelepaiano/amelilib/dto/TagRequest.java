package com.emanuelepaiano.amelielib.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * AM15: corpo di richiesta per creare o rinominare un tag.
 * {@code name} obbligatoria (max 50 caratteri); il nome è normalizzato
 * in minuscolo lato servizio (univocità case-insensitive).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TagRequest(
        @NotBlank @Size(max = 50) String name) {
}
