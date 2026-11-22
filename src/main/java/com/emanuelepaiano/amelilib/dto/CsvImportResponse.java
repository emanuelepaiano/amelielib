package com.emanuelepaiano.amelielib.dto;

/**
 * AM10 (TAM10.1): risultato di un import CSV — numero di righe importate.
 * L'import è atomico: o tutte le righe vengono importate o nessuna
 * (una riga invalida → 400 con il dettaglio per riga).
 */
public record CsvImportResponse(int imported) {
}
