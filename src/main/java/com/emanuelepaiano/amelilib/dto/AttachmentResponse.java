package com.emanuelepaiano.amelielib.dto;

import java.time.LocalDateTime;

/**
 * AG8 (TAG8.1): metadati di un allegato di una conversazione dell'assistente
 * (il file binario non viaggia mai in JSON).
 */
public record AttachmentResponse(
        String id,
        String conversationId,
        String filename,
        String contentType,
        long size,
        LocalDateTime createdAt) {
}
