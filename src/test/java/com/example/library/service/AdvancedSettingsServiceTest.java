package com.example.library.service;

import com.example.library.dto.AdvancedSettingsRequest;
import com.example.library.dto.AdvancedSettingsResponse;
import com.example.library.exception.BusinessException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * AM4 (TAM4.3): unit test delle impostazioni avanzate — lettura/scrittura
 * del file JSON, default 14 giorni quando il file è assente/corrotto/incompleto.
 */
class AdvancedSettingsServiceTest {

    @TempDir
    Path tempDir;

    private AdvancedSettingsService service;

    @BeforeEach
    void setUp() {
        service = new AdvancedSettingsService(new ObjectMapper(),
                tempDir.resolve("amelilib-advanced.json").toString());
    }

    // TAM4.3: file assente → durata predefinita 14 giorni
    @Test
    void loanDaysConFileAssente_restituisceIlDefault() {
        assertThat(service.loanDays()).isEqualTo(AdvancedSettingsService.DEFAULT_LOAN_PERIOD_DAYS);
        assertThat(service.load()).isNull();
    }

    // TAM4.3: round-trip save → load
    @Test
    void saveELoad_roundTrip() {
        AdvancedSettingsResponse response = service.save(new AdvancedSettingsRequest(21, null));

        assertThat(response.loanDays()).isEqualTo(21);
        assertThat(service.loanDays()).isEqualTo(21);
        AdvancedSettingsService.AdvancedSettings loaded = service.load();
        assertThat(loaded).isNotNull();
        assertThat(loaded.loanDays()).isEqualTo(21);
    }

    // TAM12.1: file assente → separatore CSV di default (virgola)
    @Test
    void csvDelimiterConFileAssente_restituisceLaVirgola() {
        assertThat(service.csvDelimiter()).isEqualTo(AdvancedSettingsService.DEFAULT_CSV_DELIMITER);
        assertThat(service.current().csvDelimiter()).isEqualTo(",");
    }

    // TAM12.1: round-trip save → load del separatore
    @Test
    void saveCsvDelimiter_roundTrip() {
        AdvancedSettingsResponse response = service.save(new AdvancedSettingsRequest(21, ";"));

        assertThat(response.csvDelimiter()).isEqualTo(";");
        assertThat(service.csvDelimiter()).isEqualTo(";");
        AdvancedSettingsService.AdvancedSettings loaded = service.load();
        assertThat(loaded).isNotNull();
        assertThat(loaded.csvDelimiter()).isEqualTo(";");
    }

    // TAM12.1: csvDelimiter assente nel PUT → mantiene il valore corrente
    @Test
    void saveSenzaCsvDelimiter_mantieneIlPrecedente() {
        service.save(new AdvancedSettingsRequest(21, ";"));
        AdvancedSettingsResponse response = service.save(new AdvancedSettingsRequest(30, null));

        assertThat(response.loanDays()).isEqualTo(30);
        assertThat(response.csvDelimiter()).isEqualTo(";");
    }

    // TAM12.1: separatore non valido → 400 (nessuna scrittura)
    @Test
    void saveCsvDelimiterNonValido_400ENessunaScrittura() {
        for (String invalid : List.of("\"", "xy", " ", "\t", "\n")) {
            assertThatThrownBy(() -> service.save(new AdvancedSettingsRequest(21, invalid)))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("csvDelimiter non valido");
        }
        assertThat(service.load()).isNull();
    }

    // TAM12.1: file con separatore non valido → accessor usa il default
    @Test
    void csvDelimiterConFileNonValido_restituisceIlDefault() throws IOException {
        Files.writeString(tempDir.resolve("amelilib-advanced.json"), "{\"loanDays\":21,\"csvDelimiter\":\"xy\"}");
        assertThat(service.csvDelimiter()).isEqualTo(AdvancedSettingsService.DEFAULT_CSV_DELIMITER);
    }

    // TAM4.3: file corrotto → ignorato, si usa il default
    @Test
    void loanDaysConFileCorrotto_ignoraILFileEUsaIlDefault() throws IOException {
        Files.writeString(tempDir.resolve("amelilib-advanced.json"), "non json");
        assertThat(service.loanDays()).isEqualTo(AdvancedSettingsService.DEFAULT_LOAN_PERIOD_DAYS);
    }

    // TAM4.3: file con valore invalido (< 1) → ignorato, si usa il default
    @Test
    void loanDaysConFileInvalido_ignoraILFileEUsaIlDefault() throws IOException {
        Files.writeString(tempDir.resolve("amelilib-advanced.json"), "{\"loanDays\":0}");
        assertThat(service.loanDays()).isEqualTo(AdvancedSettingsService.DEFAULT_LOAN_PERIOD_DAYS);
    }

    // TAM4.3: current() riflette il file salvato
    @Test
    void currentConFileSalvato_rifletteIlFile() {
        service.save(new AdvancedSettingsRequest(7, ";"));
        assertThat(service.current().loanDays()).isEqualTo(7);
        assertThat(service.current().csvDelimiter()).isEqualTo(";");
    }
}
