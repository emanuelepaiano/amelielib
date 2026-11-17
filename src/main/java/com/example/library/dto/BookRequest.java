package com.example.library.dto;

import com.example.library.model.BookStatus;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.time.LocalDate;

/**
 * Corpo di richiesta per creare o aggiornare un libro.
 * I campi extra eventualmente presenti nel body (es. id) sono ignorati
 * per compatibilità con i vecchi clienti che inviavano l'intera entità.
 * Le date sono ISO-8601 (yyyy-MM-dd), deseralizzate in {@link LocalDate}.
 * FE7: {@code copies} opzionale (≥ 1); se assente al create → 1, all'update → invariata.
 * FE8: {@code language} opzionale (es. "Italiano", "English").
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record BookRequest(
        @NotBlank String title,
        @NotBlank String author,
        String isbn,
        LocalDate publishedDate,
        String genre,
        BookStatus status,
        @Min(1) Integer copies,
        String language) {
}
