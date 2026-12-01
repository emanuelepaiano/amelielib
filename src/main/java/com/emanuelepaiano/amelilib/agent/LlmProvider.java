package com.emanuelepaiano.amelielib.agent;

import java.util.List;

/**
 * AG3 (TAG3.1): astrazione del provider LLM — l'assistente parla col modello
 * attraverso questa interfaccia (TAG3.3: mockabile nei test).
 * Le implementazioni devono lanciare:
 * <ul>
 *   <li>{@link com.emanuelepaiano.amelielib.exception.AssistantTimeoutException}
 *       in caso di timeout (→ 504);</li>
 *   <li>{@link com.emanuelepaiano.amelielib.exception.LlmProviderException}
 *       in caso di errore del provider (→ 502).</li>
 * </ul>
 */
public interface LlmProvider {

    /**
     * Esegue una chiamata chat-completions con tool (function calling).
     *
     * @param config   configurazione del provider (baseUrl/apiKey/model)
     * @param messages storia della conversazione (system + user/assistant/tool)
     * @param tools    tool disponibili (formato OpenAI), può essere vuoto
     */
    LlmResponse chat(LlmConfig config, List<ChatMessage> messages, List<ToolSpec> tools);

    /**
     * ST1 (TST1.1): esegue una chiamata chat-completions in streaming
     * (SSE, {@code stream: true}). I chunk di testo sono consegnati via
     * {@link LlmStreamHandler#onToken}, le chiamate tool via
     * {@link LlmStreamHandler#onToolCalls}. Stesse eccezioni di
     * {@link #chat}: {@link com.emanuelepaiano.amelielib.exception.AssistantTimeoutException}
     * (→ 504) e {@link com.emanuelepaiano.amelielib.exception.LlmProviderException}
     * (→ 502).
     *
     * @param config   configurazione del provider (baseUrl/apiKey/model)
     * @param messages storia della conversazione (system + user/assistant/tool)
     * @param tools    tool disponibili (formato OpenAI), può essere vuoto
     * @param handler  callback per i chunk e le chiamate tool
     */
    void stream(LlmConfig config, List<ChatMessage> messages, List<ToolSpec> tools, LlmStreamHandler handler);
}
