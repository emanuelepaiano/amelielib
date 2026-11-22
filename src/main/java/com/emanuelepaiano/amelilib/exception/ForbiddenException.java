package com.emanuelepaiano.amelielib.exception;

/**
 * AM2: ruolo insufficiente per la risorsa richiesta → 403
 * (es. Operator che chiama {@code /api/admin/**}, o eliminazione/retrogradazione
 * dell'ultimo Administrator).
 */
public class ForbiddenException extends RuntimeException {

    public ForbiddenException(String message) {
        super(message);
    }
}
