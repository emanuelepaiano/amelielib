package com.emanuelepaiano.amelielib.exception;

/**
 * AG3 (TAG3.1): nessun provider LLM configurato nelle impostazioni
 * avanzate → 503.
 */
public class AssistantNotConfiguredException extends RuntimeException {

    public AssistantNotConfiguredException(String message) {
        super(message);
    }
}
