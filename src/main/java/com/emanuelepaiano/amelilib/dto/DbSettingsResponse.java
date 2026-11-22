package com.emanuelepaiano.amelielib.dto;

/**
 * AM3 (TAM3.3): configurazione database corrente (solo Administrator).
 * La password è sempre mascherata ("••••••") o null se non configurata.
 */
public record DbSettingsResponse(
        String dbType,
        String host,
        Integer port,
        String name,
        String username,
        String password,
        String jdbcUrl) {
}
