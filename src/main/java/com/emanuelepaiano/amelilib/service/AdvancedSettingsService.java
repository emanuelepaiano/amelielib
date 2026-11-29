package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.dto.AdvancedSettingsRequest;
import com.emanuelepaiano.amelielib.dto.AdvancedSettingsResponse;
import com.emanuelepaiano.amelielib.dto.BrandResponse;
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
import java.util.Base64;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * AM4 (TAM4.3): impostazioni avanzate conservate FUORI dal database di
 * business, in un file JSON ({@code data/amelilib-advanced.json} per default,
 * path sovrascrivibile con la proprietà {@code amelilib.advanced-file}).
 * Contiene la durata predefinita del prestito in giorni
 * ({@link #loanDays()}, esposta come {@link LoanPeriodProvider} e usata dal
 * {@code LoanService} per i check-out senza {@code dueDate} esplicita),
 * da AM12 (TAM12.1) il carattere separatore di colonne dei CSV
 * ({@link #csvDelimiter()}, esposto come {@link CsvConfigProvider} e usato
 * dal {@code CsvService} per export e import) e, da AM13, l'identità
 * dell'app: nome ({@link #appName()}), slogan ({@link #appTagline()}) e
 * logo personalizzato ({@link #logo()}, data URL PNG). Da AG2 (TAG2.1)
 * contiene anche l'abilitazione del modulo agent ({@link #agentEnabled()},
 * esposta come {@link AgentEnabledProvider} e usata dal {@code McpAccessFilter}
 * per abilitare/disabilitare {@code POST /mcp} a runtime, senza restart).
 * File assente o corrotto → valore di default.
 */
@Service
public class AdvancedSettingsService implements LoanPeriodProvider, CsvConfigProvider, AgentEnabledProvider {

    /** Durata predefinita del prestito in giorni (storia: 14). */
    public static final int DEFAULT_LOAN_PERIOD_DAYS = 14;

    /** Separatore di colonne CSV di default (storia: virgola). */
    public static final String DEFAULT_CSV_DELIMITER = ",";

    /** AM13: nome dell'app di default (visualizzato nella sidebar). */
    public static final String DEFAULT_APP_NAME = "Amelielib";

    /** AM13: slogan dell'app di default (visualizzato sotto il nome nella sidebar). */
    public static final String DEFAULT_APP_TAGLINE = "la libreria di amelie";

    /** AM13: lunghezza massima del nome dell'app. */
    public static final int MAX_APP_NAME_LENGTH = 100;

    /** AM13: lunghezza massima dello slogan. */
    public static final int MAX_APP_TAGLINE_LENGTH = 200;

    /** AM13: dimensione massima del logo in byte dopo il decoding (come l'avatar AV1). */
    public static final int MAX_LOGO_BYTES = 256 * 1024;

    /** AM13: solo data URL base64 di immagini PNG. */
    private static final Pattern LOGO_DATA_URL = Pattern.compile(
            "^data:image/png;base64,[A-Za-z0-9+/=]+$");

    private static final Logger log = LoggerFactory.getLogger(AdvancedSettingsService.class);

    private final ObjectMapper objectMapper;
    private final String filePath;
    private final Environment environment;

    public AdvancedSettingsService(ObjectMapper objectMapper,
                                  @Value("${amelilib.advanced-file:data/amelilib-advanced.json}") String filePath,
                                  Environment environment) {
        this.objectMapper = objectMapper;
        this.filePath = filePath;
        this.environment = environment;
    }

    /** Durata predefinita del prestito: file se presente e valido, altrimenti default. */
    public int loanDays() {
        AdvancedSettings settings = load();
        return settings != null ? settings.loanDays() : DEFAULT_LOAN_PERIOD_DAYS;
    }

    /** Separatore CSV corrente: file se presente e valido, altrimenti default (virgola). */
    public String csvDelimiter() {
        AdvancedSettings settings = load();
        if (settings == null || settings.csvDelimiter() == null) {
            return DEFAULT_CSV_DELIMITER;
        }
        return isValidCsvDelimiter(settings.csvDelimiter()) ? settings.csvDelimiter() : DEFAULT_CSV_DELIMITER;
    }

    /** AM13: nome dell'app corrente (default se file assente). */
    public String appName() {
        AdvancedSettings settings = load();
        return settings != null && settings.appName() != null ? settings.appName() : DEFAULT_APP_NAME;
    }

    /** AM13: slogan dell'app corrente (default se file assente). */
    public String appTagline() {
        AdvancedSettings settings = load();
        return settings != null && settings.appTagline() != null ? settings.appTagline() : DEFAULT_APP_TAGLINE;
    }

    /** AM13: logo personalizzato corrente (data URL PNG, o null se non configurato). */
    public String logo() {
        AdvancedSettings settings = load();
        return settings != null ? settings.logo() : null;
    }

    /**
     * AG2 (TAG2.1): abilitazione del modulo agent — valore EFFETTIVO, con
     * priorità env &gt; file &gt; proprietà:
     * <ol>
     *   <li>variabile d'ambiente {@code AMELIB_AGENT_ENABLED} (override di
     *       deployment, se impostata a {@code true}/{@code false});</li>
     *   <li>valore del file {@code data/amelilib-advanced.json} (toggle di
     *       Settings → Advanced, se presente);</li>
     *   <li>proprietà {@code amelilib.agent.enabled} (default {@code false}).</li>
     * </ol>
     * Letta a ogni chiamata: il toggle è attivo a runtime, senza restart.
     */
    @Override
    public boolean enabled() {
        String env = environment.getProperty("AMELIB_AGENT_ENABLED");
        if (env != null && !env.isBlank()) {
            String value = env.trim().toLowerCase(Locale.ROOT);
            if (value.equals("true")) {
                return true;
            }
            if (value.equals("false")) {
                return false;
            }
            log.warn("Valore non valido per AMELIB_AGENT_ENABLED: {} (ignorato)", env);
        }
        AdvancedSettings settings = load();
        if (settings != null && settings.agentEnabled() != null) {
            return settings.agentEnabled();
        }
        return Boolean.parseBoolean(environment.getProperty("amelilib.agent.enabled", "false"));
    }

    /** AM13: identità dell'app per la sidebar (GET /api/brand, tutti i ruoli autenticati). */
    public BrandResponse brand() {
        return new BrandResponse(appName(), appTagline(), logo());
    }

    /** Impostazioni correnti (default se file assente; AG2: + abilitazione agent effettiva). */
    public AdvancedSettingsResponse current() {
        return toResponse(loanDays(), csvDelimiter(), appName(), appTagline(), logo(), enabled());
    }

    /**
     * Salva le impostazioni nel file JSON. Il nuovo valore è attivo per i
     * prossimi check-out (e per l'export/import CSV). I campi
     * {@code csvDelimiter}, {@code appName}, {@code appTagline},
     * {@code logo} e {@code agentEnabled} sono opzionali: assenti →
     * mantengono il valore corrente.
     */
    public AdvancedSettingsResponse save(AdvancedSettingsRequest request) {
        AdvancedSettings current = load();
        String delimiter = request.csvDelimiter() != null
                ? request.csvDelimiter()
                : (current != null ? current.csvDelimiter() : null);
        if (delimiter != null && !isValidCsvDelimiter(delimiter)) {
            throw new BusinessException("csvDelimiter non valido (atteso un singolo carattere diverso da \" e dai caratteri di spazio/a capo)");
        }

        String name = request.appName() != null ? request.appName().trim() : null;
        if (name != null && name.isEmpty()) {
            throw new BusinessException("Nome app non valido: valore vuoto");
        }
        if (name != null && name.length() > MAX_APP_NAME_LENGTH) {
            throw new BusinessException("Nome app non valido: massimo " + MAX_APP_NAME_LENGTH + " caratteri");
        }
        String tagline = request.appTagline() != null ? request.appTagline().trim() : null;
        if (tagline != null && tagline.isEmpty()) {
            throw new BusinessException("Slogan non valido: valore vuoto");
        }
        if (tagline != null && tagline.length() > MAX_APP_TAGLINE_LENGTH) {
            throw new BusinessException("Slogan non valido: massimo " + MAX_APP_TAGLINE_LENGTH + " caratteri");
        }
        String logo;
        if (request.logo() != null) {
            if (!isValidLogo(request.logo())) {
                throw new BusinessException("Logo non valido: immagine PNG richiesta (data URL), massimo 256 KB");
            }
            logo = request.logo();
        } else {
            logo = current != null ? current.logo() : null;
        }

        Boolean agentEnabled = request.agentEnabled() != null
                ? request.agentEnabled()
                : (current != null ? current.agentEnabled() : null);

        AdvancedSettings settings = new AdvancedSettings(
                request.loanDays(),
                delimiter != null ? delimiter : DEFAULT_CSV_DELIMITER,
                name != null ? name : (current != null ? current.appName() : null),
                tagline != null ? tagline : (current != null ? current.appTagline() : null),
                logo,
                agentEnabled);
        write(settings);
        return current();
    }

    /**
     * AM13: rimuove il logo personalizzato (torna al logo predefinito);
     * gli altri campi restano invariati. Idempotente (204 anche se già assente).
     */
    public AdvancedSettingsResponse removeLogo() {
        AdvancedSettings current = load();
        AdvancedSettings settings = new AdvancedSettings(
                current != null ? current.loanDays() : DEFAULT_LOAN_PERIOD_DAYS,
                current != null && current.csvDelimiter() != null && isValidCsvDelimiter(current.csvDelimiter())
                        ? current.csvDelimiter() : DEFAULT_CSV_DELIMITER,
                current != null ? current.appName() : null,
                current != null ? current.appTagline() : null,
                null,
                current != null ? current.agentEnabled() : null);
        write(settings);
        return current();
    }

    /**
     * AM13: logo valido — data URL base64 di un'immagine PNG con dimensioni
     * (dopo il decoding) non oltre 256 KB.
     */
    static boolean isValidLogo(String dataUrl) {
        if (dataUrl == null || !LOGO_DATA_URL.matcher(dataUrl).matches()) {
            return false;
        }
        try {
            byte[] bytes = Base64.getDecoder().decode(dataUrl.substring(dataUrl.indexOf(',') + 1));
            return bytes.length > 0 && bytes.length <= MAX_LOGO_BYTES;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static AdvancedSettingsResponse toResponse(int loanDays, String csvDelimiter,
                                                       String appName, String appTagline, String logo,
                                                       boolean agentEnabled) {
        return new AdvancedSettingsResponse(loanDays, csvDelimiter, appName, appTagline, logo, agentEnabled);
    }

    /**
     * Separatore CSV valido: un singolo carattere diverso da {@code "}
     * (usato per il quoting RFC-4180) e dai caratteri di spazio/a capo.
     */
    static boolean isValidCsvDelimiter(String delimiter) {
        if (delimiter == null || delimiter.length() != 1) {
            return false;
        }
        char c = delimiter.charAt(0);
        return c != '"' && !Character.isWhitespace(c);
    }

    /** Legge le impostazioni dal file; file assente/corrotto/incompleto → null. */
    public AdvancedSettings load() {
        Path path = Path.of(filePath);
        if (!Files.isRegularFile(path)) {
            return null;
        }
        try {
            AdvancedSettings settings = objectMapper.readValue(path.toFile(), AdvancedSettings.class);
            return settings.loanDays() >= 1 ? settings : null;
        } catch (IOException e) {
            log.warn("Impossibile leggere {} — impostazioni ignorate: {}", filePath, e.getMessage());
            return null;
        }
    }

    /**
     * Record serializzato nel file JSON (AM13: + nome app, slogan e logo;
     * AG2: + abilitazione del modulo agent, {@code null} se non configurata).
     */
    public record AdvancedSettings(int loanDays, String csvDelimiter,
                                  String appName, String appTagline, String logo,
                                  Boolean agentEnabled) {
    }

    private void write(AdvancedSettings settings) {
        Path path = Path.of(filePath);
        try {
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(path.toFile(), settings);
        } catch (IOException e) {
            log.error("Impossibile salvare {}: {}", filePath, e.getMessage());
            throw new BusinessException("Impossibile salvare le impostazioni avanzate");
        }
    }
}
