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
 * Attualmente contiene la durata predefinita del prestito in giorni
 * ({@link #loanDays()}, esposta come {@link LoanPeriodProvider} e usata dal
 * {@code LoanService} per i check-out senza {@code dueDate} esplicita).
 * File assente o corrotto → valore di default.
 */
@Service
public class AdvancedSettingsService implements LoanPeriodProvider {

    /** Durata predefinita del prestito in giorni (storia: 14). */
    public static final int DEFAULT_LOAN_PERIOD_DAYS = 14;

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

    /** Impostazioni correnti (default se file assente). */
    public AdvancedSettingsResponse current() {
        return new AdvancedSettingsResponse(loanDays());
    }

    /** Salva le impostazioni nel file JSON. Il nuovo valore è attivo per i prossimi check-out. */
    public AdvancedSettingsResponse save(AdvancedSettingsRequest request) {
        AdvancedSettings settings = new AdvancedSettings(request.loanDays());
        write(settings);
        return new AdvancedSettingsResponse(settings.loanDays());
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
    public record AdvancedSettings(int loanDays) {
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
