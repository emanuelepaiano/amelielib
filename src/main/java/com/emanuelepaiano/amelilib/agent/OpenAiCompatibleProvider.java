package com.emanuelepaiano.amelielib.agent;

import com.emanuelepaiano.amelielib.exception.AssistantTimeoutException;
import com.emanuelepaiano.amelielib.exception.LlmProviderException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * AG3 (TAG3.1): provider LLM compatibile OpenAI (chat completions + tool).
 * Funziona con qualsiasi endpoint che esponga l'API OpenAI: OpenAI,
 * Ollama ({@code http://localhost:11434/v1}), LM Studio, vLLM, Groq,
 * OpenRouter. La chiave API è usata solo lato server (mai restituita in
 * chiaro dall'API). Timeout di lettura 60 s → {@link AssistantTimeoutException}
 * (504); errori HTTP/risposta non valida → {@link LlmProviderException} (502).
 */
@Component
public class OpenAiCompatibleProvider implements LlmProvider {

    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int READ_TIMEOUT_MS = 60_000; // TAG3.1: timeout chiamata LLM → 504

    private final RestClient client;
    private final ObjectMapper objectMapper;

    public OpenAiCompatibleProvider(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(CONNECT_TIMEOUT_MS);
        factory.setReadTimeout(READ_TIMEOUT_MS);
        this.client = RestClient.builder().requestFactory(factory).build();
    }

    @Override
    public LlmResponse chat(LlmConfig config, List<ChatMessage> messages, List<ToolSpec> tools) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", config.model());
        payload.put("messages", messages.stream().map(this::toMessage).toList());
        if (tools != null && !tools.isEmpty()) {
            payload.put("tools", tools.stream().map(this::toTool).toList());
            payload.put("tool_choice", "auto");
        }

        String body;
        try {
            body = client.post()
                    .uri(config.baseUrl().replaceAll("/+$", "") + "/chat/completions")
                    .header("Authorization", "Bearer " + config.apiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(objectMapper.writeValueAsString(payload))
                    .retrieve()
                    .body(String.class);
        } catch (ResourceAccessException e) {
            // Timeout di rete / connessione rifiutata → 504 (TAG3.1)
            throw new AssistantTimeoutException("Timeout della chiamata al provider LLM.");
        } catch (RestClientResponseException e) {
            throw new LlmProviderException("Errore del provider LLM (HTTP " + e.getStatusCode().value() + ").");
        } catch (Exception e) {
            throw new LlmProviderException("Errore del provider LLM: " + e.getMessage());
        }

        JsonNode root;
        try {
            root = objectMapper.readTree(body);
        } catch (Exception e) {
            throw new LlmProviderException("Risposta non valida dal provider LLM.");
        }

        JsonNode message = root.path("choices").path(0).path("message");
        String content = message.path("content").asText(null);
        List<ChatMessage.ToolCall> toolCalls = new ArrayList<>();
        for (JsonNode tc : message.path("tool_calls")) {
            JsonNode fn = tc.path("function");
            toolCalls.add(new ChatMessage.ToolCall(
                    tc.path("id").asText(null),
                    fn.path("name").asText(null),
                    fn.path("arguments").asText(null)));
        }
        return new LlmResponse(content, toolCalls);
    }

    /**
     * ST1 (TST1.1): chat completions in streaming (SSE, {@code stream: true}).
     * Ogni riga {@code data: {...}} è un chunk: {@code choices[0].delta.content}
     * → {@link LlmStreamHandler#onToken}, i delta {@code tool_calls} sono
     * accumulati per indice (gli argomenti arrivano a pezzi) e consegnati
     * via {@link LlmStreamHandler#onToolCalls} a fine flusso ({@code [DONE]}).
     * Stessa mappatura errori di {@link #chat}: timeout/interruzione → 504,
     * HTTP non 2xx / chunk non valido → 502.
     */
    @Override
    public void stream(LlmConfig config, List<ChatMessage> messages, List<ToolSpec> tools, LlmStreamHandler handler) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", config.model());
        payload.put("messages", messages.stream().map(this::toMessage).toList());
        payload.put("stream", true);
        if (tools != null && !tools.isEmpty()) {
            payload.put("tools", tools.stream().map(this::toTool).toList());
            payload.put("tool_choice", "auto");
        }

        // Il flusso SSE non è deserializzabile come InputStream: uso exchange()
        // per leggere il corpo grezzo della risposta
        try {
            client.post()
                    .uri(config.baseUrl().replaceAll("/+$", "") + "/chat/completions")
                    .header("Authorization", "Bearer " + config.apiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.TEXT_EVENT_STREAM)
                    .body(objectMapper.writeValueAsString(payload))
                    .exchange((request, response) -> {
                        if (!response.getStatusCode().is2xxSuccessful()) {
                            throw new LlmProviderException("Errore del provider LLM (HTTP " + response.getStatusCode().value() + ").");
                        }
                        readSseStream(response.getBody(), handler);
                        return null;
                    });
        } catch (ResourceAccessException e) {
            // Timeout di rete / connessione rifiutata → 504 (TAG3.1)
            throw new AssistantTimeoutException("Timeout della chiamata al provider LLM.");
        } catch (AssistantTimeoutException e) {
            throw e; // timeout a metà flusso → resta 504
        } catch (LlmProviderException e) {
            throw e; // HTTP non 2xx / chunk non valido → resta 502
        } catch (IOException e) {
            throw new AssistantTimeoutException("Timeout della chiamata al provider LLM.");
        } catch (Exception e) {
            throw new LlmProviderException("Errore del provider LLM: " + e.getMessage());
        }
    }

    /**
     * Legge il flusso SSE del provider: ogni riga {@code data: {...}} è un
     * chunk con {@code choices[0].delta} — il testo va a
     * {@link LlmStreamHandler#onToken}, le tool call (frammentate su più
     * chunk) sono accumulate per indice e consegnate via
     * {@link LlmStreamHandler#onToolCalls} a fine flusso ({@code [DONE]}).
     */
    private void readSseStream(InputStream in, LlmStreamHandler handler) {
        // Le tool call arrivano frammentate su più chunk: accumulo per indice
        Map<Integer, ToolCallAccumulator> pending = new TreeMap<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.startsWith("data:")) {
                    continue; // righe vuote, commenti (keep-alive), ecc.
                }
                String data = line.substring("data:".length()).trim();
                if ("[DONE]".equals(data)) {
                    break;
                }
                JsonNode chunk;
                try {
                    chunk = objectMapper.readTree(data);
                } catch (Exception e) {
                    throw new LlmProviderException("Risposta non valida dal provider LLM.");
                }
                JsonNode delta = chunk.path("choices").path(0).path("delta");
                String content = delta.path("content").asText(null);
                if (content != null && !content.isEmpty()) {
                    handler.onToken(content);
                }
                for (JsonNode tc : delta.path("tool_calls")) {
                    ToolCallAccumulator acc = pending.computeIfAbsent(tc.path("index").asInt(0), k -> new ToolCallAccumulator());
                    String id = tc.path("id").asText(null);
                    if (id != null) {
                        acc.id = id;
                    }
                    String name = tc.path("function").path("name").asText(null);
                    if (name != null) {
                        acc.name = name;
                    }
                    acc.arguments += tc.path("function").path("arguments").asText("");
                }
            }
        } catch (IOException e) {
            // Connessione interrotta a metà flusso → 504
            throw new AssistantTimeoutException("Timeout della chiamata al provider LLM.");
        }

        if (!pending.isEmpty()) {
            List<ChatMessage.ToolCall> calls = pending.values().stream()
                    .map(acc -> new ChatMessage.ToolCall(acc.id, acc.name,
                            acc.arguments.isEmpty() ? null : acc.arguments))
                    .toList();
            handler.onToolCalls(calls);
        }
    }

    /** Accumulatore dei delta di una tool call (id/name nel primo chunk, argomenti su più chunk). */
    private static final class ToolCallAccumulator {
        String id;
        String name;
        String arguments = "";
    }

    /**
     * Messaggio nel formato OpenAI chat-completions.
     * AG8 (TAG8.2): se il messaggio ha parti di contenuto (allegati),
     * {@code content} è serializzato come array di parti multimodali
     * ({@code {"type":"text",...}} / {@code {"type":"image_url","image_url":{"url":...}}}).
     */
    private Map<String, Object> toMessage(ChatMessage m) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("role", m.role());
        if (m.parts() != null && !m.parts().isEmpty()) {
            out.put("content", m.parts().stream().map(p -> {
                Map<String, Object> part = new LinkedHashMap<>();
                part.put("type", p.type());
                if ("image_url".equals(p.type())) {
                    part.put("image_url", Map.of("url", p.url()));
                } else {
                    part.put("text", p.text());
                }
                return part;
            }).toList());
        } else if (m.content() != null) {
            out.put("content", m.content());
        }
        if (m.toolCallId() != null) {
            out.put("tool_call_id", m.toolCallId());
        }
        if (m.toolCalls() != null && !m.toolCalls().isEmpty()) {
            out.put("tool_calls", m.toolCalls().stream().map(tc -> {
                Map<String, Object> fn = new LinkedHashMap<>();
                fn.put("name", tc.name());
                fn.put("arguments", tc.arguments() == null ? "" : tc.arguments());
                Map<String, Object> t = new LinkedHashMap<>();
                t.put("id", tc.id());
                t.put("type", "function");
                t.put("function", fn);
                return t;
            }).toList());
        }
        return out;
    }

    /** Tool nel formato OpenAI ({@code {"type": "function", "function": {...}}}). */
    private Map<String, Object> toTool(ToolSpec spec) {
        Map<String, Object> fn = new LinkedHashMap<>();
        fn.put("name", spec.name());
        fn.put("description", spec.description() == null ? "" : spec.description());
        fn.put("parameters", spec.parameters() == null
                ? Map.of("type", "object", "properties", Map.of())
                : spec.parameters());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("type", "function");
        out.put("function", fn);
        return out;
    }
}
