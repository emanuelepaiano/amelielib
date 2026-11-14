package com.example.library.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.LocalDate;

/**
 * Corpo di richiesta per creare un prestito (check-out).
 * I campi extra eventualmente presenti nel body (es. id, status, returnDate)
 * sono ignorati per compatibilità con i vecchi clienti.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record LoanRequest(
        Long bookId,
        String bookTitle,
        String memberName,
        LocalDate checkoutDate,
        LocalDate dueDate) {
}
