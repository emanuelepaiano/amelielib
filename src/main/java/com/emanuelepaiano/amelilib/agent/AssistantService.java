package com.emanuelepaiano.amelielib.agent;

import com.emanuelepaiano.amelielib.dto.AssistantRequest;
import com.emanuelepaiano.amelielib.dto.AssistantResponse;
import com.emanuelepaiano.amelielib.exception.AssistantNotConfiguredException;
import com.emanuelepaiano.amelielib.exception.AssistantTimeoutException;
import com.emanuelepaiano.amelielib.service.AdvancedSettingsService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * AG3 (TAG3.1): assistente AI in-app.
 * Ciclo limitato: massimo 5 iterazioni (LLM ↔ tool) e timeout complessivo
 * di 60 s → 504. La storia della conversazione è conservata in memoria,
 * indicizzata per {@code conversationId} (limiti: 40 messaggi per
 * conversazione, 500 conversazioni). La chiave API non è mai esposta:
 * il provider è configurato dalle impostazioni avanzate (solo ADMIN).
 */
@Service
public class AssistantService {

    private static final int MAX_ITERATIONS = 5;
    private static final Duration TIMEOUT = Duration.ofSeconds(60);
    private static final int MAX_MESSAGES_PER_CONVERSATION = 40;
    private static final int MAX_CONVERSATIONS = 500;

    private static final String SYSTEM_PROMPT =
            "Sei l'assistente di Amelielib, la libreria di Amelie. "
            + "Aiuti gli utenti a cercare libri, iscritti e prestiti e a gestire la libreria "
            + "usando gli strumenti a tua disposizione. "
            + "Rispondi in modo conciso e in italiano. "
            + "Quando esegui un'azione, descrivi brevemente cosa hai fatto.";

    private final LlmProvider provider;
    private final LibraryToolRegistry toolRegistry;
    private final AdvancedSettingsService settings;
    private final ObjectMapper objectMapper;
    private final Map<String, Deque<ChatMessage>> conversations = new ConcurrentHashMap<>();

    public AssistantService(LlmProvider provider,
                           LibraryToolRegistry toolRegistry,
                           AdvancedSettingsService settings,
                           ObjectMapper objectMapper) {
        this.provider = provider;
        this.toolRegistry = toolRegistry;
        this.settings = settings;
        this.objectMapper = objectMapper;
    }

    /**
     * Esegue un turno di chat: il modello può richiamare i tool della
     * libreria (function calling) fino a produrre la risposta finale.
     *
     * @throws AssistantNotConfiguredException 503 se il provider non è configurato
     * @throws AssistantTimeoutException       504 se il limite di 60 s è superato
     */
    public AssistantResponse chat(AssistantRequest request) {
        LlmConfig config = settings.llmConfig();
        if (!config.configured()) {
            throw new AssistantNotConfiguredException(
                    "Nessun provider LLM configurato: imposta baseUrl, apiKey e model in Impostazioni → Avanzate.");
        }

        String conversationId = request.conversationId() == null || request.conversationId().isBlank()
                ? UUID.randomUUID().toString()
                : request.conversationId();
        Deque<ChatMessage> history = conversations.computeIfAbsent(conversationId, k -> new ArrayDeque<>());

        List<ChatMessage> messages = new ArrayList<>();
        messages.add(ChatMessage.system(SYSTEM_PROMPT));
        synchronized (history) {
            messages.addAll(history);
        }
        messages.add(ChatMessage.user(request.message()));

        List<String> actions = new ArrayList<>();
        long start = System.currentTimeMillis();
        String reply = null;

        for (int i = 0; i < MAX_ITERATIONS; i++) {
            if (System.currentTimeMillis() - start > TIMEOUT.toMillis()) {
                throw new AssistantTimeoutException("Timeout della conversazione (limite 60 s).");
            }
            LlmResponse response = provider.chat(config, messages, toolRegistry.specs());
            if (response.toolCalls() != null && !response.toolCalls().isEmpty()) {
                messages.add(ChatMessage.assistant(response.content(), response.toolCalls()));
                for (ChatMessage.ToolCall call : response.toolCalls()) {
                    Map<String, Object> args = parseArguments(call.arguments());
                    String result = toolRegistry.execute(call.name(), args);
                    messages.add(ChatMessage.tool(call.id(), result));
                    actions.add(call.name());
                }
            } else {
                reply = response.content() == null ? "" : response.content();
                break;
            }
        }

        if (reply == null) {
            // MAX_ITERATIONS raggiunte senza risposta finale
            reply = "Ho raggiunto il limite di operazioni: riprova con una richiesta più semplice.";
        }

        synchronized (history) {
            history.addLast(ChatMessage.user(request.message()));
            history.addLast(ChatMessage.assistant(reply, null));
            while (history.size() > MAX_MESSAGES_PER_CONVERSATION) {
                history.removeFirst();
            }
            evictIfNeeded();
        }

        return new AssistantResponse(reply, actions, conversationId);
    }

    /** Argumenti JSON del tool richiesti dal modello; non validi → vuoti
     *  (il tool risponde con un errore che il modello può auto-correggere). */
    private Map<String, Object> parseArguments(String arguments) {
        if (arguments == null || arguments.isBlank()) {
            return Map.of();
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> map = objectMapper.readValue(arguments, Map.class);
            return map;
        } catch (Exception e) {
            return Map.of();
        }
    }

    /** Evita la crescita illimitata delle conversazioni in memoria. */
    private void evictIfNeeded() {
        int toRemove = conversations.size() - MAX_CONVERSATIONS;
        if (toRemove <= 0) {
            return;
        }
        var it = conversations.keySet().iterator();
        while (toRemove-- > 0 && it.hasNext()) {
            it.next();
            it.remove();
        }
    }
}
