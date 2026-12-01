package com.emanuelepaiano.amelielib.dto;

import java.util.List;

/**
 * NS2 (TNS2.3): risultato di {@code POST /api/notifications/send} —
 * esito per iscritto e totali.
 */
public record SendNotificationResponse(int sent, int failed, int skipped, List<SendDetail> details) {

    /** Esito dell'invio per iscritto. */
    public record SendDetail(Long memberId, String email, SendStatus status, String error) {
    }

    /** Esito dell'invio per iscritto. */
    public enum SendStatus {
        SENT,
        FAILED,
        NO_EMAIL
    }
}
