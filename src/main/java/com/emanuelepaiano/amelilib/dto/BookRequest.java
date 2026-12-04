package com.emanuelepaiano.amelielib.dto;

import com.emanuelepaiano.amelielib.model.BookStatus;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/**
 * Corpo di richiesta per creare o aggiornare un libro.
 * I campi extra eventualmente presenti nel body (es. id) sono ignorati
 * per compatibilità con i vecchi clienti che inviavano l'intera entità.
 * Le date sono ISO-8601 (yyyy-MM-dd), deseralizzate in {@link LocalDate}.
 * FE7: {@code copies} opzionale (≥ 1); se assente al create → 1, all'update → invariata.
 * FE8: {@code language} opzionale (es. "Italiano", "English").
 * AM6: {@code description} opzionale (riassunto/recensione, max 4000 caratteri).
 * AM7: {@code locationId} opzionale (posizione esistente, altrimenti 400).
 * AM15: {@code tags} = nomi dei tag esistenti (opzionale; 400 se un nome non esiste).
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
        String language,
        @Size(max = 4000) String description,
        Long locationId,
        List<String> tags) {

    // AM15: costruttore di compatibilità per i clienti che non usano i tag
    public BookRequest(String title, String author, String isbn, LocalDate publishedDate,
                       String genre, BookStatus status, Integer copies, String language,
                       String description, Long locationId) {
        this(title, author, isbn, publishedDate, genre, status, copies, language, description, locationId, null);
    }
}
