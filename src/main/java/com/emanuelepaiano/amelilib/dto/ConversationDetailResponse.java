package com.emanuelepaiano.amelielib.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * AG6 (TAG6.2): conversazione dell'assistente con i messaggi (dettaglio).
 */
public record ConversationDetailResponse(
        String id,
        String title,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        List<ConversationMessageResponse> messages) {
}
