package com.emanuelepaiano.amelielib.agent;

import com.emanuelepaiano.amelielib.dto.AssistantRequest;
import com.emanuelepaiano.amelielib.dto.AssistantResponse;
import com.emanuelepaiano.amelielib.dto.ConversationDetailResponse;
import com.emanuelepaiano.amelielib.dto.ConversationMessageResponse;
import com.emanuelepaiano.amelielib.dto.ConversationResponse;
import com.emanuelepaiano.amelielib.exception.AssistantNotConfiguredException;
import com.emanuelepaiano.amelielib.exception.AssistantTimeoutException;
import com.emanuelepaiano.amelielib.exception.LlmProviderException;
import com.emanuelepaiano.amelielib.exception.ResourceNotFoundException;
import com.emanuelepaiano.amelielib.exception.BusinessException;
import com.emanuelepaiano.amelielib.model.AssistantAttachment;
import com.emanuelepaiano.amelielib.model.AssistantConversation;
import com.emanuelepaiano.amelielib.repository.AssistantConversationRepository;
import com.emanuelepaiano.amelielib.service.AdvancedSettingsService;
import com.emanuelepaiano.amelielib.service.AssistantAttachmentService;
import com.emanuelepaiano.amelielib.service.AuthService.AuthenticatedUser;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * AG3 (TAG3.1): assistente AI in-app.
 * Ciclo limitato: massimo 5 iterazioni (LLM ↔ tool) e timeout complessivo
 * di 60 s → 504.
 * AG6 (TAG6.1): la storia della conversazione è persistita in database
 * ({@link AssistantConversation}, una riga per conversazione, messaggi in
 * colonna JSON TEXT): il DB conserva lo storico completo, la finestra LLM
 * è gli ultimi 40 messaggi. La conversazione è creata al primo messaggio
 * (o esplicitamente via {@code POST /api/assistant/conversations}) e
 * appartiene all'utente chiamante: id sconosciuto o di un altro utente → 404.
 * La chiave API non è mai esposta: il provider è configurato dalle
 * impostazioni avanzate (solo ADMIN).
 */
@Service
public class AssistantService {

    private static final int MAX_ITERATIONS = 5;
    private static final Duration TIMEOUT = Duration.ofSeconds(60);
    // AG6: finestra LLM — il DB tiene lo storico completo, il modello vede gli ultimi 40 messaggi
    private static final int MAX_MESSAGES_PER_CONVERSATION = 40;
    // AG6: titolo = primo messaggio utente troncato (nessuna chiamata LLM aggiuntiva)
    private static final int TITLE_MAX_LENGTH = 100;

    private static final String SYSTEM_PROMPT =
            "Sei l'assistente di Amelielib, la libreria di Amelie. "
            + "Aiuti gli utenti a cercare libri, iscritti e prestiti e a gestire la libreria "
            + "usando gli strumenti a tua disposizione. "
            + "Rispondi in modo conciso e in italiano. "
            + "Quando esegui un'azione, descrivi brevemente cosa hai fatto. "
            // AG7 (TAG7.2): la SPA renderizza le risposte come markdown (GFM)
            + "Formatta la risposta in markdown: usa tabelle GFM per i dati tabellari, "
            + "elenchi puntati per le enumerazioni, il grassetto per i punti chiave e i "
            + "blocchi di codice per i nomi di campi o comandi. "
            // AG8 (TAG8.2): l'utente può allegare immagini e documenti da analizzare
            + "Se l'utente allega immagini o documenti, analizzali e rispondi in base "
            + "al loro contenuto.";

    private final LlmProvider provider;
    private final LibraryToolRegistry toolRegistry;
    private final AdvancedSettingsService settings;
    private final ObjectMapper objectMapper;
    private final AssistantConversationRepository conversationRepository;
    // AG8 (TAG8.1): cascata degli allegati alla delete della conversazione
    private final AssistantAttachmentService attachmentService;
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
                           ObjectMapper objectMapper,
                           AssistantConversationRepository conversationRepository,
                           AssistantAttachmentService attachmentService) {
        this.provider = provider;
        this.toolRegistry = toolRegistry;
        this.settings = settings;
        this.objectMapper = objectMapper;
        this.conversationRepository = conversationRepository;
        this.attachmentService = attachmentService;
    }

    /**
     * Esegue un turno di chat: il modello può richiamare i tool della
     * libreria (function calling) fino a produrre la risposta finale.
     * AG5 (TAG5.2): {@code user} è il chiamante autenticato — il registro
     * espone ed esegue il tool {@code send_email} solo per il ruolo ADMIN.
     * AG6 (TAG6.1): la conversazione è persistita in DB; {@code conversationId}
     * assente → nuova conversazione, altrimenti deve essere una conversazione
     * del chiamante (404 se sconosciuta o di un altro utente).
     *
     * @throws AssistantNotConfiguredException 503 se il provider non è configurato
     * @throws AssistantTimeoutException       504 se il limite di 60 s è superato
     * @throws ResourceNotFoundException       404 se la conversazione non è del chiamante
     */
    public AssistantResponse chat(AssistantRequest request, AuthenticatedUser user) {
        LlmConfig config = settings.llmConfig();
        if (!config.configured()) {
            throw new AssistantNotConfiguredException(
                    "Nessun provider LLM configurato: imposta baseUrl, apiKey e model in Impostazioni → Avanzate.");
        }

        AssistantConversation conversation = resolveConversation(request.conversationId(), user);

        List<ChatMessage> messages = new ArrayList<>();
        messages.add(ChatMessage.system(SYSTEM_PROMPT));
        messages.addAll(lastMessages(conversation.getMessages(), MAX_MESSAGES_PER_CONVERSATION));
        messages.add(buildUserMessage(request, conversation, user));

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

        persistTurn(conversation, request.message(), reply);

        return new AssistantResponse(reply, actions, conversation.getId());
    }

    /**
     * ST1 (TST1.2): turno di chat in streaming (SSE). La configurazione del
     * provider è validata in modo sincrono (503 prima dell'inizio dello
     * stream); il ciclo LLM ↔ tool gira su un thread di background e
     * consegna i chunk via {@code listener}.
     * AG5 (TAG5.2): {@code user} è il chiamante autenticato — il tool
     * {@code send_email} è esposto ed eseguito solo per il ruolo ADMIN.
     * AG6 (TAG6.1): la conversazione è risolta sul thread del controller
     * (404 JSON prima dell'inizio dello stream) e il turno è persistito
     * come per la chat bloccante.
     *
     * @throws AssistantNotConfiguredException 503 se il provider non è configurato
     * @throws ResourceNotFoundException       404 se la conversazione non è del chiamante
     */
    public void streamChat(AssistantRequest request, AuthenticatedUser user, AssistantStreamListener listener) {
        LlmConfig config = settings.llmConfig();
        if (!config.configured()) {
            throw new AssistantNotConfiguredException(
                    "Nessun provider LLM configurato: imposta baseUrl, apiKey e model in Impostazioni → Avanzate.");
        }

        AssistantConversation conversation = resolveConversation(request.conversationId(), user);

        List<ChatMessage> messages = new ArrayList<>();
        messages.add(ChatMessage.system(SYSTEM_PROMPT));
        messages.addAll(lastMessages(conversation.getMessages(), MAX_MESSAGES_PER_CONVERSATION));
        messages.add(buildUserMessage(request, conversation, user));

        streamExecutor.execute(() -> runStream(config, conversation, request.message(), messages, user, listener));
    }

    /**
     * AG6 (TAG6.2): conversazioni del chiamante, ordinate per updatedAt
     * decrescente (paginato).
     */
    public Page<ConversationResponse> listConversations(AuthenticatedUser user, int page, int size) {
        return conversationRepository
                .findByUserIdOrderByUpdatedAtDesc(user.id(), PageRequest.of(page, size))
                .map(this::toSummary);
    }

    /**
     * AG6 (TAG6.2): conversazione del chiamante con i messaggi.
     *
     * @throws ResourceNotFoundException 404 se l'id è sconosciuto o la conversazione non è del chiamante
     */
    public ConversationDetailResponse getConversation(String id, AuthenticatedUser user) {
        AssistantConversation conversation = conversationRepository.findByIdAndUserId(id, user.id())
                .orElseThrow(() -> new ResourceNotFoundException("Conversazione non trovata"));
        return toDetail(conversation);
    }

    /**
     * AG6 (TAG6.2): elimina la conversazione del chiamante.
     * AG8 (TAG8.1): cascata — elimina anche i file e le riga degli allegati.
     *
     * @throws ResourceNotFoundException 404 se l'id è sconosciuto o la conversazione non è del chiamante
     */
    @Transactional
    public void deleteConversation(String id, AuthenticatedUser user) {
        AssistantConversation conversation = conversationRepository.findByIdAndUserId(id, user.id())
                .orElseThrow(() -> new ResourceNotFoundException("Conversazione non trovata"));
        attachmentService.deleteAllForConversation(id);
        conversationRepository.delete(conversation);
    }

    /**
     * AG6 (TAG6.2): crea una nuova conversazione del chiamante.
     * Il titolo è opzionale: se assente viene impostato dal primo messaggio.
     */
    @Transactional
    public ConversationResponse createConversation(String title, AuthenticatedUser user) {
        AssistantConversation conversation = newConversation(user);
        if (title != null && !title.isBlank()) {
            conversation.setTitle(truncateTitle(title));
        }
        conversationRepository.save(conversation);
        return toSummary(conversation);
    }

    /**
     * AG6 (TAG6.1): risolve la conversazione del turno — nuova se l'id è
     * assente, altrimenti la conversazione del chiamante (404 se sconosciuta
     * o di un altro utente).
     */
    private AssistantConversation resolveConversation(String conversationId, AuthenticatedUser user) {
        if (conversationId == null || conversationId.isBlank()) {
            return newConversation(user);
        }
        return conversationRepository.findByIdAndUserId(conversationId, user.id())
                .orElseThrow(() -> new ResourceNotFoundException("Conversazione non trovata"));
    }

    /**
     * AG8 (TAG8.2): costruisce il messaggio utente del turno per il modello.
     * Senza allegati è il semplice testo; con allegati diventa una lista di
     * parti di contenuto — il testo del messaggio più, per ogni allegato,
     * l'immagine come data URL (vision) o il testo estratto dal documento.
     * Lo storico persistito in DB resta il solo testo (no base64 nel DB).
     *
     * @throws BusinessException         400 se gli allegati sono richiesti senza conversazione
     * @throws ResourceNotFoundException 404 se la conversazione o un allegato non è del chiamante
     */
    private ChatMessage buildUserMessage(AssistantRequest request, AssistantConversation conversation, AuthenticatedUser user) {
        List<String> attachmentIds = request.attachmentIds();
        if (attachmentIds == null || attachmentIds.isEmpty()) {
            return ChatMessage.user(request.message());
        }
        if (request.conversationId() == null || request.conversationId().isBlank()) {
            throw new BusinessException("Gli allegati richiedono una conversazione esistente");
        }
        List<AssistantAttachment> attachments =
                attachmentService.resolveForChat(conversation.getId(), user, attachmentIds);
        List<ChatMessage.ContentPart> parts = new ArrayList<>();
        parts.add(ChatMessage.ContentPart.text(request.message()));
        for (AssistantAttachment attachment : attachments) {
            if (attachment.getContentType().startsWith("image/")) {
                parts.add(ChatMessage.ContentPart.image(attachmentService.imageDataUrl(attachment)));
            } else {
                String text = attachmentService.extractText(attachment);
                parts.add(ChatMessage.ContentPart.text(
                        "Allegato: " + attachment.getFilename() + "\n" + text));
            }
        }
        return ChatMessage.userWithParts(parts);
    }

    private AssistantConversation newConversation(AuthenticatedUser user) {
        return new AssistantConversation(UUID.randomUUID().toString(), user.id(), LocalDateTime.now());
    }

    /**
     * AG6 (TAG6.1): finestra LLM — gli ultimi {@code limit} messaggi dello
     * storico completo (il DB conserva tutto).
     */
    private static List<ChatMessage> lastMessages(List<ChatMessage> history, int limit) {
        if (history.size() <= limit) {
            return new ArrayList<>(history);
        }
        return new ArrayList<>(history.subList(history.size() - limit, history.size()));
    }

    /**
     * AG6 (TAG6.1): persiste il turno completato — il DB conserva lo storico
     * completo (coppie user/assistant; i messaggi tool restano effimeri).
     * Il titolo è il primo messaggio utente troncato (nessuna chiamata LLM).
     */
    private void persistTurn(AssistantConversation conversation, String userMessage, String reply) {
        conversation.getMessages().add(ChatMessage.user(userMessage));
        conversation.getMessages().add(ChatMessage.assistant(reply, null));
        if (conversation.getTitle() == null) {
            conversation.setTitle(truncateTitle(userMessage));
        }
        conversation.setUpdatedAt(LocalDateTime.now());
        conversationRepository.save(conversation);
    }

    /** AG6 (TAG6.1): titolo = messaggio troncato a {@link #TITLE_MAX_LENGTH} caratteri. */
    private static String truncateTitle(String text) {
        String trimmed = text.trim();
        return trimmed.length() <= TITLE_MAX_LENGTH ? trimmed : trimmed.substring(0, TITLE_MAX_LENGTH);
    }

    private ConversationResponse toSummary(AssistantConversation conversation) {
        return new ConversationResponse(conversation.getId(), conversation.getTitle(),
                conversation.getCreatedAt(), conversation.getUpdatedAt());
    }

    private ConversationDetailResponse toDetail(AssistantConversation conversation) {
        List<ConversationMessageResponse> messages = conversation.getMessages().stream()
                .map(m -> new ConversationMessageResponse(m.role(), m.content()))
                .toList();
        return new ConversationDetailResponse(conversation.getId(), conversation.getTitle(),
                conversation.getCreatedAt(), conversation.getUpdatedAt(), messages);
    }

    /**
     * ST1 (TST1.2): ciclo LLM ↔ tool in streaming — stesso limite di
     * {@link #chat} (max 5 iterazioni, timeout complessivo 60 s). I chunk
     * di testo vanno a {@code listener.onToken}, i tool eseguiti a
     * {@code listener.onAction}; a fine turno {@code listener.onDone}
     * (successo) oppure {@code listener.onError} (504/502/500).
     * AG6 (TAG6.1): al termine il turno è persistito come per la chat bloccante.
     */
    private void runStream(LlmConfig config, AssistantConversation conversation,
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
            persistTurn(conversation, userMessage, finalReply);
            listener.onDone(conversation.getId(), actions);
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
}
