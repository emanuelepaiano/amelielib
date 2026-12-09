package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.dto.AdvancedSettingsRequest;
import com.emanuelepaiano.amelielib.dto.AdvancedSettingsResponse;
import com.emanuelepaiano.amelielib.dto.BrandResponse;
import com.emanuelepaiano.amelielib.exception.BusinessException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * AM4 (TAM4.3): unit test delle impostazioni avanzate — lettura/scrittura
 * del file JSON, default 14 giorni quando il file è assente/corrotto/incompleto.
 * AM13: nome app, slogan e logo (data URL PNG).
 * AG2 (TAG2.1): abilitazione del modulo agent (priorità env > file > proprietà).
 */
class AdvancedSettingsServiceTest {

    /** 1x1 PNG valido in data URL (usato dai test AM13). */
    static final String VALID_LOGO = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAIAAAALmlHAAAAASUVORK5CYII=";

    @TempDir
    Path tempDir;

    private AdvancedSettingsService service;
    private StandardEnvironment environment;

    @BeforeEach
    void setUp() {
        environment = new StandardEnvironment();
        service = new AdvancedSettingsService(new ObjectMapper(),
                tempDir.resolve("amelilib-advanced.json").toString(), environment);
    }

    private void setProperty(String name, String value) {
        environment.getPropertySources().addFirst(new MapPropertySource("test", Map.of(name, value)));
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
        AdvancedSettingsResponse response = service.save(new AdvancedSettingsRequest(21, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null));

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
        AdvancedSettingsResponse response = service.save(new AdvancedSettingsRequest(21, ";", null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null));

        assertThat(response.csvDelimiter()).isEqualTo(";");
        assertThat(service.csvDelimiter()).isEqualTo(";");
        AdvancedSettingsService.AdvancedSettings loaded = service.load();
        assertThat(loaded).isNotNull();
        assertThat(loaded.csvDelimiter()).isEqualTo(";");
    }

    // TAM12.1: csvDelimiter assente nel PUT → mantiene il valore corrente
    @Test
    void saveSenzaCsvDelimiter_mantieneIlPrecedente() {
        service.save(new AdvancedSettingsRequest(21, ";", null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null));
        AdvancedSettingsResponse response = service.save(new AdvancedSettingsRequest(30, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null));

        assertThat(response.loanDays()).isEqualTo(30);
        assertThat(response.csvDelimiter()).isEqualTo(";");
    }

    // TAM12.1: separatore non valido → 400 (nessuna scrittura)
    @Test
    void saveCsvDelimiterNonValido_400ENessunaScrittura() {
        for (String invalid : List.of("\"", "xy", " ", "\t", "\n")) {
            assertThatThrownBy(() -> service.save(new AdvancedSettingsRequest(21, invalid, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null)))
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
        service.save(new AdvancedSettingsRequest(7, ";", null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null));
        assertThat(service.current().loanDays()).isEqualTo(7);
        assertThat(service.current().csvDelimiter()).isEqualTo(";");
    }

    // AM13: file assente → nome/slogan di default e logo null
    @Test
    void brandConFileAssente_restituisceIDefault() {
        assertThat(service.appName()).isEqualTo(AdvancedSettingsService.DEFAULT_APP_NAME);
        assertThat(service.appTagline()).isEqualTo(AdvancedSettingsService.DEFAULT_APP_TAGLINE);
        assertThat(service.logo()).isNull();

        BrandResponse brand = service.brand();
        assertThat(brand.name()).isEqualTo("Amelielib");
        assertThat(brand.tagline()).isEqualTo("la libreria di amelie");
        assertThat(brand.logo()).isNull();
    }

    // AM13: round-trip save → load di nome, slogan e logo
    @Test
    void saveBrand_roundTrip() {
        AdvancedSettingsResponse response = service.save(
                new AdvancedSettingsRequest(21, null, "Biblioteca Amalia", "il mio catalogo", VALID_LOGO, null, null, null, null, null, null, null, null, null, null, null, null, null));

        assertThat(response.appName()).isEqualTo("Biblioteca Amalia");
        assertThat(response.appTagline()).isEqualTo("il mio catalogo");
        assertThat(response.logo()).isEqualTo(VALID_LOGO);
        assertThat(service.brand().name()).isEqualTo("Biblioteca Amalia");
        assertThat(service.brand().logo()).isEqualTo(VALID_LOGO);

        AdvancedSettingsService.AdvancedSettings loaded = service.load();
        assertThat(loaded).isNotNull();
        assertThat(loaded.appName()).isEqualTo("Biblioteca Amalia");
        assertThat(loaded.appTagline()).isEqualTo("il mio catalogo");
        assertThat(loaded.logo()).isEqualTo(VALID_LOGO);
    }

    // AM13: appName/appTagline/logo assenti nel PUT → mantengono il valore corrente
    @Test
    void saveSenzaBrand_mantieneIlPrecedente() {
        service.save(new AdvancedSettingsRequest(21, null, "X", "y", VALID_LOGO, null, null, null, null, null, null, null, null, null, null, null, null, null));
        AdvancedSettingsResponse response = service.save(new AdvancedSettingsRequest(30, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null));

        assertThat(response.appName()).isEqualTo("X");
        assertThat(response.appTagline()).isEqualTo("y");
        assertThat(response.logo()).isEqualTo(VALID_LOGO);
    }

    // AM13: nome/slogan vuoti o oltre il limite → 400 (nessuna scrittura)
    @Test
    void saveBrandNonValido_400ENessunaScrittura() {
        assertThatThrownBy(() -> service.save(new AdvancedSettingsRequest(21, null, "  ", null, null, null, null, null, null, null, null, null, null, null, null, null, null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Nome app non valido");
        assertThatThrownBy(() -> service.save(new AdvancedSettingsRequest(21, null, null, "  ", null, null, null, null, null, null, null, null, null, null, null, null, null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Slogan non valido");
        assertThatThrownBy(() -> service.save(new AdvancedSettingsRequest(21, null, "a".repeat(101), null, null, null, null, null, null, null, null, null, null, null, null, null, null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Nome app non valido");
        assertThatThrownBy(() -> service.save(new AdvancedSettingsRequest(21, null, null, "a".repeat(201), null, null, null, null, null, null, null, null, null, null, null, null, null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Slogan non valido");
        assertThat(service.load()).isNull();
    }

    // AM13: logo non valido (tipo diverso, base64 corrotto, oversize, vuoto) → 400
    @Test
    void saveLogoNonValido_400ENessunaScrittura() {
        String jpeg = "data:image/jpeg;base64," + "A".repeat(100);
        String corrotto = "data:image/png;base64,@@@";
        String oversize = "data:image/png;base64," + "A".repeat(349536); // decodifica a 262152 byte > 256 KB
        for (String invalid : List.of(jpeg, corrotto, oversize, "data:image/png;base64,")) {
            assertThatThrownBy(() -> service.save(new AdvancedSettingsRequest(21, null, null, null, invalid, null, null, null, null, null, null, null, null, null, null, null, null, null)))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("Logo non valido");
        }
        assertThat(service.load()).isNull();
    }

    // AM13: removeLogo() rimuove il logo e conserva gli altri campi
    @Test
    void removeLogo_mantieneGliAltriCampi() {
        service.save(new AdvancedSettingsRequest(21, ";", "X", "y", VALID_LOGO, null, null, null, null, null, null, null, null, null, null, null, null, null));

        AdvancedSettingsResponse response = service.removeLogo();

        assertThat(response.logo()).isNull();
        assertThat(response.loanDays()).isEqualTo(21);
        assertThat(response.csvDelimiter()).isEqualTo(";");
        assertThat(response.appName()).isEqualTo("X");
        assertThat(response.appTagline()).isEqualTo("y");
        assertThat(service.logo()).isNull();
    }

    // AM13: removeLogo() con file assente → 200 con i default, nessun logo
    @Test
    void removeLogoConFileAssente_restituisceIDefault() {
        AdvancedSettingsResponse response = service.removeLogo();

        assertThat(response.logo()).isNull();
        assertThat(response.appName()).isEqualTo(AdvancedSettingsService.DEFAULT_APP_NAME);
        assertThat(response.appTagline()).isEqualTo(AdvancedSettingsService.DEFAULT_APP_TAGLINE);
    }

    // AG2 (TAG2.1): file assente e proprietà di default → agent disabilitato
    @Test
    void agentEnabledConFileAssente_restituisceFalse() {
        assertThat(service.enabled()).isFalse();
        assertThat(service.current().agentEnabled()).isFalse();
    }

    // AG2 (TAG2.1): round-trip save → load di agentEnabled
    @Test
    void saveAgentEnabled_roundTrip() {
        AdvancedSettingsResponse response = service.save(new AdvancedSettingsRequest(21, null, null, null, null, true, null, null, null, null, null, null, null, null, null, null, null, null));

        assertThat(response.agentEnabled()).isTrue();
        assertThat(service.enabled()).isTrue();
        AdvancedSettingsService.AdvancedSettings loaded = service.load();
        assertThat(loaded).isNotNull();
        assertThat(loaded.agentEnabled()).isTrue();
    }

    // AG2 (TAG2.1): agentEnabled assente nel PUT → mantiene il valore corrente
    @Test
    void saveSenzaAgentEnabled_mantieneIlPrecedente() {
        service.save(new AdvancedSettingsRequest(21, null, null, null, null, true, null, null, null, null, null, null, null, null, null, null, null, null));
        AdvancedSettingsResponse response = service.save(new AdvancedSettingsRequest(30, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null));

        assertThat(response.loanDays()).isEqualTo(30);
        assertThat(response.agentEnabled()).isTrue();
    }

    // AG2 (TAG2.1): env AMELIB_AGENT_ENABLED=true sovrascrive il file=false
    @Test
    void agentEnabledEnvTrue_sovrascriveIlFileFalse() {
        service.save(new AdvancedSettingsRequest(21, null, null, null, null, false, null, null, null, null, null, null, null, null, null, null, null, null));
        setProperty("AMELIB_AGENT_ENABLED", "true");

        assertThat(service.enabled()).isTrue();
    }

    // AG2 (TAG2.1): env AMELIB_AGENT_ENABLED=false sovrascrive il file=true
    @Test
    void agentEnabledEnvFalse_sovrascriveIlFileTrue() {
        service.save(new AdvancedSettingsRequest(21, null, null, null, null, true, null, null, null, null, null, null, null, null, null, null, null, null));
        setProperty("AMELIB_AGENT_ENABLED", "false");

        assertThat(service.enabled()).isFalse();
    }

    // AG2 (TAG2.1): env non valido → ignorato (torna al file/proprietà)
    @Test
    void agentEnabledEnvNonValido_ignoraLEnv() {
        service.save(new AdvancedSettingsRequest(21, null, null, null, null, true, null, null, null, null, null, null, null, null, null, null, null, null));
        setProperty("AMELIB_AGENT_ENABLED", "yes");

        assertThat(service.enabled()).isTrue();
    }

    // AG2 (TAG2.1): proprietà amelilib.agent.enabled=true, file assente → true
    @Test
    void agentEnabledConProprietaTrue_restituisceTrue() {
        setProperty("amelilib.agent.enabled", "true");

        assertThat(service.enabled()).isTrue();
    }

    // AG2 (TAG2.1): removeLogo() conserva agentEnabled
    @Test
    void removeLogo_mantieneAgentEnabled() {
        service.save(new AdvancedSettingsRequest(21, ";", "X", "y", VALID_LOGO, true, null, null, null, null, null, null, null, null, null, null, null, null));

        AdvancedSettingsResponse response = service.removeLogo();

        assertThat(response.logo()).isNull();
        assertThat(response.agentEnabled()).isTrue();
    }

    // AG3 (TAG3.1): file assente → provider LLM non configurato (assistente disabilitato)
    @Test
    void llmConfigConFileAssente_nonConfigurato() {
        assertThat(service.llmConfig().configured()).isFalse();
    }

    // AG3 (TAG3.1): round-trip save → load della configurazione LLM; la chiave
    // API non esce mai in chiaro (mascherata nella risposta)
    @Test
    void saveLlmConfig_roundTrip_eMascheraLaChiave() {
        AdvancedSettingsResponse response = service.save(new AdvancedSettingsRequest(
                21, null, null, null, null, null,
                "http://localhost:11434/v1", "sk-test-123", "llama3.1", null, null, null, null, null, null, null, null, null));

        assertThat(response.llmBaseUrl()).isEqualTo("http://localhost:11434/v1");
        assertThat(response.llmModel()).isEqualTo("llama3.1");
        assertThat(response.llmApiKey()).isEqualTo("••••••");
        assertThat(service.llmConfig().configured()).isTrue();
        assertThat(service.llmConfig().apiKey()).isEqualTo("sk-test-123");
    }

    // AG3 (TAG3.1): llmApiKey assente/vuota → invariata (pattern AM3)
    @Test
    void saveLlmApiKeyVuota_mantieneLaPrecedente() {
        service.save(new AdvancedSettingsRequest(
                21, null, null, null, null, null,
                "http://localhost:11434/v1", "sk-test-123", "llama3.1", null, null, null, null, null, null, null, null, null));

        AdvancedSettingsResponse response = service.save(new AdvancedSettingsRequest(
                21, null, null, null, null, null,
                null, "", null, null, null, null, null, null, null, null, null, null));

        assertThat(response.llmApiKey()).isEqualTo("••••••");
        assertThat(service.llmConfig().apiKey()).isEqualTo("sk-test-123");
    }

    // AG3 (TAG3.1): llmBaseUrl/llmModel vuoti → cancellati (assistente disabilitato)
    @Test
    void saveLlmBaseUrlVuota_cancellaIlCampo() {
        service.save(new AdvancedSettingsRequest(
                21, null, null, null, null, null,
                "http://localhost:11434/v1", "sk-test-123", "llama3.1", null, null, null, null, null, null, null, null, null));

        AdvancedSettingsResponse response = service.save(new AdvancedSettingsRequest(
                21, null, null, null, null, null,
                "", null, "", null, null, null, null, null, null, null, null, null));

        assertThat(response.llmBaseUrl()).isNull();
        assertThat(response.llmModel()).isNull();
        assertThat(service.llmConfig().configured()).isFalse();
    }

    // AG3 (TAG3.1): removeLogo() conserva i campi LLM
    @Test
    void removeLogo_mantieneIcampiLlm() {
        service.save(new AdvancedSettingsRequest(
                21, ";", "X", "y", VALID_LOGO, null,
                "http://localhost:11434/v1", "sk-test-123", "llama3.1", null, null, null, null, null, null, null, null, null));

        AdvancedSettingsResponse response = service.removeLogo();

        assertThat(response.logo()).isNull();
        assertThat(response.llmBaseUrl()).isEqualTo("http://localhost:11434/v1");
        assertThat(response.llmModel()).isEqualTo("llama3.1");
        assertThat(response.llmApiKey()).isEqualTo("••••••");
    }
}
