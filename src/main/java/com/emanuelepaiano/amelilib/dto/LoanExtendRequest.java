package com.emanuelepaiano.amelielib.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

/**
 * LE1: body di {@code POST /api/loans/{id}/extend} — nuova data di scadenza
 * di un prestito ancora attivo (deve essere successiva a quella attuale).
 */
public record LoanExtendRequest(
        @NotNull(message = "dueDate è obbligatoria") LocalDate dueDate
) {}
