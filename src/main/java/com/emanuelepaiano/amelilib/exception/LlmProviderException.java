package com.emanuelepaiano.amelielib.exception;

/**
 * AG3 (TAG3.1): errore del provider LLM (HTTP non 2xx, risposta non valida)
 * → 502.
 */
public class LlmProviderException extends RuntimeException {

    public LlmProviderException(String message) {
        super(message);
    }
}
