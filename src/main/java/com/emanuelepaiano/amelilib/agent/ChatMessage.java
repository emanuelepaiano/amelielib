package com.emanuelepaiano.amelielib.agent;

import java.util.List;

/**
 * AG3 (TAG3.1): messaggio della conversazione dell'assistente, nel formato
 * OpenAI chat-completions (role: system/user/assistant/tool).
 * {@code toolCallId} identifica il risultato di un tool (role=tool);
 * {@code toolCalls} contiene le chiamate funzione richieste dal modello
 * (role=assistant).
 */
public record ChatMessage(
        String role,
        String content,
        String toolCallId,
        List<ToolCall> toolCalls) {

    public static ChatMessage system(String content) {
        return new ChatMessage("system", content, null, null);
    }

    public static ChatMessage user(String content) {
        return new ChatMessage("user", content, null, null);
    }

    public static ChatMessage assistant(String content, List<ToolCall> toolCalls) {
        return new ChatMessage("assistant", content, null, toolCalls);
    }

    public static ChatMessage tool(String toolCallId, String content) {
        return new ChatMessage("tool", content, toolCallId, null);
    }

    /** Chiamata funzione richiesta dal modello (formato OpenAI {@code tool_calls}). */
    public record ToolCall(String id, String name, String arguments) {
    }
}
