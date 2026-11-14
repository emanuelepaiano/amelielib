package com.example.library.dto;

import com.example.library.model.BookStatus;
import java.time.LocalDate;

/**
 * Rappresentazione di un libro restituita dagli endpoint.
 */
public record BookResponse(
        Long id,
        String title,
        String author,
        String isbn,
        LocalDate publishedDate,
        String genre,
        BookStatus status) {
}
