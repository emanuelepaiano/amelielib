package com.emanuelepaiano.amelielib.exception;

/**
 * Eccezione di dominio lanciata quando una regola di business è violata
 * (es. prestito su libro già in prestito, restituzione di prestito già restituito).
 * Gestita dal {@link GlobalExceptionHandler} con risposta 400.
 */
public class BusinessException extends RuntimeException {

    public BusinessException(String message) {
        super(message);
    }
}
