package com.emanuelepaiano.amelielib.dto;

/**
 * AM7: rappresentazione di una posizione restituita dagli endpoint.
 * {@code display} = stringa composta "Corridoio A · Scaffale 3"
 * (o solo il nome quando il corridio è assente).
 */
public record LocationResponse(
        Long id,
        String name,
        String corridor,
        String display) {
}
