package com.emanuelepaiano.amelielib.agent;

import java.util.List;

/**
 * AG3 (TAG3.1): messaggio della conversazione dell'assistente, nel formato
 * OpenAI chat-completions (role: system/user/assistant/tool).
 * {@code toolCallId} identifica il risultato di un tool (role=tool);
 * {@code toolCalls} contiene le chiamate funzione richieste dal modello
 * (role=assistant).
 * AG8 (TAG8.2): {@code parts} è la lista di parti di contenuto di un
 * messaggio utente con allegati (testo + immagini come data URL); quando è
 * presente, il provider serializza {@code content} come array di parti
 * (formato OpenAI multimodale) invece che come stringa.
 */
public record ChatMessage(
        String role,
        String content,
        String toolCallId,
        List<ToolCall> toolCalls,
        List<ContentPart> parts) {

    public static ChatMessage system(String content) {
        return new ChatMessage("system", content, null, null, null);
    }

    public static ChatMessage user(String content) {
        return new ChatMessage("user", content, null, null, null);
    }

    /** AG8 (TAG8.2): messaggio utente con parti di contenuto (testo + allegati). */
    public static ChatMessage userWithParts(List<ContentPart> parts) {
        return new ChatMessage("user", null, null, null, parts);
    }

    public static ChatMessage assistant(String content, List<ToolCall> toolCalls) {
        return new ChatMessage("assistant", content, null, toolCalls, null);
    }

    public static ChatMessage tool(String toolCallId, String content) {
        return new ChatMessage("tool", content, toolCallId, null, null);
    }

    /** Chiamata funzione richiesta dal modello (formato OpenAI {@code tool_calls}). */
    public record ToolCall(String id, String name, String arguments) {
    }

    /**
     * AG8 (TAG8.2): parte di contenuto di un messaggio utente multimodale.
     * {@code type} = {@code text} (testo, in {@code text}) o
     * {@code image_url} (immagine come data URL base64, in {@code url}).
     */
    public record ContentPart(String type, String text, String url) {

        public static ContentPart text(String text) {
            return new ContentPart("text", text, null);
        }

        public static ContentPart image(String dataUrl) {
            return new ContentPart("image_url", null, dataUrl);
        }
    }
}
