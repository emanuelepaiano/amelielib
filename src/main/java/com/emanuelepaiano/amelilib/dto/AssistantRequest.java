package com.emanuelepaiano.amelielib.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * AG3 (TAG3.1): richiesta chat all'assistente in-app.
 * {@code conversationId} opzionale: se assente viene creata una nuova
 * conversazione (l'id è restituito nella risposta per continuarla).
 */
public record AssistantRequest(
        @NotBlank
        String message,
        String conversationId) {
}
