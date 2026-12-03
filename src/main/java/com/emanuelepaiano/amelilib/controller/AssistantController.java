package com.emanuelepaiano.amelielib.controller;

import com.emanuelepaiano.amelielib.agent.AssistantService;
import com.emanuelepaiano.amelielib.agent.AssistantStreamListener;
import com.emanuelepaiano.amelielib.config.AuthFilter;
import com.emanuelepaiano.amelielib.dto.AssistantRequest;
import com.emanuelepaiano.amelielib.dto.AssistantResponse;
import com.emanuelepaiano.amelielib.dto.AttachmentResponse;
import com.emanuelepaiano.amelielib.dto.ConversationCreateRequest;
import com.emanuelepaiano.amelielib.dto.ConversationDetailResponse;
import com.emanuelepaiano.amelielib.dto.ConversationResponse;
import com.emanuelepaiano.amelielib.service.AssistantAttachmentService;
import com.emanuelepaiano.amelielib.service.AuthService.AuthenticatedUser;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;

/**
 * AG3 (TAG3.1): assistente AI in-app — disponibile a tutti i ruoli
 * autenticati (il guard dei ruoli si applica ai tool che il modello può
 * chiamare, non all'endpoint). Errori: 503 provider non configurato,
 * 502 errore del provider, 504 timeout (60 s).
 * ST1 (TST1.2): {@code POST /chat/stream} restituisce un flusso SSE con gli
 * eventi {@code token}, {@code action}, {@code done} e {@code error}.
 * AG5 (TAG5.2): il chiamante autenticato viene passato al servizio — il tool
 * {@code send_email} è esposto ed eseguito solo per il ruolo ADMIN.
 * AG6 (TAG6.1/TAG6.2): la storia della conversazione è persistita in database
 * e appartiene all'utente chiamante — {@code conversationId} sconosciuto o di
 * un altro utente → 404; {@code GET/POST/DELETE /conversations} gestisce le
 * conversazioni del chiamante.
 * AG8 (TAG8.1): allegati per conversazione (immagini/documenti da analizzare) —
 * {@code POST/GET/DELETE /conversations/{id}/attachments}; la delete della
 * conversazione elimina anche i file e le riga degli allegati (cascata).
 */
@RestController
@RequestMapping("/api/assistant")
@Tag(name = "Assistente", description = "Assistente AI in-app (AG3)")
public class AssistantController {

    /** ST1 (TST1.2): timeout dell'emitter SSE, ≥ il timeout dell'assistente (60 s). */
    private static final long STREAM_TIMEOUT_MS = 120_000L;

    private final AssistantService assistantService;
    private final AssistantAttachmentService attachmentService;
    private final ObjectMapper objectMapper;

    public AssistantController(AssistantService assistantService,
                              AssistantAttachmentService attachmentService,
                              ObjectMapper objectMapper) {
        this.assistantService = assistantService;
        this.attachmentService = attachmentService;
        this.objectMapper = objectMapper;
    }

    @PostMapping("/chat")
    @Operation(summary = "Chat con l'assistente AI",
            description = "body: message (obbligatorio) + conversationId (opzionale, per continuare una conversazione esistente) "
                    + "+ attachmentIds (opzionale, AG8: id degli allegati della conversazione da analizzare in questo turno). "
                    + "L'assistente usa i tool della libreria (libri/iscritti/prestiti/posizioni) via function calling "
                    + "(ciclo limitato: max 5 iterazioni, timeout 60 s). "
                    + "Risposta: reply (testo del modello), actions (tool eseguiti), conversationId. "
                    + "AG6: la storia della conversazione è persistita in database — conversationId assente crea una nuova "
                    + "conversazione (id UUID generato dal server), altrimenti deve essere una conversazione del chiamante "
                    + "(404 se sconosciuta o di un altro utente). "
                    + "AG8: gli allegati (caricati via POST /api/assistant/conversations/{id}/attachments) vanno al modello — "
                    + "le immagini come image_url (vision), i documenti come testo estratto (PDF/TXT/CSV/MD, max 20k caratteri); "
                    + "attachmentIds senza conversationId → 400, allegato sconosciuto o altrui → 404. "
                    + "503 se nessun provider LLM è configurato (Impostazioni → Avanzate), 502 su errore del provider, 504 su timeout. "
                    + "Tutti i ruoli autenticati; il tool send_email (AG5) è disponibile solo per il ruolo ADMIN.")
    public AssistantResponse chat(@Valid @RequestBody AssistantRequest request, HttpServletRequest httpRequest) {
        return assistantService.chat(request, currentUser(httpRequest));
    }

    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Chat con l'assistente AI in streaming (SSE)",
            description = "body: message (obbligatorio) + conversationId (opzionale, per continuare una conversazione esistente) "
                    + "+ attachmentIds (opzionale, AG8: id degli allegati della conversazione da analizzare in questo turno). "
                    + "Risposta: flusso Server-Sent Events (text/event-stream) con gli eventi: "
                    + "`token` ({\"text\": \"…\"}) per ogni chunk di testo, "
                    + "`action` ({\"tool\": \"…\"}) per ogni tool eseguito, "
                    + "`done` ({\"conversationId\": \"…\", \"actions\": […]}) a fine turno, "
                    + "`error` ({\"status\": 503|502|504, \"message\": \"…\"}) in caso di errore a metà flusso. "
                    + "503 (JSON, prima dell'inizio dello stream) se nessun provider LLM è configurato. "
                    + "AG6: la storia della conversazione è persistita in database — conversationId assente crea una nuova "
                    + "conversazione, altrimenti deve essere una conversazione del chiamante (404 JSON, prima dell'inizio dello stream). "
                    + "AG8: gli allegati vanno al modello come per /api/assistant/chat — immagini come image_url (vision), "
                    + "documenti come testo estratto; attachmentIds senza conversationId → 400, allegato sconosciuto o altrui → 404. "
                    + "Tutti i ruoli autenticati; il tool send_email (AG5) è disponibile solo per il ruolo ADMIN.")
    public SseEmitter chatStream(@Valid @RequestBody AssistantRequest request, HttpServletRequest httpRequest) {
        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
        emitter.onTimeout(emitter::complete);
        AssistantStreamListener listener = new AssistantStreamListener() {
            @Override
            public void onToken(String text) {
                sendEvent(emitter, "token", Map.of("text", text));
            }

            @Override
            public void onAction(String tool) {
                sendEvent(emitter, "action", Map.of("tool", tool));
            }

            @Override
            public void onDone(String conversationId, List<String> actions) {
                sendEvent(emitter, "done", Map.of("conversationId", conversationId, "actions", actions));
                emitter.complete();
            }

            @Override
            public void onError(int status, String message) {
                sendEvent(emitter, "error", Map.of("status", status, "message", message));
                emitter.complete();
            }
        };
        assistantService.streamChat(request, currentUser(httpRequest), listener);
        return emitter;
    }

    @GetMapping("/conversations")
    @Operation(summary = "Elenco delle conversazioni dell'assistente (AG6)",
            description = "Conversazioni del chiamante, ordinate per updatedAt decrescente (paginato: page/size). "
                    + "Ogni elemento: id, title (primo messaggio utente troncato), createdAt, updatedAt. "
                    + "Tutti i ruoli autenticati; sono visibili solo le conversazioni del chiamante.")
    public ResponseEntity<Page<ConversationResponse>> listConversations(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(assistantService.listConversations(currentUser(httpRequest), page, size));
    }

    @GetMapping("/conversations/{id}")
    @Operation(summary = "Dettaglio di una conversazione dell'assistente (AG6)",
            description = "Conversazione del chiamante con i messaggi (role: user/assistant). "
                    + "404 se l'id è sconosciuto o la conversazione non è del chiamante. "
                    + "Tutti i ruoli autenticati.")
    public ResponseEntity<ConversationDetailResponse> getConversation(
            @PathVariable String id, HttpServletRequest httpRequest) {
        return ResponseEntity.ok(assistantService.getConversation(id, currentUser(httpRequest)));
    }

    @PostMapping("/conversations")
    @Operation(summary = "Crea una nuova conversazione dell'assistente (AG6)",
            description = "Crea una conversazione del chiamante (id UUID generato dal server). "
                    + "body opzionale: title (max 200 caratteri; se assente viene impostato dal primo messaggio). "
                    + "201 con la conversazione creata. Tutti i ruoli autenticati.")
    public ResponseEntity<ConversationResponse> createConversation(
            @Valid @RequestBody(required = false) ConversationCreateRequest request,
            HttpServletRequest httpRequest) {
        String title = request == null ? null : request.title();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(assistantService.createConversation(title, currentUser(httpRequest)));
    }

    @DeleteMapping("/conversations/{id}")
    @Operation(summary = "Elimina una conversazione dell'assistente (AG6)",
            description = "Elimina la conversazione del chiamante (204). "
                    + "AG8: elimina anche i file e le riga degli allegati della conversazione (cascata). "
                    + "404 se l'id è sconosciuto o la conversazione non è del chiamante. "
                    + "Tutti i ruoli autenticati.")
    public ResponseEntity<Void> deleteConversation(
            @PathVariable String id, HttpServletRequest httpRequest) {
        assistantService.deleteConversation(id, currentUser(httpRequest));
        return ResponseEntity.noContent().build();
    }

    @PostMapping(value = "/conversations/{id}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Carica un allegato in una conversazione dell'assistente (AG8)",
            description = "Upload multipart (parte `file`) in una conversazione del chiamante. "
                    + "Tipi ammessi: immagini PNG/JPEG/WebP/GIF, documenti PDF/TXT/CSV/MD; max 5 MB. "
                    + "201 con i metadati dell'allegato (id, conversationId, filename, contentType, size, createdAt). "
                    + "400 se il file è vuoto, oversize o di tipo non supportato; 404 se la conversazione "
                    + "è sconosciuta o non è del chiamante. Tutti i ruoli autenticati.")
    public ResponseEntity<AttachmentResponse> uploadAttachment(
            @PathVariable String id,
            @RequestParam("file") MultipartFile file,
            HttpServletRequest httpRequest) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(attachmentService.upload(id, currentUser(httpRequest), file));
    }

    @GetMapping("/conversations/{id}/attachments")
    @Operation(summary = "Elenco degli allegati di una conversazione dell'assistente (AG8)",
            description = "Allegati di una conversazione del chiamante, in ordine cronologico. "
                    + "Ogni elemento: id, conversationId, filename, contentType, size, createdAt. "
                    + "404 se la conversazione è sconosciuta o non è del chiamante. Tutti i ruoli autenticati.")
    public ResponseEntity<List<AttachmentResponse>> listAttachments(
            @PathVariable String id, HttpServletRequest httpRequest) {
        return ResponseEntity.ok(attachmentService.list(id, currentUser(httpRequest)));
    }

    @DeleteMapping("/conversations/{id}/attachments/{attachmentId}")
    @Operation(summary = "Elimina un allegato di una conversazione dell'assistente (AG8)",
            description = "Elimina l'allegato (riga + file su disco) da una conversazione del chiamante (204). "
                    + "404 se la conversazione o l'allegato è sconosciuto o non è del chiamante. "
                    + "Tutti i ruoli autenticati.")
    public ResponseEntity<Void> deleteAttachment(
            @PathVariable String id,
            @PathVariable String attachmentId,
            HttpServletRequest httpRequest) {
        attachmentService.delete(id, attachmentId, currentUser(httpRequest));
        return ResponseEntity.noContent().build();
    }

    /** AG5 (TAG5.2): utente autenticato impostato da {@link AuthFilter} (FE9/AM2). */
    private static AuthenticatedUser currentUser(HttpServletRequest request) {
        return (AuthenticatedUser) request.getAttribute(AuthFilter.CURRENT_USER_ATTR);
    }

    /** Invia un evento SSE con payload JSON; client disconnesso → chiude l'emitter. */
    private void sendEvent(SseEmitter emitter, String name, Map<String, Object> payload) {
        try {
            emitter.send(SseEmitter.event().name(name)
                    .data(objectMapper.writeValueAsString(payload), MediaType.APPLICATION_JSON));
        } catch (Exception e) {
            emitter.completeWithError(e);
        }
    }
}
