package com.emanuelepaiano.amelielib.agent;

import java.util.List;

/**
 * ST1 (TST1.2): callback per il turno di chat in streaming dell'assistente.
 * Il servizio richiama i callback in quest'ordine: {@link #onToken} per ogni
 * chunk di testo, {@link #onAction} per ogni tool eseguito, e infine
 * {@link #onDone} (successo) oppure {@link #onError} (fallimento a metà
 * flusso, con lo status HTTP che l'errore avrebbe restituito: 503/502/504).
 */
public interface AssistantStreamListener {

    /** Chunk di testo della risposta dell'assistente. */
    void onToken(String text);

    /** Tool eseguito dall'assistente (per trasparenza, come in {@code actions}). */
    void onAction(String tool);

    /** Fine del turno: {@code conversationId} + tool eseguiti. */
    void onDone(String conversationId, List<String> actions);

    /** Fallimento durante lo streaming: status HTTP + messaggio. */
    void onError(int status, String message);
}
