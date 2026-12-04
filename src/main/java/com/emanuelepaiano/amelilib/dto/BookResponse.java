package com.emanuelepaiano.amelielib.dto;

import com.emanuelepaiano.amelielib.model.BookStatus;
import java.time.LocalDate;
import java.util.List;

/**
 * Rappresentazione di un libro restituita dagli endpoint.
 * FE7: {@code copies} = totale copie (default 1); {@code availableCopies} = copie
 * disponibili al momento (derivate: copie − prestiti PENDING).
 * FE8: {@code language} = lingua del libro (es. "Italiano", "English"), opzionale.
 * AM6: {@code description} = descrizione del libro (riassunto/recensione), opzionale.
 * AM7: {@code locationId} = posizione del libro (null se assente);
 * {@code locationName} = display composto "Corridoio A · Scaffale 3" (null se assente).
 * AM15: {@code tags} = nomi dei tag del libro (lista ordinata, vuota se assente).
 */
public record BookResponse(
        Long id,
        String title,
        String author,
        String isbn,
        LocalDate publishedDate,
        String genre,
        BookStatus status,
        int copies,
        int availableCopies,
        String language,
        String description,
        Long locationId,
        String locationName,
        List<String> tags) {
}
