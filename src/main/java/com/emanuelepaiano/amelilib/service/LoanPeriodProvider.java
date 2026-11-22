package com.emanuelepaiano.amelielib.service;

/**
 * AM4 (TAM4.3): durata predefinita del prestito in giorni, configurabile
 * nelle impostazioni avanzate ({@link AdvancedSettingsService}). Interfaccia
 * dedicata per mantenere il contratto del {@code LoanService} testabile.
 */
@FunctionalInterface
public interface LoanPeriodProvider {

    /** Durata predefinita in giorni (≥ 1). */
    int loanDays();
}
