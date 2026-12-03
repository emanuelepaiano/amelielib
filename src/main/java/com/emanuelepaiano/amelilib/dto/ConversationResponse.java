package com.emanuelepaiano.amelielib.dto;

import java.time.LocalDateTime;

/**
 * AG6 (TAG6.2): riepilogo di una conversazione dell'assistente (elenco).
 */
public record ConversationResponse(
        String id,
        String title,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
