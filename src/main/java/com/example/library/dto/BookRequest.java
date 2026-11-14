package com.example.library.dto;

import com.example.library.model.BookStatus;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.LocalDate;

/**
 * Corpo di richiesta per creare o aggiornare un libro.
 * I campi extra eventualmente presenti nel body (es. id) sono ignorati
 * per compatibilità con i vecchi clienti che inviavano l'intera entità.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record BookRequest(
        String title,
        String author,
        String isbn,
        LocalDate publishedDate,
        String genre,
        BookStatus status) {
}
