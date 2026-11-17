package com.example.library.service;

import com.example.library.dto.AdvancedSettingsRequest;
import com.example.library.dto.AdvancedSettingsResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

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
        AdvancedSettingsResponse response = service.save(new AdvancedSettingsRequest(21));

        assertThat(response.loanDays()).isEqualTo(21);
        assertThat(service.loanDays()).isEqualTo(21);
        AdvancedSettingsService.AdvancedSettings loaded = service.load();
        assertThat(loaded).isNotNull();
        assertThat(loaded.loanDays()).isEqualTo(21);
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
        service.save(new AdvancedSettingsRequest(7));
        assertThat(service.current().loanDays()).isEqualTo(7);
    }
}
