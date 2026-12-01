package com.emanuelepaiano.amelielib.agent;

import java.util.List;

/**
 * ST1 (TST1.1): callback per la chiamata chat-completions in streaming.
 * Il provider richiama {@link #onToken} per ogni chunk di testo (delta)
 * e, se il modello ha richiesto delle chiamate tool, {@link #onToolCalls}
 * a fine flusso (gli argomenti sono accumulati dai vari chunk).
 */
public interface LlmStreamHandler {

    /** Chunk di testo (delta) della risposta del modello. */
    void onToken(String text);

    /** Chiamate tool richieste dal modello (solo se presenti nel flusso). */
    void onToolCalls(List<ChatMessage.ToolCall> toolCalls);
}
