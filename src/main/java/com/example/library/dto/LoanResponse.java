package com.example.library.dto;

import com.example.library.model.LoanStatus;
import java.time.LocalDate;

/**
 * Rappresentazione di un prestito restituita dagli endpoint.
 */
public record LoanResponse(
        Long id,
        Long bookId,
        String bookTitle,
        String memberName,
        LocalDate checkoutDate,
        LocalDate dueDate,
        LocalDate returnDate,
        LoanStatus status) {
}
