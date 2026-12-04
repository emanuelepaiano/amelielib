package com.emanuelepaiano.amelielib.dto;

/**
 * AM15: rappresentazione di un tag restituita dagli endpoint.
 * {@code name} = nome normalizzato (minuscolo); {@code bookCount} =
 * numero di libri che hanno il tag (arricchimento).
 */
public record TagResponse(
        Long id,
        String name,
        long bookCount) {
}
