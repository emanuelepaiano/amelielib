package com.emanuelepaiano.amelielib.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/**
 * Corpo di richiesta per creare un prestito (check-out).
 * Il prestito riferisce libro e iscritto per ID: titoli e nomi non sono più
 * inviati (vengono derivati in lettura, vedi T2.1). I campi extra del body
 * (es. id, status, returnDate, bookTitle, memberName) sono ignorati per
 * compatibilità con i vecchi clienti.
 * Date opzionali: senza `checkoutDate` si usa oggi; senza `dueDate` si usa
 * checkout + durata predefinita configurabile (default 14 giorni, AM4).
 * Le date sono ISO-8601 (yyyy-MM-dd).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record LoanRequest(
        @NotNull Long bookId,
        @NotNull Long memberId,
        LocalDate checkoutDate,
        LocalDate dueDate) {
}
