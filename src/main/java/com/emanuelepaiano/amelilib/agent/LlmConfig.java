package com.emanuelepaiano.amelielib.agent;

/**
 * AG3 (TAG3.1): configurazione del provider LLM per l'assistente in-app,
 * letta dalle impostazioni avanzate ({@code data/amelilib-advanced.json}).
 * Tutti e tre i campi sono opzionali: se ne manca anche uno l'assistente è
 * disabilitato (503). La chiave API non deve mai uscire in chiaro dall'API.
 */
public record LlmConfig(String baseUrl, String apiKey, String model) {

    /** Assistente abilitato solo se baseUrl, apiKey e model sono tutti impostati. */
    public boolean configured() {
        return notBlank(baseUrl) && notBlank(apiKey) && notBlank(model);
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
