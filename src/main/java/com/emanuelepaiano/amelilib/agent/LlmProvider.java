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
}
