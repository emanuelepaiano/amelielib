package com.emanuelepaiano.amelielib.exception;

/**
 * AG3 (TAG3.1): timeout della chiamata al provider LLM (limite 60 s)
 * → 504.
 */
public class AssistantTimeoutException extends RuntimeException {

    public AssistantTimeoutException(String message) {
        super(message);
    }
}
