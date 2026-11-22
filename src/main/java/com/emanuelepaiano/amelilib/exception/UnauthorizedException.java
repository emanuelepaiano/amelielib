package com.emanuelepaiano.amelielib.exception;

/**
 * FE9: accesso non autorizzato → 401 con body JSON standard.
 */
public class UnauthorizedException extends RuntimeException {
    public UnauthorizedException(String message) {
        super(message);
    }
}
