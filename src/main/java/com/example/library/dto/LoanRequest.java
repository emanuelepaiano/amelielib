package com.example.library.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/**
 * Corpo di richiesta per creare un prestito (check-out).
 * I campi extra eventualmente presenti nel body (es. id, status, returnDate)
 * sono ignorati per compatibilità con i vecchi clienti.
 * Le date sono ISO-8601 (yyyy-MM-dd), deseralizzate in {@link LocalDate}.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record LoanRequest(
        @NotNull Long bookId,
        String bookTitle,
        String memberName,
        LocalDate checkoutDate,
        LocalDate dueDate) {
}
