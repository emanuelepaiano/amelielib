package com.emanuelepaiano.amelielib.exception;

/**
 * Eccezione di dominio lanciata quando una risorsa richiesta non esiste.
 * Gestita dal {@link GlobalExceptionHandler} con risposta 404.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
