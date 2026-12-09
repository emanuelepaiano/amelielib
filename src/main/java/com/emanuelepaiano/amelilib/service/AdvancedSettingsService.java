package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.agent.LlmConfig;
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
 * Da AG3 (TAG3.1) contiene anche la configurazione del provider LLM per
 * l'assistente in-app ({@link #llmConfig()}: baseUrl/apiKey/model, tutti
 * opzionali — se ne manca anche uno l'assistente è disabilitato, 503);
 * la chiave API non è mai restituita in chiaro (mascherata nella risposta).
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

    /** AG3 (TAG3.1): maschera per la chiave API LLM (pattern AM3: mai in chiaro). */
    private static final String LLM_API_KEY_MASK = "••••••";

    /** NS1 (TNS1.1): maschera per la password SMTP (pattern AM3: mai in chiaro). */
    private static final String SMTP_PASSWORD_MASK = "••••••";

    /** NS1 (TNS1.1): indirizzo email valido per il mittente SMTP. */
    private static final Pattern SMTP_FROM_EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    /** OPS4 (TAG4.1): intervallo di default tra un promemoria e il successivo, in giorni. */
    public static final int DEFAULT_OVERDUE_REMINDERS_EVERY_DAYS = 7;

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

    /**
     * AG3 (TAG3.1): configurazione del provider LLM per l'assistente in-app
     * (OpenAI-compatibile). Tutti e tre i campi sono opzionali: se ne manca
     * anche uno l'assistente è disabilitato (503). La chiave API non è mai
     * restituita in chiaro (mascherata in {@link #current()}).
     */
    public LlmConfig llmConfig() {
        AdvancedSettings settings = load();
        return new LlmConfig(
                settings != null ? settings.llmBaseUrl() : null,
                settings != null ? settings.llmApiKey() : null,
                settings != null ? settings.llmModel() : null);
    }

    /**
     * NS1 (TNS1.1): configurazione SMTP per le notifiche email, letta a
     * ogni chiamata (sessione costruita on demand dal {@code MailService},
     * senza restart — pattern AG2). Se manca anche uno dei campi obbligatori
     * (host, from) il servizio email è disabilitato (503). La password non
     * è mai restituita in chiaro (mascherata in {@link #current()}).
     */
    public MailConfig mailConfig() {
        AdvancedSettings settings = load();
        return new MailConfig(
                settings != null ? settings.smtpHost() : null,
                settings != null ? settings.smtpPort() : null,
                settings != null ? settings.smtpUsername() : null,
                settings != null ? settings.smtpPassword() : null,
                settings != null ? settings.smtpFrom() : null,
                settings != null ? settings.smtpFromName() : null,
                settings != null ? settings.smtpUseTls() : null);
    }

    /**
     * OPS4 (TAG4.1): abilitazione dei promemoria email programmati per i
     * prestiti scaduti — valore EFFETTIVO (default `false`, file assente o
     * campo non configurato). Letta a ogni chiamata: il toggle è attivo a
     * runtime, senza restart.
     */
    public boolean overdueRemindersEnabled() {
        AdvancedSettings settings = load();
        return settings != null && Boolean.TRUE.equals(settings.overdueRemindersEnabled());
    }

    /** OPS4 (TAG4.1): intervallo in giorni tra un promemoria e il successivo per iscritto (default 7). */
    public int overdueRemindersEveryDays() {
        AdvancedSettings settings = load();
        return settings != null && settings.overdueRemindersEveryDays() != null
                ? settings.overdueRemindersEveryDays() : DEFAULT_OVERDUE_REMINDERS_EVERY_DAYS;
    }

    /** AM13: identità dell'app per la sidebar (GET /api/brand, tutti i ruoli autenticati). */
    public BrandResponse brand() {
        return new BrandResponse(appName(), appTagline(), logo());
    }

    /**
     * Impostazioni correnti (default se file assente; AG2: + abilitazione
     * agent effettiva; AG3: + configurazione provider LLM, apiKey mascherata;
     * NS1: + configurazione SMTP, password mascherata; OPS4: + promemoria
     * programmati per i prestiti scaduti).
     */
    public AdvancedSettingsResponse current() {
        AdvancedSettings settings = load();
        return toResponse(loanDays(), csvDelimiter(), appName(), appTagline(), logo(), enabled(),
                settings != null ? settings.llmBaseUrl() : null,
                settings != null ? settings.llmModel() : null,
                maskLlmApiKey(settings != null ? settings.llmApiKey() : null),
                settings != null ? settings.smtpHost() : null,
                settings != null ? settings.smtpPort() : null,
                settings != null ? settings.smtpUsername() : null,
                settings != null ? settings.smtpFrom() : null,
                settings != null ? settings.smtpFromName() : null,
                settings != null ? settings.smtpUseTls() : null,
                maskSmtpPassword(settings != null ? settings.smtpPassword() : null),
                overdueRemindersEnabled(),
                overdueRemindersEveryDays());
    }

    /**
     * Salva le impostazioni nel file JSON. Il nuovo valore è attivo per i
     * prossimi check-out (e per l'export/import CSV). I campi
     * {@code csvDelimiter}, {@code appName}, {@code appTagline},
     * {@code logo}, {@code agentEnabled} e i campi LLM (AG3) sono opzionali:
     * assenti → mantengono il valore corrente. Per {@code llmBaseUrl} e
     * {@code llmModel} il valore vuoto → cancella il campo (assistente
     * disabilitato); per {@code llmApiKey} il valore vuoto → invariata
     * (pattern AM3: mai restituita in chiaro).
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

        // AG3 (TAG3.1): configurazione provider LLM (assistente in-app).
        String llmBaseUrl;
        if (request.llmBaseUrl() == null) {
            llmBaseUrl = current != null ? current.llmBaseUrl() : null;
        } else {
            String v = request.llmBaseUrl().trim();
            llmBaseUrl = v.isEmpty() ? null : v; // vuoto → cancella
        }
        String llmModel;
        if (request.llmModel() == null) {
            llmModel = current != null ? current.llmModel() : null;
        } else {
            String v = request.llmModel().trim();
            llmModel = v.isEmpty() ? null : v; // vuoto → cancella
        }
        String llmApiKey;
        if (request.llmApiKey() != null && !request.llmApiKey().isBlank()) {
            llmApiKey = request.llmApiKey().trim();
        } else {
            llmApiKey = current != null ? current.llmApiKey() : null; // assente/vuoto → invariata
        }

        // NS1 (TNS1.1): configurazione SMTP per le notifiche email.
        String smtpHost;
        if (request.smtpHost() == null) {
            smtpHost = current != null ? current.smtpHost() : null;
        } else {
            String v = request.smtpHost().trim();
            smtpHost = v.isEmpty() ? null : v; // vuoto → cancella
        }
        Integer smtpPort;
        if (request.smtpPort() == null) {
            smtpPort = current != null ? current.smtpPort() : null;
        } else {
            smtpPort = request.smtpPort(); // range 1–65535 validato dal Bean Validation
        }
        String smtpUsername;
        if (request.smtpUsername() == null) {
            smtpUsername = current != null ? current.smtpUsername() : null;
        } else {
            String v = request.smtpUsername().trim();
            smtpUsername = v.isEmpty() ? null : v; // vuoto → cancella
        }
        String smtpPassword;
        if (request.smtpPassword() != null && !request.smtpPassword().isBlank()) {
            smtpPassword = request.smtpPassword().trim();
        } else {
            smtpPassword = current != null ? current.smtpPassword() : null; // assente/vuoto → invariata
        }
        String smtpFrom;
        if (request.smtpFrom() == null) {
            smtpFrom = current != null ? current.smtpFrom() : null;
        } else {
            String v = request.smtpFrom().trim();
            if (v.isEmpty()) {
                smtpFrom = null; // vuoto → cancella
            } else {
                if (!isValidSmtpFrom(v)) {
                    throw new BusinessException("smtpFrom non valido: deve essere un indirizzo email valido");
                }
                smtpFrom = v;
            }
        }
        String smtpFromName;
        if (request.smtpFromName() == null) {
            smtpFromName = current != null ? current.smtpFromName() : null;
        } else {
            String v = request.smtpFromName().trim();
            smtpFromName = v.isEmpty() ? null : v; // vuoto → cancella
        }
        Boolean smtpUseTls = request.smtpUseTls() != null
                ? request.smtpUseTls()
                : (current != null ? current.smtpUseTls() : null);

        // OPS4 (TAG4.1): promemoria email programmati per i prestiti scaduti.
        Boolean overdueRemindersEnabled = request.overdueRemindersEnabled() != null
                ? request.overdueRemindersEnabled()
                : (current != null ? current.overdueRemindersEnabled() : null);
        Integer overdueRemindersEveryDays;
        if (request.overdueRemindersEveryDays() == null) {
            overdueRemindersEveryDays = current != null ? current.overdueRemindersEveryDays() : null;
        } else {
            if (request.overdueRemindersEveryDays() < 1) {
                throw new BusinessException("overdueRemindersEveryDays non valido: atteso un valore >= 1");
            }
            overdueRemindersEveryDays = request.overdueRemindersEveryDays();
        }

        AdvancedSettings settings = new AdvancedSettings(
                request.loanDays(),
                delimiter != null ? delimiter : DEFAULT_CSV_DELIMITER,
                name != null ? name : (current != null ? current.appName() : null),
                tagline != null ? tagline : (current != null ? current.appTagline() : null),
                logo,
                agentEnabled,
                llmBaseUrl,
                llmApiKey,
                llmModel,
                smtpHost,
                smtpPort,
                smtpUsername,
                smtpPassword,
                smtpFrom,
                smtpFromName,
                smtpUseTls,
                overdueRemindersEnabled,
                overdueRemindersEveryDays);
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
                current != null ? current.agentEnabled() : null,
                current != null ? current.llmBaseUrl() : null,
                current != null ? current.llmApiKey() : null,
                current != null ? current.llmModel() : null,
                current != null ? current.smtpHost() : null,
                current != null ? current.smtpPort() : null,
                current != null ? current.smtpUsername() : null,
                current != null ? current.smtpPassword() : null,
                current != null ? current.smtpFrom() : null,
                current != null ? current.smtpFromName() : null,
                current != null ? current.smtpUseTls() : null,
                current != null ? current.overdueRemindersEnabled() : null,
                current != null ? current.overdueRemindersEveryDays() : null);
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
                                                       boolean agentEnabled,
                                                       String llmBaseUrl, String llmModel, String llmApiKeyMasked,
                                                       String smtpHost, Integer smtpPort, String smtpUsername,
                                                       String smtpFrom, String smtpFromName, Boolean smtpUseTls,
                                                       String smtpPasswordMasked,
                                                       boolean overdueRemindersEnabled,
                                                       int overdueRemindersEveryDays) {
        return new AdvancedSettingsResponse(loanDays, csvDelimiter, appName, appTagline, logo, agentEnabled,
                llmBaseUrl, llmModel, llmApiKeyMasked,
                smtpHost, smtpPort, smtpUsername, smtpFrom, smtpFromName, smtpUseTls, smtpPasswordMasked,
                overdueRemindersEnabled, overdueRemindersEveryDays);
    }

    /** AG3 (TAG3.1): la chiave API LLM non esce mai in chiaro (pattern AM3). */
    private static String maskLlmApiKey(String apiKey) {
        return apiKey == null || apiKey.isBlank() ? null : LLM_API_KEY_MASK;
    }

    /** NS1 (TNS1.1): la password SMTP non esce mai in chiaro (pattern AM3). */
    private static String maskSmtpPassword(String password) {
        return password == null || password.isBlank() ? null : SMTP_PASSWORD_MASK;
    }

    /** NS1 (TNS1.1): indirizzo email valido per il mittente SMTP. */
    static boolean isValidSmtpFrom(String email) {
        return email != null && SMTP_FROM_EMAIL.matcher(email).matches();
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
     * AG2: + abilitazione del modulo agent, {@code null} se non configurata;
     * AG3: + configurazione provider LLM per l'assistente, {@code null}
     * se non configurata; NS1: + configurazione SMTP per le notifiche email,
     * {@code null} se non configurata).
     */
    public record AdvancedSettings(int loanDays, String csvDelimiter,
                                  String appName, String appTagline, String logo,
                                  Boolean agentEnabled,
                                  String llmBaseUrl, String llmApiKey, String llmModel,
                                  String smtpHost, Integer smtpPort, String smtpUsername,
                                  String smtpPassword, String smtpFrom, String smtpFromName,
                                  Boolean smtpUseTls,
                                 Boolean overdueRemindersEnabled, Integer overdueRemindersEveryDays) {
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
