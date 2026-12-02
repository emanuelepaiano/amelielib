package com.emanuelepaiano.amelielib.agent;

import com.emanuelepaiano.amelielib.dto.AssistantRequest;
import com.emanuelepaiano.amelielib.dto.AssistantResponse;
import com.emanuelepaiano.amelielib.exception.AssistantNotConfiguredException;
import com.emanuelepaiano.amelielib.exception.AssistantTimeoutException;
import com.emanuelepaiano.amelielib.exception.LlmProviderException;
import com.emanuelepaiano.amelielib.service.AdvancedSettingsService;
import com.emanuelepaiano.amelielib.service.AuthService.AuthenticatedUser;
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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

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
    // ST1 (TST1.2): i turni in streaming girano su un thread dedicato, così il
    // controller può restituire l'SseEmitter subito e i chunk arrivano man mano
    private final ExecutorService streamExecutor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "assistant-stream");
        t.setDaemon(true);
        return t;
    });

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
     * AG5 (TAG5.2): {@code user} è il chiamante autenticato — il registro
     * espone ed esegue il tool {@code send_email} solo per il ruolo ADMIN.
     *
     * @throws AssistantNotConfiguredException 503 se il provider non è configurato
     * @throws AssistantTimeoutException       504 se il limite di 60 s è superato
     */
    public AssistantResponse chat(AssistantRequest request, AuthenticatedUser user) {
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
            LlmResponse response = provider.chat(config, messages, toolRegistry.specs(user));
            if (response.toolCalls() != null && !response.toolCalls().isEmpty()) {
                messages.add(ChatMessage.assistant(response.content(), response.toolCalls()));
                for (ChatMessage.ToolCall call : response.toolCalls()) {
                    Map<String, Object> args = parseArguments(call.arguments());
                    String result = toolRegistry.execute(call.name(), args, user);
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

    /**
     * ST1 (TST1.2): turno di chat in streaming (SSE). La configurazione del
     * provider è validata in modo sincrono (503 prima dell'inizio dello
     * stream); il ciclo LLM ↔ tool gira su un thread di background e
     * consegna i chunk via {@code listener}.
     * AG5 (TAG5.2): {@code user} è il chiamante autenticato — il tool
     * {@code send_email} è esposto ed eseguito solo per il ruolo ADMIN.
     *
     * @throws AssistantNotConfiguredException 503 se il provider non è configurato
     */
    public void streamChat(AssistantRequest request, AuthenticatedUser user, AssistantStreamListener listener) {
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

        streamExecutor.execute(() -> runStream(config, conversationId, history, request.message(), messages, user, listener));
    }

    /**
     * ST1 (TST1.2): ciclo LLM ↔ tool in streaming — stesso limite di
     * {@link #chat} (max 5 iterazioni, timeout complessivo 60 s). I chunk
     * di testo vanno a {@code listener.onToken}, i tool eseguiti a
     * {@code listener.onAction}; a fine turno {@code listener.onDone}
     * (successo) oppure {@code listener.onError} (504/502/500).
     */
    private void runStream(LlmConfig config, String conversationId, Deque<ChatMessage> history,
                          String userMessage, List<ChatMessage> messages,
                          AuthenticatedUser user, AssistantStreamListener listener) {
        StringBuilder reply = new StringBuilder();
        List<String> actions = new ArrayList<>();
        long start = System.currentTimeMillis();
        boolean answered = false;
        try {
            for (int i = 0; i < MAX_ITERATIONS; i++) {
                if (System.currentTimeMillis() - start > TIMEOUT.toMillis()) {
                    throw new AssistantTimeoutException("Timeout della conversazione (limite 60 s).");
                }
                int actionsBefore = actions.size();
                provider.stream(config, messages, toolRegistry.specs(user), new LlmStreamHandler() {
                    @Override
                    public void onToken(String text) {
                        reply.append(text);
                        listener.onToken(text);
                    }

                    @Override
                    public void onToolCalls(List<ChatMessage.ToolCall> toolCalls) {
                        messages.add(ChatMessage.assistant(null, toolCalls));
                        for (ChatMessage.ToolCall call : toolCalls) {
                            Map<String, Object> args = parseArguments(call.arguments());
                            String result = toolRegistry.execute(call.name(), args, user);
                            messages.add(ChatMessage.tool(call.id(), result));
                            actions.add(call.name());
                            listener.onAction(call.name());
                        }
                    }
                });
                if (actions.size() == actionsBefore) {
                    answered = true;
                    break;
                }
            }
            if (!answered) {
                // MAX_ITERATIONS raggiunte senza risposta finale
                String fallback = "Ho raggiunto il limite di operazioni: riprova con una richiesta più semplice.";
                reply.append(fallback);
                listener.onToken(fallback);
            }
            String finalReply = reply.toString();
            synchronized (history) {
                history.addLast(ChatMessage.user(userMessage));
                history.addLast(ChatMessage.assistant(finalReply, null));
                while (history.size() > MAX_MESSAGES_PER_CONVERSATION) {
                    history.removeFirst();
                }
                evictIfNeeded();
            }
            listener.onDone(conversationId, actions);
        } catch (AssistantTimeoutException e) {
            listener.onError(504, e.getMessage());
        } catch (LlmProviderException e) {
            listener.onError(502, e.getMessage());
        } catch (Exception e) {
            listener.onError(500, "Errore interno imprevisto.");
        }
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
