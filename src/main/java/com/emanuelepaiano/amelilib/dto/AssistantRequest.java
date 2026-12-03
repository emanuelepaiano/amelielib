package com.emanuelepaiano.amelielib.dto;

import jakarta.validation.constraints.NotBlank;

import java.util.List;

/**
 * AG3 (TAG3.1): richiesta chat all'assistente in-app.
 * {@code conversationId} opzionale: se assente viene creata una nuova
 * conversazione (l'id è restituito nella risposta per continuarla).
 * AG8 (TAG8.2): {@code attachmentIds} opzionale — id degli allegati
 * (caricati via {@code POST /api/assistant/conversations/{id}/attachments})
 * da allegare a questo turno: le immagini vanno al provider come
 * {@code image_url} (vision), i documenti come testo estratto.
 */
public record AssistantRequest(
        @NotBlank
        String message,
        String conversationId,
        List<String> attachmentIds) {

    /** Compatibilità con le richieste senza allegati (AG3/AG6/ST1). */
    public AssistantRequest(String message, String conversationId) {
        this(message, conversationId, null);
    }
}
