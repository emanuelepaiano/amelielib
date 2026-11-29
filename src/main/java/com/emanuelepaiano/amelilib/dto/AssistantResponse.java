package com.emanuelepaiano.amelielib.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * AG3 (TAG3.1): risposta dell'assistente — {@code reply} è il testo del
 * modello, {@code actions} l'elenco dei tool eseguiti durante la
 * conversazione, {@code conversationId} identifica la conversazione
 * (da riutilizzare per continuare). I tre campi sono sempre presenti
 * (annotati {@code @NotNull} perché la spec OpenAPI li dichiari required).
 */
public record AssistantResponse(
        @NotNull String reply,
        @NotNull List<String> actions,
        @NotNull String conversationId) {
}
