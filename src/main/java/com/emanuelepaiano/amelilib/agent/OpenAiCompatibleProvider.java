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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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

    /** Messaggio nel formato OpenAI chat-completions. */
    private Map<String, Object> toMessage(ChatMessage m) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("role", m.role());
        if (m.content() != null) {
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
