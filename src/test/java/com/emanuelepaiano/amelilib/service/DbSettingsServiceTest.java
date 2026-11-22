package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.dto.DbSettingsRequest;
import com.emanuelepaiano.amelielib.dto.DbSettingsResponse;
import com.emanuelepaiano.amelielib.exception.BusinessException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * AM3 (TAM3.2/TAM3.3): unit test del servizio impostazioni database —
 * lettura/scrittura del file JSON, derivazione dell'URL JDBC per engine,
 * validazioni (dbType, campi obbligatori per postgres/mysql), maschera
 * della password nelle risposte e current() senza file salvato.
 */
class DbSettingsServiceTest {

    @TempDir
    Path tempDir;

    private MockEnvironment environment;
    private DbSettingsService service;

    @BeforeEach
    void setUp() {
        environment = new MockEnvironment();
        service = new DbSettingsService(new ObjectMapper(), environment,
                tempDir.resolve("amelilib-settings.json").toString());
    }

    // TAM3.2: file assente → load() null
    @Test
    void loadConFileAssente_restituisceNull() {
        assertThat(service.load()).isNull();
    }

    // TAM3.2: round-trip save → load (la password è in chiaro nel file,
    // perché il file è il deposito sicuro della configurazione)
    @Test
    void saveELoad_roundTripPostgres() {
        DbSettingsResponse response = service.save(new DbSettingsRequest(
                "postgres", "db.lab", 5433, "lib", "u1", "pw1", null));

        assertThat(response.jdbcUrl()).isEqualTo("jdbc:postgresql://db.lab:5433/lib");
        assertThat(response.password()).isEqualTo("••••••");

        DbSettingsService.DbSettings loaded = service.load();
        assertThat(loaded).isNotNull();
        assertThat(loaded.dbType()).isEqualTo("postgres");
        assertThat(loaded.host()).isEqualTo("db.lab");
        assertThat(loaded.port()).isEqualTo(5433);
        assertThat(loaded.name()).isEqualTo("lib");
        assertThat(loaded.username()).isEqualTo("u1");
        assertThat(loaded.password()).isEqualTo("pw1");
        assertThat(loaded.jdbcUrl()).isEqualTo("jdbc:postgresql://db.lab:5433/lib");
    }

    // TAM3.2: jdbcUrl esplicito prevale sulla derivazione host/port/name
    @Test
    void saveConJdbcUrlEsplicito_usaQuello() {
        DbSettingsResponse response = service.save(new DbSettingsRequest(
                "mysql", "h", 3307, "d", "u", "p", "jdbc:mysql://altro:3306/d"));
        assertThat(response.jdbcUrl()).isEqualTo("jdbc:mysql://altro:3306/d");
    }

    // TAM3.2: defaults per engine
    @Test
    void saveH2_derivaUrlDiDefault() {
        DbSettingsResponse response = service.save(new DbSettingsRequest("h2", null, null, null, null, null, null));
        assertThat(response.dbType()).isEqualTo("h2");
        assertThat(response.jdbcUrl()).isEqualTo("jdbc:h2:file:./data/librarydb");
        // i campi server sono scartati per i database file-based
        assertThat(response.host()).isNull();
        assertThat(response.username()).isNull();
        assertThat(response.password()).isNull();
    }

    @Test
    void saveSqliteDerivaUrlDiDefault() {
        DbSettingsResponse response = service.save(new DbSettingsRequest("sqlite", null, null, null, null, null, null));
        assertThat(response.jdbcUrl()).isEqualTo("jdbc:sqlite:./data/amelilib.sqlite");
    }

    @Test
    void saveMysqlDerivaPortaDiDefault() {
        DbSettingsResponse response = service.save(new DbSettingsRequest("mysql", null, null, "db", "u", "p", null));
        assertThat(response.jdbcUrl()).isEqualTo("jdbc:mysql://localhost:3306/db");
    }

    @Test
    void savePostgresDerivaHostEPortaDiDefault() {
        DbSettingsResponse response = service.save(new DbSettingsRequest("postgres", null, null, "db", "u", "p", null));
        assertThat(response.jdbcUrl()).isEqualTo("jdbc:postgresql://localhost:5432/db");
    }

    // TAM3.3: dbType non valido → 400 (BusinessException)
    @Test
    void saveConDbTypeNonValido_400() {
        assertThatThrownBy(() -> service.save(new DbSettingsRequest("oracle", null, null, null, null, null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessage("dbType non valido (attesi: h2, sqlite, postgres, mysql)");
    }

    // TAM3.3: postgres senza username/password/name → 400
    @Test
    void savePostgresConCampiMancanti_400() {
        assertThatThrownBy(() -> service.save(new DbSettingsRequest("postgres", null, null, "db", null, null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessage("username è obbligatorio per postgres/mysql");
        assertThatThrownBy(() -> service.save(new DbSettingsRequest("postgres", null, null, "db", "u", null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessage("password è obbligatoria per postgres/mysql");
        assertThatThrownBy(() -> service.save(new DbSettingsRequest("postgres", null, null, null, "u", "p", null)))
                .isInstanceOf(BusinessException.class)
                .hasMessage("name (nome database) è obbligatorio per postgres/mysql");
    }

    // AM4 (TAM4.3): la risposta GET maschera la password; se il form non ne
    // fornisce una nuova al save si mantiene quella già salvata nel file
    @Test
    void savePostgresConPasswordOmissa_mantieneQuellaGiàSalvata() {
        service.save(new DbSettingsRequest("postgres", "db1", 5432, "lib", "u1", "pw1", null));
        DbSettingsResponse response = service.save(new DbSettingsRequest("postgres", "db2", 5432, "lib", "u2", null, null));

        assertThat(response.jdbcUrl()).isEqualTo("jdbc:postgresql://db2:5432/lib");
        assertThat(response.password()).isEqualTo("••••••");
        DbSettingsService.DbSettings loaded = service.load();
        assertThat(loaded.username()).isEqualTo("u2");
        assertThat(loaded.password()).isEqualTo("pw1");
    }

    // TAM3.3: current() senza file → valori da profilo/env attivo, password mascherata
    @Test
    void currentSenzaFileSalvato_usaAmbiente() {
        environment.setActiveProfiles("postgres");
        environment.setProperty("spring.datasource.url", "jdbc:postgresql://db:5432/lib");
        environment.setProperty("spring.datasource.username", "u1");
        environment.setProperty("spring.datasource.password", "pw1");

        DbSettingsResponse response = service.current();

        assertThat(response.dbType()).isEqualTo("postgres");
        assertThat(response.jdbcUrl()).isEqualTo("jdbc:postgresql://db:5432/lib");
        assertThat(response.username()).isEqualTo("u1");
        assertThat(response.password()).isEqualTo("••••••");
    }

    // TAM3.3: current() senza file né profili attivi → default h2
    @Test
    void currentSenzaFileNéProfili_attivoH2DiDefault() {
        environment.setProperty("spring.datasource.url", "jdbc:h2:mem:librarydb");

        DbSettingsResponse response = service.current();

        assertThat(response.dbType()).isEqualTo("h2");
        assertThat(response.jdbcUrl()).isEqualTo("jdbc:h2:mem:librarydb");
        assertThat(response.password()).isNull();
    }

    // TAM3.3: current() con file salvato → il file prevale sull'ambiente
    @Test
    void currentConFileSalvato_ilFilePrevale() {
        service.save(new DbSettingsRequest("sqlite", null, null, null, null, null, null));

        DbSettingsResponse response = service.current();

        assertThat(response.dbType()).isEqualTo("sqlite");
        assertThat(response.jdbcUrl()).isEqualTo("jdbc:sqlite:./data/amelilib.sqlite");
    }

    // B-28: file scritto a mano senza jdbcUrl → current() deriva l'URL effettivo
    @Test
    void currentConFileSenzaJdbcUrl_derivaLUrlEffettivo() throws IOException {
        Files.writeString(tempDir.resolve("amelilib-settings.json"), "{\"dbType\":\"sqlite\"}");

        DbSettingsResponse response = service.current();

        assertThat(response.dbType()).isEqualTo("sqlite");
        assertThat(response.jdbcUrl()).isEqualTo("jdbc:sqlite:./data/amelilib.sqlite");
    }
}
