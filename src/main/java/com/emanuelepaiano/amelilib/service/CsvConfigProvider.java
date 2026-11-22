package com.emanuelepaiano.amelielib.service;

/**
 * AM12 (TAM12.1): carattere separatore di colonne dei CSV, configurabile
 * nelle impostazioni avanzate ({@link AdvancedSettingsService}). Interfaccia
 * dedicata per mantenere il contratto del {@code CsvService} testabile
 * (stesso pattern di {@link LoanPeriodProvider}).
 */
@FunctionalInterface
public interface CsvConfigProvider {

    /** Separatore di colonne (un carattere, default virgola). */
    String csvDelimiter();
}
