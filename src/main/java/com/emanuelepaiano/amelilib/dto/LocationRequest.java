package com.emanuelepaiano.amelielib.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * AM7: corpo di richiesta per creare o aggiornare una posizione.
 * {@code name} obbligatoria (es. "Scaffale 3"); {@code corridor} opzionale
 * (es. "Corridoio A") — display composto "Corridoio A · Scaffale 3".
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record LocationRequest(
        @NotBlank @Size(max = 100) String name,
        @Size(max = 100) String corridor) {
}
