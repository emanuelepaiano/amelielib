package com.example.library.dto;

import com.example.library.model.LoanStatus;
import java.time.LocalDate;

/**
 * Rappresentazione di un prestito restituita dagli endpoint.
 * T2.1: `bookTitle` e `memberName` sono derivati in lettura da Book e Member
 * (non più duplicati nel DB). T2.4: `overdue` = true quando il prestito è
 * PENDING e la data di scadenza è precedente a oggi.
 */
public record LoanResponse(
        Long id,
        Long bookId,
        String bookTitle,
        String memberName,
        LocalDate checkoutDate,
        LocalDate dueDate,
        LocalDate returnDate,
        LoanStatus status,
        boolean overdue) {
}
