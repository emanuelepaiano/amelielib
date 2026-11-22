package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.dto.DbSettingsRequest;
import com.emanuelepaiano.amelielib.dto.DbSettingsResponse;
import com.emanuelepaiano.amelielib.exception.BusinessException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

/**
 * AM3 (TAM3.2/TAM3.3): configurazione del database conservata FUORI dal
 * database di business, in un file JSON ({@code data/amelilib-settings.json}
 * per default, path sovrascrivibile con la proprietà
 * {@code amelilib.settings-file}). Il file è letto all'avvio dal
 * {@code DbSettingsEnvironmentPostProcessor} (che sovrascrive i profili
 * Spring ma resta sotto le variabili d'ambiente) e scritto al save
 * ({@link #save(DbSettingsRequest)}). Cambiare engine = nuovo file +
 * restart dell'app (l'EntityManagerFactory si costruisce all'avvio).
 * La password non mai esce in chiaro da un {@link DbSettingsResponse}.
 */
@Service
public class DbSettingsService {

    /** Tipi di database supportati (stessi nomi dei profili Spring). */
    public static final Set<String> DB_TYPES = Set.of("h2", "sqlite", "postgres", "mysql");

    private static final Logger log = LoggerFactory.getLogger(DbSettingsService.class);
    private static final String PASSWORD_MASK = "••••••";

    private final ObjectMapper objectMapper;
    private final Environment environment;
    private final String filePath;

    public DbSettingsService(ObjectMapper objectMapper, Environment environment,
                             @Value("${amelilib.settings-file:data/amelilib-settings.json}") String filePath) {
        this.objectMapper = objectMapper;
        this.environment = environment;
        this.filePath = filePath;
    }

    /**
     * Configurazione attualmente attiva: il file se esiste, altrimenti i
     * valori derivati da profilo attivo/env (stato "di fabbrica").
     */
    public DbSettingsResponse current() {
        DbSettings saved = load();
        if (saved != null) {
            return toResponse(saved);
        }
        String dbType = activeProfile();
        String url = environment.getProperty("spring.datasource.url");
        String username = null;
        String password = null;
        if ("postgres".equals(dbType) || "mysql".equals(dbType)) {
            username = environment.getProperty("spring.datasource.username");
            password = environment.getProperty("spring.datasource.password");
        }
        return new DbSettingsResponse(dbType, null, null, null, username, mask(password), url);
    }

    /**
     * Convalida e salva la configurazione nel file JSON. dbType non valido,
     * oppure campi obbligatori mancanti per postgres/mysql → 400
     * {@link BusinessException}. Il nuovo engine è attivo dopo il restart.
     */
    public DbSettingsResponse save(DbSettingsRequest request) {
        String dbType = request.dbType() == null ? null : request.dbType().trim().toLowerCase();
        if (dbType == null || !DB_TYPES.contains(dbType)) {
            throw new BusinessException("dbType non valido (attesi: h2, sqlite, postgres, mysql)");
        }
        String jdbcUrl = blankToNull(request.jdbcUrl());
        String host = blankToNull(request.host());
        Integer port = request.port();
        String name = blankToNull(request.name());
        String username = blankToNull(request.username());
        String password = blankToNull(request.password());

        if ("postgres".equals(dbType) || "mysql".equals(dbType)) {
            if (name == null) {
                throw new BusinessException("name (nome database) è obbligatorio per postgres/mysql");
            }
            if (username == null) {
                throw new BusinessException("username è obbligatorio per postgres/mysql");
            }
            // AM4 (TAM4.3): la risposta GET maschera la password; se il form non
            // ne fornisce una nuova si mantiene quella già salvata nel file.
            if (password == null) {
                DbSettings saved = load();
                if (saved != null && saved.password() != null && !saved.password().isBlank()) {
                    password = saved.password();
                } else {
                    throw new BusinessException("password è obbligatoria per postgres/mysql");
                }
            }
        } else {
            // h2/sqlite: database file-based, nessuna connessione server
            host = null;
            port = null;
            name = null;
            username = null;
            password = null;
        }

        String url = jdbcUrl != null ? jdbcUrl : buildUrl(dbType, host, port, name);
        DbSettings settings = new DbSettings(dbType, host, port, name, username, password, url);
        write(settings);
        return toResponse(settings);
    }

    /** Legge la configurazione salvata nel file; file assente/corrotto → null. */
    public DbSettings load() {
        Path path = Path.of(filePath);
        if (!Files.isRegularFile(path)) {
            return null;
        }
        try {
            return objectMapper.readValue(path.toFile(), DbSettings.class);
        } catch (IOException e) {
            log.warn("Impossibile leggere {} — configurazione ignorata: {}", filePath, e.getMessage());
            return null;
        }
    }

    /**
     * Configurazione normalizzata: il file salvato da {@link #save} contiene
     * sempre il {@code jdbcUrl} già derivato.
     */
    public record DbSettings(String dbType, String host, Integer port, String name,
                             String username, String password, String jdbcUrl) {
    }

    /** Driver JDBC per tipo di database (usato anche dal post-processor). */
    public static String driverFor(String dbType) {
        return switch (dbType) {
            case "h2" -> "org.h2.Driver";
            case "sqlite" -> "org.sqlite.JDBC";
            case "postgres" -> "org.postgresql.Driver";
            case "mysql" -> "com.mysql.cj.jdbc.Driver";
            default -> throw new BusinessException("dbType non valido (attesi: h2, sqlite, postgres, mysql)");
        };
    }

    /** URL JDBC di default per i database file-based (h2/sqlite). */
    public static String defaultUrl(String dbType) {
        return switch (dbType) {
            case "h2" -> "jdbc:h2:file:./data/librarydb";
            case "sqlite" -> "jdbc:sqlite:./data/amelilib.sqlite";
            default -> throw new BusinessException("URL di default non definito per " + dbType);
        };
    }

    /**
     * Deriva l'URL JDBC dalla configurazione (usato anche dal
     * {@code DbSettingsEnvironmentPostProcessor}): per h2/sqlite sono gli URL
     * di default dei file; per postgres/mysql {@code host:port/name} con
     * default localhost e porta 5432/3306.
     */
    public static String buildUrl(String dbType, String host, Integer port, String name) {
        if ("h2".equals(dbType) || "sqlite".equals(dbType)) {
            return defaultUrl(dbType);
        }
        String h = host != null ? host : "localhost";
        int p = port != null ? port : ("postgres".equals(dbType) ? 5432 : 3306);
        String prefix = "postgres".equals(dbType) ? "jdbc:postgresql" : "jdbc:mysql";
        return prefix + "://" + h + ":" + p + "/" + name;
    }

    private void write(DbSettings settings) {
        Path path = Path.of(filePath);
        try {
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(path.toFile(), settings);
        } catch (IOException e) {
            log.error("Impossibile salvare {}: {}", filePath, e.getMessage());
            throw new BusinessException("Impossibile salvare le impostazioni database");
        }
    }

    private DbSettingsResponse toResponse(DbSettings settings) {
        // B-28: un file scritto a mano può non contenere il jdbcUrl (l'app parte
        // comunque perché il post-processor lo deriva all'avvio): la risposta
        // restituisce l'URL effettivo derivato, non null.
        String url = settings.jdbcUrl();
        if (url == null && DB_TYPES.contains(settings.dbType())) {
            url = buildUrl(settings.dbType(), settings.host(), settings.port(), settings.name());
        }
        return new DbSettingsResponse(settings.dbType(), settings.host(), settings.port(),
                settings.name(), settings.username(), mask(settings.password()), url);
    }

    /** Profilo attivo, con fallback su {@code spring.profiles.default} (default h2). */
    private String activeProfile() {
        String[] active = environment.getActiveProfiles();
        if (active.length > 0) {
            return active[0];
        }
        return environment.getProperty("spring.profiles.default", "h2");
    }

    private static String mask(String password) {
        return password == null ? null : PASSWORD_MASK;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
