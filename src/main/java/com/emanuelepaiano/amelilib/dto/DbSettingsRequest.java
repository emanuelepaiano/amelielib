package com.emanuelepaiano.amelielib.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * AM3 (TAM3.3): salvataggio della configurazione database (solo
 * Administrator). {@code dbType}: h2, sqlite, postgres, mysql.
 * postgres/mysql richiedono {@code name}, {@code username}, {@code password}
 * (o un {@code jdbcUrl} esplicito); h2/sqlite ignorano i campi server.
 * Il nuovo engine è attivo dopo il restart dell'app.
 */
public record DbSettingsRequest(
        @NotBlank(message = "dbType è obbligatorio") String dbType,
        String host,
        Integer port,
        String name,
        String username,
        String password,
        String jdbcUrl) {
}
