package com.example.library.service;

import com.example.library.dto.AdvancedSettingsRequest;
import com.example.library.dto.AdvancedSettingsResponse;
import com.example.library.exception.BusinessException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * AM4 (TAM4.3): impostazioni avanzate conservate FUORI dal database di
 * business, in un file JSON ({@code data/amelilib-advanced.json} per default,
 * path sovrascrivibile con la proprietà {@code amelilib.advanced-file}).
 * Contiene la durata predefinita del prestito in giorni
 * ({@link #loanDays()}, esposta come {@link LoanPeriodProvider} e usata dal
 * {@code LoanService} per i check-out senza {@code dueDate} esplicita) e,
 * da AM12 (TAM12.1), il carattere separatore di colonne dei CSV
 * ({@link #csvDelimiter()}, esposto come {@link CsvConfigProvider} e usato
 * dal {@code CsvService} per export e import).
 * File assente o corrotto → valore di default.
 */
@Service
public class AdvancedSettingsService implements LoanPeriodProvider, CsvConfigProvider {

    /** Durata predefinita del prestito in giorni (storia: 14). */
    public static final int DEFAULT_LOAN_PERIOD_DAYS = 14;

    /** Separatore di colonne CSV di default (storia: virgola). */
    public static final String DEFAULT_CSV_DELIMITER = ",";

    private static final Logger log = LoggerFactory.getLogger(AdvancedSettingsService.class);

    private final ObjectMapper objectMapper;
    private final String filePath;

    public AdvancedSettingsService(ObjectMapper objectMapper,
                                  @Value("${amelilib.advanced-file:data/amelilib-advanced.json}") String filePath) {
        this.objectMapper = objectMapper;
        this.filePath = filePath;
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

    /** Impostazioni correnti (default se file assente). */
    public AdvancedSettingsResponse current() {
        return new AdvancedSettingsResponse(loanDays(), csvDelimiter());
    }

    /**
     * Salva le impostazioni nel file JSON. Il nuovo valore è attivo per i
     * prossimi check-out (e per l'export/import CSV). `csvDelimiter`
     * opzionale: assente → mantiene il valore corrente (default virgola).
     */
    public AdvancedSettingsResponse save(AdvancedSettingsRequest request) {
        AdvancedSettings current = load();
        String delimiter = request.csvDelimiter() != null
                ? request.csvDelimiter()
                : (current != null ? current.csvDelimiter() : null);
        if (delimiter != null && !isValidCsvDelimiter(delimiter)) {
            throw new BusinessException("csvDelimiter non valido (atteso un singolo carattere diverso da \" e dai caratteri di spazio/a capo)");
        }
        AdvancedSettings settings = new AdvancedSettings(request.loanDays(),
                delimiter != null ? delimiter : DEFAULT_CSV_DELIMITER);
        write(settings);
        return new AdvancedSettingsResponse(settings.loanDays(), settings.csvDelimiter());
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

    /** Record serializzato nel file JSON. */
    public record AdvancedSettings(int loanDays, String csvDelimiter) {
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
