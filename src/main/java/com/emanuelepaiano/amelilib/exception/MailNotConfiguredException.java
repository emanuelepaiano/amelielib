package com.emanuelepaiano.amelielib.exception;

/**
 * NS1 (TNS1.2): il servizio email non è configurato (manca almeno uno dei
 * campi obbligatori: host o from). Mappato a 503 dal
 * {@link GlobalExceptionHandler}.
 */
public class MailNotConfiguredException extends RuntimeException {

    public MailNotConfiguredException(String message) {
        super(message);
    }
}
