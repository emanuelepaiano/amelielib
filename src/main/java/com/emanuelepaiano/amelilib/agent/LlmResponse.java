package com.emanuelepaiano.amelielib.agent;

import java.util.List;

/**
 * AG3 (TAG3.1): risposta del modello — oppure il testo finale ({@code content})
 * oppure una o più chiamate funzione da eseguire ({@code toolCalls}).
 */
public record LlmResponse(String content, List<ChatMessage.ToolCall> toolCalls) {
}
