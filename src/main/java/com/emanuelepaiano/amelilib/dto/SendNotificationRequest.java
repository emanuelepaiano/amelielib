package com.emanuelepaiano.amelielib.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * NS2 (TNS2.3): body di {@code POST /api/notifications/send}.
 * `templateId` seleziona il template da renderizzare; `recipients` seleziona
 * i destinatari (`OVERDUE`: tutti gli iscritti con almeno un prestito
 * PENDING scaduto, `MEMBERS`: la lista esplicita di id). `subject`/`body`
 * sono override opzionali del subject/body del template (restano
 * renderizzati con i `{{placeholder}}` per iscritto).
 */
public record SendNotificationRequest(
        @NotBlank String templateId,
        @NotNull @Valid Recipients recipients,
        String subject,
        String body) {

    /** Selezione dei destinatari: OVERDUE (prestiti scaduti) o MEMBERS (lista esplicita). */
    public record Recipients(
            @NotNull RecipientKind kind,
            List<Long> memberIds) {
    }

    /** Tipo di selezione dei destinatari. */
    public enum RecipientKind {
        OVERDUE,
        MEMBERS
    }
}
