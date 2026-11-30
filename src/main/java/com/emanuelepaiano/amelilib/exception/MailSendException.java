package com.emanuelepaiano.amelielib.exception;

/**
 * NS1 (TNS1.2): l'invio dell'email è fallito (errore di trasporto SMTP).
 * Mappato a 502 dal {@link GlobalExceptionHandler}.
 */
public class MailSendException extends RuntimeException {

    public MailSendException(String message, Throwable cause) {
        super(message, cause);
    }
}
