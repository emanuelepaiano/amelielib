package com.emanuelepaiano.amelielib.agent;

import com.emanuelepaiano.amelielib.dto.AdvancedSettingsRequest;
import com.emanuelepaiano.amelielib.dto.AssistantRequest;
import com.emanuelepaiano.amelielib.dto.AssistantResponse;
import com.emanuelepaiano.amelielib.dto.ConversationDetailResponse;
import com.emanuelepaiano.amelielib.dto.ConversationResponse;
import com.emanuelepaiano.amelielib.exception.AssistantNotConfiguredException;
import com.emanuelepaiano.amelielib.exception.AssistantTimeoutException;
import com.emanuelepaiano.amelielib.exception.BusinessException;
import com.emanuelepaiano.amelielib.exception.LlmProviderException;
import com.emanuelepaiano.amelielib.exception.ResourceNotFoundException;
import com.emanuelepaiano.amelielib.model.AssistantAttachment;
import com.emanuelepaiano.amelielib.model.AssistantConversation;
import com.emanuelepaiano.amelielib.model.Role;
import com.emanuelepaiano.amelielib.repository.AssistantAttachmentRepository;
import com.emanuelepaiano.amelielib.repository.AssistantConversationRepository;
import com.emanuelepaiano.amelielib.service.AdvancedSettingsService;
import com.emanuelepaiano.amelielib.service.AssistantAttachmentService;
import com.emanuelepaiano.amelielib.service.AuthService.AuthenticatedUser;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageImpl;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AG3 (TAG3.3): unit test di {@link AssistantService} con fakes a mano
 * (nessuna libreria di mock): 503 senza provider configurato, round-trip
 * tool call, limite di 5 iterazioni, propagazione degli errori del provider
 * (502/504), storico multi-turno, argomenti tool non JSON → argomenti vuoti.
 * AG6 (TAG6.1/TAG6.2): persistenza della conversazione in DB (repository
 * mockato con store in memoria), finestra LLM degli ultimi 40 messaggi,
 * guard di proprietà (404), CRUD conversazioni.
 */
class AssistantServiceTest {

    /** AG5 (TAG5.2): chiamante di test con ruolo ADMIN. */
    private static final AuthenticatedUser ADMIN = new AuthenticatedUser(1L, "admin", Role.ADMIN);

    @TempDir
    Path tempDir;

    private AdvancedSettingsService settings;
    private AssistantService service;
    private ScriptedProvider provider;
    private FakeToolRegistry toolRegistry;
    private AssistantConversationRepository conversationRepository;
    /** AG8 (TAG8.1): repository allegati mockato + servizio reale (cascata alla delete). */
    private AssistantAttachmentRepository attachmentRepository;
    private AssistantAttachmentService attachmentService;
    /** AG6: store in memoria dietro il repository mockato. */
    private final Map<String, AssistantConversation> store = new HashMap<>();

    @BeforeEach
    void setUp() {
        settings = new AdvancedSettingsService(new ObjectMapper(),
                tempDir.resolve("amelilib-advanced.json").toString(), new StandardEnvironment());
        provider = new ScriptedProvider();
        toolRegistry = new FakeToolRegistry();
        store.clear();
        conversationRepository = mock(AssistantConversationRepository.class);
        when(conversationRepository.findByIdAndUserId(anyString(), anyLong()))
                .thenAnswer(inv -> {
                    AssistantConversation c = store.get(inv.getArgument(0));
                    return (c != null && c.getUserId().equals(inv.getArgument(1)))
                            ? Optional.of(c) : Optional.empty();
                });
        when(conversationRepository.save(any(AssistantConversation.class)))
                .thenAnswer(inv -> {
                    AssistantConversation c = inv.getArgument(0);
                    store.put(c.getId(), c);
                    return c;
                });
        doAnswer(inv -> {
                    AssistantConversation c = inv.getArgument(0);
                    store.remove(c.getId());
                    return null;
                }).when(conversationRepository).delete(any(AssistantConversation.class));
        when(conversationRepository.findByUserIdOrderByUpdatedAtDesc(anyLong(), any(Pageable.class)))
                .thenAnswer(inv -> {
                    Long userId = inv.getArgument(0);
                    Pageable pageable = inv.getArgument(1);
                    List<AssistantConversation> all = store.values().stream()
                            .filter(c -> c.getUserId().equals(userId))
                            .sorted(Comparator.comparing(AssistantConversation::getUpdatedAt).reversed())
                            .toList();
                    int from = (int) (pageable.getPageNumber() * pageable.getPageSize());
                    List<AssistantConversation> content = from < all.size()
                            ? all.subList(from, Math.min(all.size(), from + pageable.getPageSize()))
                            : List.of();
                    return new PageImpl<>(content, pageable, all.size());
                });
        attachmentRepository = mock(AssistantAttachmentRepository.class);
        attachmentService = new AssistantAttachmentService(conversationRepository, attachmentRepository,
                tempDir.resolve("attachments").toString());
        service = new AssistantService(provider, toolRegistry, settings, new ObjectMapper(),
                conversationRepository, attachmentService);
    }

    private void configureProvider() {
        settings.save(new AdvancedSettingsRequest(14, null, null, null, null, null,
                "http://localhost:11434/v1", "sk-test", "test-model", null, null, null, null, null, null, null, null, null));
    }

    // TAG3.3: nessun provider configurato → 503
    @Test
    void chatSenzaProvider_lanciaAssistantNotConfiguredException() {
        assertThatThrownBy(() -> service.chat(new AssistantRequest("Ciao", null), ADMIN))
                .isInstanceOf(AssistantNotConfiguredException.class)
                .hasMessageContaining("Nessun provider LLM configurato");
    }

    // TAG3.3: risposta diretta senza tool → reply + conversationId generato
    @Test
    void chatRispostaDiretta_restituisceReplyEConversationId() {
        configureProvider();
        provider.enqueue(new LlmResponse("Ci sono 3 libri.", null));

        AssistantResponse response = service.chat(new AssistantRequest("Quanti libri?", null), ADMIN);

        assertThat(response.reply()).isEqualTo("Ci sono 3 libri.");
        assertThat(response.actions()).isEmpty();
        assertThat(response.conversationId()).isNotBlank();
    }

    // TAG3.3: round-trip tool call — il tool viene eseguito e riportato in actions
    @Test
    void chatConToolCall_esegueIlToolERitornaLeAzioni() {
        configureProvider();
        provider.enqueue(new LlmResponse(null,
                List.of(new ChatMessage.ToolCall("call_1", "list_books", "{}"))),
                new LlmResponse("Fatto: 0 libri.", null));
        toolRegistry.result = "{\"totalElements\":0}";

        AssistantResponse response = service.chat(new AssistantRequest("Quanti libri?", null), ADMIN);

        assertThat(response.reply()).isEqualTo("Fatto: 0 libri.");
        assertThat(response.actions()).containsExactly("list_books");
        assertThat(toolRegistry.executed).containsExactly("list_books={}");
    }

    // TAG3.3: max 5 iterazioni → messaggio di limite, 5 azioni registrate
    @Test
    void chatMaxIterazioni_rispondeConMessaggioDiLimite() {
        configureProvider();
        for (int i = 0; i < 5; i++) {
            provider.enqueue(new LlmResponse(null,
                    List.of(new ChatMessage.ToolCall("call_" + i, "list_books", "{}"))));
        }
        toolRegistry.result = "ok";

        AssistantResponse response = service.chat(new AssistantRequest("Loop infinito", null), ADMIN);

        assertThat(response.reply()).contains("limite di operazioni");
        assertThat(response.actions()).hasSize(5);
        assertThat(provider.calls).hasSize(5);
    }

    // TAG3.3: errore del provider → LlmProviderException (502)
    @Test
    void chatProviderErrore_propagaLlmProviderException() {
        configureProvider();
        provider.enqueueError(new LlmProviderException("Errore del provider LLM (HTTP 500)."));

        assertThatThrownBy(() -> service.chat(new AssistantRequest("Ciao", null), ADMIN))
                .isInstanceOf(LlmProviderException.class)
                .hasMessageContaining("500");
    }

    // TAG3.3: timeout del provider → AssistantTimeoutException (504)
    @Test
    void chatProviderTimeout_propagaAssistantTimeoutException() {
        configureProvider();
        provider.enqueueError(new AssistantTimeoutException("Timeout della chiamata al provider LLM."));

        assertThatThrownBy(() -> service.chat(new AssistantRequest("Ciao", null), ADMIN))
                .isInstanceOf(AssistantTimeoutException.class);
    }

    // AG6 (TAG6.1): multi-turno — la storia persistita in DB è passata al provider
    @Test
    void chatMultiTurno_mantieneLoStorico() {
        configureProvider();
        provider.enqueue(new LlmResponse("Prima risposta", null),
                new LlmResponse("Seconda risposta", null));

        AssistantResponse first = service.chat(new AssistantRequest("Prima domanda", null), ADMIN);
        AssistantResponse second = service.chat(new AssistantRequest("Seconda domanda", first.conversationId()), ADMIN);

        assertThat(first.conversationId()).isNotBlank();
        assertThat(second.conversationId()).isEqualTo(first.conversationId());

        // seconda chiamata al provider: system + user(1) + assistant(1) + user(2)
        List<ChatMessage> secondCall = provider.calls.get(1);
        assertThat(secondCall).hasSize(4);
        assertThat(secondCall.get(0).role()).isEqualTo("system");
        assertThat(secondCall.get(1).content()).isEqualTo("Prima domanda");
        assertThat(secondCall.get(2).content()).isEqualTo("Prima risposta");
        assertThat(secondCall.get(3).content()).isEqualTo("Seconda domanda");
    }

    // AG6 (TAG6.1): il turno è persistito in DB — storico completo + titolo dal primo messaggio
    @Test
    void chatPersisteIlTurnoNelDB() {
        configureProvider();
        provider.enqueue(new LlmResponse("Ciao!", null));

        AssistantResponse response = service.chat(new AssistantRequest("Ciao assistente", null), ADMIN);

        AssistantConversation saved = store.get(response.conversationId());
        assertThat(saved).isNotNull();
        assertThat(saved.getUserId()).isEqualTo(1L);
        assertThat(saved.getTitle()).isEqualTo("Ciao assistente");
        assertThat(saved.getMessages()).extracting(ChatMessage::role)
                .containsExactly("user", "assistant");
        assertThat(saved.getMessages().get(0).content()).isEqualTo("Ciao assistente");
        assertThat(saved.getMessages().get(1).content()).isEqualTo("Ciao!");
    }

    // AG6 (TAG6.1): titolo = primo messaggio utente troncato a 100 caratteri
    @Test
    void chatTitolo_troncaIlPrimoMessaggio() {
        configureProvider();
        provider.enqueue(new LlmResponse("Ok", null));

        AssistantResponse response = service.chat(new AssistantRequest("a".repeat(150), null), ADMIN);

        assertThat(store.get(response.conversationId()).getTitle()).hasSize(100);
    }

    // AG6 (TAG6.1): finestra LLM = ultimi 40 messaggi dello storico completo
    @Test
    void chatFinestraLlm_usaGliUltimi40Messaggi() {
        configureProvider();
        // Storico pre-popolato con 42 messaggi (21 coppie user/assistant)
        AssistantConversation conversation = new AssistantConversation("conv-window", 1L, LocalDateTime.now());
        for (int i = 1; i <= 21; i++) {
            conversation.getMessages().add(ChatMessage.user("domanda " + i));
            conversation.getMessages().add(ChatMessage.assistant("risposta " + i, null));
        }
        store.put("conv-window", conversation);
        provider.enqueue(new LlmResponse("Ok", null));

        service.chat(new AssistantRequest("domanda 22", "conv-window"), ADMIN);

        List<ChatMessage> firstCall = provider.calls.get(0);
        // system + 40 (ultimi dei 42) + messaggio corrente
        assertThat(firstCall).hasSize(42);
        assertThat(firstCall.get(0).role()).isEqualTo("system");
        assertThat(firstCall.get(1).content()).isEqualTo("domanda 2");
        assertThat(firstCall.get(39).content()).isEqualTo("domanda 21");
        assertThat(firstCall.get(40).content()).isEqualTo("risposta 21");
        assertThat(firstCall.get(41).content()).isEqualTo("domanda 22");
    }

    // AG6 (TAG6.1): conversationId sconosciuto → 404
    @Test
    void chatConversazioneSconosciuta_lanciaResourceNotFoundException() {
        configureProvider();

        assertThatThrownBy(() -> service.chat(new AssistantRequest("Ciao", "sconosciuta"), ADMIN))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // AG6 (TAG6.1): conversazione di un altro utente → 404
    @Test
    void chatConversazioneAltrui_lanciaResourceNotFoundException() {
        configureProvider();
        store.put("conv-altrui", new AssistantConversation("conv-altrui", 2L, LocalDateTime.now()));

        assertThatThrownBy(() -> service.chat(new AssistantRequest("Ciao", "conv-altrui"), ADMIN))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // AG8 (TAG8.2): allegato immagine → parte image_url con data URL nel messaggio al provider
    @Test
    void chatConAllegatoImmagine_inviaDataUrlAlProvider() throws Exception {
        configureProvider();
        provider.enqueue(new LlmResponse("Vedo l'immagine.", null));
        store.put("conv-img", new AssistantConversation("conv-img", 1L, LocalDateTime.now()));
        createAttachment("conv-img", "att-img", "foto.png", "image/png", new byte[]{1, 2, 3});

        service.chat(new AssistantRequest("Che c'è?", "conv-img", List.of("att-img")), ADMIN);

        ChatMessage userMessage = provider.calls.get(0).get(1);
        assertThat(userMessage.content()).isNull();
        assertThat(userMessage.parts()).hasSize(2);
        assertThat(userMessage.parts().get(0).type()).isEqualTo("text");
        assertThat(userMessage.parts().get(0).text()).isEqualTo("Che c'è?");
        assertThat(userMessage.parts().get(1).type()).isEqualTo("image_url");
        assertThat(userMessage.parts().get(1).url())
                .startsWith("data:image/png;base64,")
                .isEqualTo("data:image/png;base64," + java.util.Base64.getEncoder().encodeToString(new byte[]{1, 2, 3}));
    }

    // AG8 (TAG8.2): allegato documento → parte di testo con il contenuto estratto
    @Test
    void chatConAllegatoDocumento_inviaTestoEstratto() throws Exception {
        configureProvider();
        provider.enqueue(new LlmResponse("Il file dice ciao.", null));
        store.put("conv-doc", new AssistantConversation("conv-doc", 1L, LocalDateTime.now()));
        createAttachment("conv-doc", "att-doc", "note.txt", "text/plain", "ciao mondo".getBytes(StandardCharsets.UTF_8));

        service.chat(new AssistantRequest("Leggi il file", "conv-doc", List.of("att-doc")), ADMIN);

        ChatMessage userMessage = provider.calls.get(0).get(1);
        assertThat(userMessage.parts()).hasSize(2);
        assertThat(userMessage.parts().get(1).type()).isEqualTo("text");
        assertThat(userMessage.parts().get(1).text())
                .isEqualTo("Allegato: note.txt\nciao mondo");
    }

    // AG8 (TAG8.2): documento PDF → testo estratto via PDFBox
    @Test
    void chatConAllegatoPdf_estraeIlTesto() throws Exception {
        configureProvider();
        provider.enqueue(new LlmResponse("Il PDF dice Hello PDF.", null));
        store.put("conv-pdf", new AssistantConversation("conv-pdf", 1L, LocalDateTime.now()));
        Path pdfFile = tempDir.resolve("attachments").resolve("conv-pdf").resolve("att-pdf");
        Files.createDirectories(pdfFile.getParent());
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                stream.beginText();
                stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                stream.showText("Hello PDF");
                stream.endText();
            }
            document.save(pdfFile.toFile());
        }
        AssistantAttachment attachment = new AssistantAttachment("att-pdf", "conv-pdf", "doc.pdf",
                "application/pdf", Files.size(pdfFile), LocalDateTime.now());
        when(attachmentRepository.findByIdAndConversationId("att-pdf", "conv-pdf")).thenReturn(Optional.of(attachment));

        service.chat(new AssistantRequest("Leggi il PDF", "conv-pdf", List.of("att-pdf")), ADMIN);

        ChatMessage userMessage = provider.calls.get(0).get(1);
        assertThat(userMessage.parts().get(1).text()).contains("Allegato: doc.pdf");
        assertThat(userMessage.parts().get(1).text()).contains("Hello PDF");
    }

    // AG8 (TAG8.2): documento lungo → testo estratto troncato a 20k caratteri
    @Test
    void chatConDocumentoLungo_troncaIlTestoEstratto() throws Exception {
        configureProvider();
        provider.enqueue(new LlmResponse("Ok.", null));
        store.put("conv-lungo", new AssistantConversation("conv-lungo", 1L, LocalDateTime.now()));
        String longText = "a".repeat(25_000);
        createAttachment("conv-lungo", "att-lungo", "lungo.txt", "text/plain",
                longText.getBytes(StandardCharsets.UTF_8));

        service.chat(new AssistantRequest("Leggi", "conv-lungo", List.of("att-lungo")), ADMIN);

        ChatMessage userMessage = provider.calls.get(0).get(1);
        String extracted = userMessage.parts().get(1).text();
        assertThat(extracted).startsWith("Allegato: lungo.txt\n");
        assertThat(extracted.length()).isEqualTo("Allegato: lungo.txt\n".length() + 20_000);
    }

    // AG8 (TAG8.2): allegato sconosciuto → 404
    @Test
    void chatConAllegatoSconosciuto_lanciaResourceNotFoundException() {
        configureProvider();
        store.put("conv-1", new AssistantConversation("conv-1", 1L, LocalDateTime.now()));

        assertThatThrownBy(() -> service.chat(new AssistantRequest("Ciao", "conv-1", List.of("sconosciuto")), ADMIN))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // AG8 (TAG8.2): allegati senza conversazione → 400
    @Test
    void chatConAllegatiSenzaConversazione_lanciaBusinessException() {
        configureProvider();

        assertThatThrownBy(() -> service.chat(new AssistantRequest("Ciao", null, List.of("att-1")), ADMIN))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("conversazione");
    }

    // AG8 (TAG8.2): il turno persistito in DB resta testo semplice (no parti nel DB)
    @Test
    void chatConAllegato_ilTurnoPersistitoRestaTestoSemplice() throws Exception {
        configureProvider();
        provider.enqueue(new LlmResponse("Ok.", null));
        store.put("conv-persist", new AssistantConversation("conv-persist", 1L, LocalDateTime.now()));
        createAttachment("conv-persist", "att-persist", "note.txt", "text/plain",
                "ciao".getBytes(StandardCharsets.UTF_8));

        AssistantResponse response = service.chat(new AssistantRequest("Leggi", "conv-persist", List.of("att-persist")), ADMIN);

        AssistantConversation saved = store.get(response.conversationId());
        assertThat(saved.getMessages().get(0).content()).isEqualTo("Leggi");
        assertThat(saved.getMessages().get(0).parts()).isNull();
    }

    /** AG8 (TAG8.2): crea un allegato su disco + riga nel repository mockato. */
    private void createAttachment(String conversationId, String attachmentId, String filename,
                                 String contentType, byte[] bytes) throws Exception {
        Path file = tempDir.resolve("attachments").resolve(conversationId).resolve(attachmentId);
        Files.createDirectories(file.getParent());
        Files.write(file, bytes);
        AssistantAttachment attachment = new AssistantAttachment(attachmentId, conversationId, filename,
                contentType, bytes.length, LocalDateTime.now());
        when(attachmentRepository.findByIdAndConversationId(attachmentId, conversationId))
                .thenReturn(Optional.of(attachment));
    }

    // AG6 (TAG6.2): crea una conversazione con titolo opzionale
    @Test
    void createConversation_creaLaConversazione() {
        ConversationResponse created = service.createConversation("La mia chat", ADMIN);

        assertThat(created.id()).isNotBlank();
        assertThat(created.title()).isEqualTo("La mia chat");
        assertThat(store.get(created.id())).isNotNull();
    }

    // AG6 (TAG6.2): titolo assente → titolo null (impostato dal primo messaggio)
    @Test
    void createConversationTitoloAssente_titoloNull() {
        ConversationResponse created = service.createConversation(null, ADMIN);

        assertThat(created.title()).isNull();
    }

    // AG6 (TAG6.2): elenco — solo le conversazioni del chiamante, updatedAt decrescente
    @Test
    void listConversations_restituisceSoloLeProprie() {
        AssistantConversation own1 = new AssistantConversation("own-1", 1L, LocalDateTime.now().minusMinutes(5));
        own1.setUpdatedAt(LocalDateTime.now().minusMinutes(5));
        AssistantConversation own2 = new AssistantConversation("own-2", 1L, LocalDateTime.now());
        own2.setUpdatedAt(LocalDateTime.now());
        AssistantConversation foreign = new AssistantConversation("foreign-1", 2L, LocalDateTime.now());
        store.put("own-1", own1);
        store.put("own-2", own2);
        store.put("foreign-1", foreign);

        Page<ConversationResponse> page = service.listConversations(ADMIN, 0, 10);

        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getContent()).extracting(ConversationResponse::id)
                .containsExactly("own-2", "own-1");
    }

    // AG6 (TAG6.2): dettaglio con i messaggi
    @Test
    void getConversation_restituisceIMessaggi() {
        AssistantConversation conversation = new AssistantConversation("conv-1", 1L, LocalDateTime.now());
        conversation.setTitle("Test");
        conversation.getMessages().add(ChatMessage.user("Ciao"));
        conversation.getMessages().add(ChatMessage.assistant("Ciao!", null));
        store.put("conv-1", conversation);

        ConversationDetailResponse detail = service.getConversation("conv-1", ADMIN);

        assertThat(detail.id()).isEqualTo("conv-1");
        assertThat(detail.title()).isEqualTo("Test");
        assertThat(detail.messages()).hasSize(2);
        assertThat(detail.messages().get(0).role()).isEqualTo("user");
        assertThat(detail.messages().get(1).content()).isEqualTo("Ciao!");
    }

    // AG6 (TAG6.2): dettaglio di una conversazione altrui → 404
    @Test
    void getConversationAltrui_lanciaResourceNotFoundException() {
        store.put("conv-altrui", new AssistantConversation("conv-altrui", 2L, LocalDateTime.now()));

        assertThatThrownBy(() -> service.getConversation("conv-altrui", ADMIN))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // AG6 (TAG6.2): elimina la conversazione del chiamante
    // AG8 (TAG8.1): cascata — elimina anche gli allegati (file + riga)
    @Test
    void deleteConversation_eliminaLaConversazione() {
        store.put("conv-1", new AssistantConversation("conv-1", 1L, LocalDateTime.now()));

        service.deleteConversation("conv-1", ADMIN);

        assertThat(store).doesNotContainKey("conv-1");
        verify(attachmentRepository).findByConversationId("conv-1");
    }

    // AG6 (TAG6.2): eliminazione di una conversazione altrui → 404
    @Test
    void deleteConversationAltrui_lanciaResourceNotFoundException() {
        store.put("conv-altrui", new AssistantConversation("conv-altrui", 2L, LocalDateTime.now()));

        assertThatThrownBy(() -> service.deleteConversation("conv-altrui", ADMIN))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // TAG3.3: argomenti tool non JSON → il tool riceve argomenti vuoti
    @Test
    void chatArgomentiNonJson_ilToolRiceveArgomentiVuoti() {
        configureProvider();
        provider.enqueue(new LlmResponse(null,
                List.of(new ChatMessage.ToolCall("call_1", "list_books", "not-json"))),
                new LlmResponse("Ok", null));
        toolRegistry.result = "ok";

        AssistantResponse response = service.chat(new AssistantRequest("Cerca", null), ADMIN);

        assertThat(response.reply()).isEqualTo("Ok");
        assertThat(toolRegistry.executed).containsExactly("list_books={}");
    }

    // ST1 (TST1.3): nessun provider configurato → 503 prima dell'inizio dello stream
    @Test
    void streamChatSenzaProvider_lanciaAssistantNotConfiguredException() {
        assertThatThrownBy(() -> service.streamChat(new AssistantRequest("Ciao", null), ADMIN, new RecordingListener()))
                .isInstanceOf(AssistantNotConfiguredException.class)
                .hasMessageContaining("Nessun provider LLM configurato");
    }

    // ST1 (TST1.3): risposta diretta → token + done (conversationId, nessuna azione)
    @Test
    void streamChatRispostaDiretta_emetteTokenEDone() throws Exception {
        configureProvider();
        provider.enqueue(new LlmResponse("Ci sono 3 libri.", null));
        RecordingListener listener = new RecordingListener();

        service.streamChat(new AssistantRequest("Quanti libri?", null), ADMIN, listener);

        assertThat(listener.awaitFinished()).isTrue();
        assertThat(listener.tokens).containsExactly("Ci sono 3 libri.");
        assertThat(listener.actions).isEmpty();
        assertThat(listener.doneConversationId).isNotBlank();
        assertThat(listener.doneActions).isEmpty();
        assertThat(listener.errorStatus).isZero();
    }

    // ST1 (TST1.3): round-trip tool call → action + token + done con le azioni
    @Test
    void streamChatConToolCall_emetteActionEToken() throws Exception {
        configureProvider();
        provider.enqueue(new LlmResponse(null,
                List.of(new ChatMessage.ToolCall("call_1", "list_books", "{}"))),
                new LlmResponse("Fatto: 0 libri.", null));
        toolRegistry.result = "{\"totalElements\":0}";
        RecordingListener listener = new RecordingListener();

        service.streamChat(new AssistantRequest("Quanti libri?", null), ADMIN, listener);

        assertThat(listener.awaitFinished()).isTrue();
        assertThat(listener.actions).containsExactly("list_books");
        assertThat(listener.tokens).containsExactly("Fatto: 0 libri.");
        assertThat(listener.doneConversationId).isNotBlank();
        assertThat(listener.doneActions).containsExactly("list_books");
        assertThat(toolRegistry.executed).containsExactly("list_books={}");
    }

    // ST1 (TST1.3): max 5 iterazioni → token di fallback + done con 5 azioni
    @Test
    void streamChatMaxIterazioni_emetteFallbackEDone() throws Exception {
        configureProvider();
        for (int i = 0; i < 5; i++) {
            provider.enqueue(new LlmResponse(null,
                    List.of(new ChatMessage.ToolCall("call_" + i, "list_books", "{}"))));
        }
        toolRegistry.result = "ok";
        RecordingListener listener = new RecordingListener();

        service.streamChat(new AssistantRequest("Loop infinito", null), ADMIN, listener);

        assertThat(listener.awaitFinished()).isTrue();
        assertThat(listener.tokens).containsExactly("Ho raggiunto il limite di operazioni: riprova con una richiesta più semplice.");
        assertThat(listener.actions).hasSize(5);
        assertThat(listener.doneActions).hasSize(5);
    }

    // ST1 (TST1.3): errore del provider → evento error con status 502
    @Test
    void streamChatProviderErrore_emetteErrore502() throws Exception {
        configureProvider();
        provider.enqueueError(new LlmProviderException("Errore del provider LLM (HTTP 500)."));
        RecordingListener listener = new RecordingListener();

        service.streamChat(new AssistantRequest("Ciao", null), ADMIN, listener);

        assertThat(listener.awaitFinished()).isTrue();
        assertThat(listener.errorStatus).isEqualTo(502);
        assertThat(listener.errorMessage).contains("500");
        assertThat(listener.doneConversationId).isNull();
    }

    // ST1 (TST1.3): timeout del provider → evento error con status 504
    @Test
    void streamChatTimeout_emetteErrore504() throws Exception {
        configureProvider();
        provider.enqueueError(new AssistantTimeoutException("Timeout della chiamata al provider LLM."));
        RecordingListener listener = new RecordingListener();

        service.streamChat(new AssistantRequest("Ciao", null), ADMIN, listener);

        assertThat(listener.awaitFinished()).isTrue();
        assertThat(listener.errorStatus).isEqualTo(504);
        assertThat(listener.errorMessage).contains("Timeout");
    }

    /** Fake del provider LLM: risposte scriptate in ordine, chiamate registrate. */
    private static class ScriptedProvider implements LlmProvider {
        final Deque<Object> script = new ArrayDeque<>();
        final List<List<ChatMessage>> calls = new ArrayList<>();

        void enqueue(LlmResponse... responses) {
            for (LlmResponse r : responses) {
                script.addLast(r);
            }
        }

        void enqueueError(RuntimeException error) {
            script.addLast(error);
        }

        @Override
        public LlmResponse chat(LlmConfig config, List<ChatMessage> messages, List<ToolSpec> tools) {
            calls.add(List.copyOf(messages));
            Object next = script.pollFirst();
            if (next instanceof RuntimeException e) {
                throw e;
            }
            return (LlmResponse) next;
        }

        // ST1: streaming scriptato — la risposta è emessa come un singolo token
        // (o come tool call), stessa semantica di chat()
        @Override
        public void stream(LlmConfig config, List<ChatMessage> messages, List<ToolSpec> tools, LlmStreamHandler handler) {
            calls.add(List.copyOf(messages));
            Object next = script.pollFirst();
            if (next instanceof RuntimeException e) {
                throw e;
            }
            LlmResponse response = (LlmResponse) next;
            if (response.toolCalls() != null && !response.toolCalls().isEmpty()) {
                handler.onToolCalls(response.toolCalls());
            } else if (response.content() != null && !response.content().isEmpty()) {
                handler.onToken(response.content());
            }
        }
    }

    /** Fake del registro tool: una sola definizione, risultato configurabile. */
    private static class FakeToolRegistry extends LibraryToolRegistry {
        final List<String> executed = new ArrayList<>();
        String result = "ok";

        FakeToolRegistry() {
            super(null, null);
        }

        @Override
        public List<ToolSpec> specs(AuthenticatedUser user) {
            return List.of(new ToolSpec("list_books", "Elenco libri", Map.of()));
        }

        @Override
        public String execute(String name, Map<String, Object> args, AuthenticatedUser user) {
            executed.add(name + "=" + args);
            return result;
        }
    }

    /** ST1 (TST1.3): listener che registra i callback e segnala la fine del turno. */
    private static class RecordingListener implements AssistantStreamListener {
        final List<String> tokens = new ArrayList<>();
        final List<String> actions = new ArrayList<>();
        volatile String doneConversationId;
        volatile List<String> doneActions;
        volatile int errorStatus;
        volatile String errorMessage;
        final CountDownLatch finished = new CountDownLatch(1);

        @Override
        public void onToken(String text) {
            tokens.add(text);
        }

        @Override
        public void onAction(String tool) {
            actions.add(tool);
        }

        @Override
        public void onDone(String conversationId, List<String> actions) {
            this.doneConversationId = conversationId;
            this.doneActions = actions;
            finished.countDown();
        }

        @Override
        public void onError(int status, String message) {
            this.errorStatus = status;
            this.errorMessage = message;
            finished.countDown();
        }

        boolean awaitFinished() throws InterruptedException {
            return finished.await(10, TimeUnit.SECONDS);
        }
    }
}
