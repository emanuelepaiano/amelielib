package com.emanuelepaiano.amelielib.dto;

/**
 * AM5 (TAM5.1): esito dell'import di un backup — numero di entità importate
 * per sezione (200). In caso di errore il body è lo standard 400 con
 * dettaglio per riga (GlobalExceptionHandler).
 */
public record BackupImportResponse(int books, int members, int loans, int users) {
}
