package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.dto.AttachmentResponse;
import com.emanuelepaiano.amelielib.exception.BusinessException;
import com.emanuelepaiano.amelielib.exception.ResourceNotFoundException;
import com.emanuelepaiano.amelielib.model.AssistantAttachment;
import com.emanuelepaiano.amelielib.model.AssistantConversation;
import com.emanuelepaiano.amelielib.model.Role;
import com.emanuelepaiano.amelielib.repository.AssistantAttachmentRepository;
import com.emanuelepaiano.amelielib.repository.AssistantConversationRepository;
import com.emanuelepaiano.amelielib.service.AuthService.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AG8 (TAG8.1): unit test di {@link AssistantAttachmentService} — upload
 * (validazione tipo/dimensione, salvataggio su disco + riga JPA), elenco,
 * delete (riga + file), cascata alla delete della conversazione, ownership
 * (404 su conversazione sconosciuta o altrui).
 */
class AssistantAttachmentServiceTest {

    /** Chiamante di test (utente 1). */
    private static final AuthenticatedUser USER = new AuthenticatedUser(1L, "admin", Role.ADMIN);
    /** Utente diverso (per i test di ownership). */
    private static final AuthenticatedUser OTHER = new AuthenticatedUser(2L, "other", Role.OPERATOR);

    private static final String CONV = "conv-1";

    @TempDir
    Path tempDir;

    private AssistantConversationRepository conversationRepository;
    private AssistantAttachmentRepository attachmentRepository;
    private AssistantAttachmentService service;

    @BeforeEach
    void setUp() {
        conversationRepository = mock(AssistantConversationRepository.class);
        attachmentRepository = mock(AssistantAttachmentRepository.class);
        when(conversationRepository.findByIdAndUserId(anyString(), anyLong()))
                .thenAnswer(inv -> {
                    String id = inv.getArgument(0);
                    Long userId = inv.getArgument(1);
                    return CONV.equals(id) && userId.equals(1L)
                            ? Optional.of(new AssistantConversation(CONV, 1L, LocalDateTime.now()))
                            : Optional.empty();
                });
        when(attachmentRepository.save(any(AssistantAttachment.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        service = new AssistantAttachmentService(conversationRepository, attachmentRepository,
                tempDir.toString());
    }

    private MockMultipartFile file(String name, byte[] content) {
        return new MockMultipartFile("file", name, "application/octet-stream", content);
    }

    // TAG8.1: upload di un'immagine valida → 201 con metadati, file su disco
    @Test
    void uploadImmagineValida_salvaFileERiga() {
        byte[] content = "png-bytes".getBytes();

        AttachmentResponse response = service.upload(CONV, USER, file("foto.png", content));

        assertThat(response.id()).isNotBlank();
        assertThat(response.conversationId()).isEqualTo(CONV);
        assertThat(response.filename()).isEqualTo("foto.png");
        assertThat(response.contentType()).isEqualTo("image/png");
        assertThat(response.size()).isEqualTo(content.length);
        assertThat(response.createdAt()).isNotNull();
        assertThat(Files.isRegularFile(tempDir.resolve(CONV).resolve(response.id()))).isTrue();
        verify(attachmentRepository).save(any(AssistantAttachment.class));
    }

    // TAG8.1: upload di un documento valido (txt) → contentType derivato
    @Test
    void uploadDocumentoTxtDerivaIlContentType() {
        AttachmentResponse response = service.upload(CONV, USER, file("note.txt", "ciao".getBytes()));

        assertThat(response.contentType()).isEqualTo("text/plain");
    }

    // TAG8.1: estensione maiuscola → accettata (case-insensitive)
    @Test
    void uploadEstensioneMaiuscola_accettata() {
        AttachmentResponse response = service.upload(CONV, USER, file("FOTO.PNG", "x".getBytes()));

        assertThat(response.contentType()).isEqualTo("image/png");
    }

    // TAG8.1: file vuoto → 400
    @Test
    void uploadFileVuoto_lanciaBusinessException() {
        assertThatThrownBy(() -> service.upload(CONV, USER, file("vuoto.png", new byte[0])))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("File vuoto");
    }

    // TAG8.1: file oversize (> 5 MB) → 400
    @Test
    void uploadFileOversize_lanciaBusinessException() {
        byte[] content = new byte[(int) (AssistantAttachmentService.MAX_SIZE + 1)];

        assertThatThrownBy(() -> service.upload(CONV, USER, file("grande.png", content)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("troppo grande");
    }

    // TAG8.1: tipo non supportato (.exe) → 400
    @Test
    void uploadTipoNonSupportato_lanciaBusinessException() {
        assertThatThrownBy(() -> service.upload(CONV, USER, file("virus.exe", "x".getBytes())))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("non supportato");
    }

    // TAG8.1: nome senza estensione → 400
    @Test
    void uploadSenzaEstensione_lanciaBusinessException() {
        assertThatThrownBy(() -> service.upload(CONV, USER, file("senzaestensione", "x".getBytes())))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("non supportato");
    }

    // TAG8.1: nome file vuoto → 400
    @Test
    void uploadNomeFileVuoto_lanciaBusinessException() {
        assertThatThrownBy(() -> service.upload(CONV, USER, file("  ", "x".getBytes())))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Nome file non valido");
    }

    // TAG8.1: conversazione sconosciuta → 404
    @Test
    void uploadConversazioneSconosciuta_lanciaResourceNotFoundException() {
        assertThatThrownBy(() -> service.upload("conv-ignota", USER, file("a.png", "x".getBytes())))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // TAG8.1: conversazione altrui → 404
    @Test
    void uploadConversazioneAltrui_lanciaResourceNotFoundException() {
        assertThatThrownBy(() -> service.upload(CONV, OTHER, file("a.png", "x".getBytes())))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // TAG8.1: nome file lungo → troncato a 255 caratteri
    @Test
    void uploadNomeFileLungo_troncatoA255() {
        String longName = "a".repeat(300) + ".png";

        AttachmentResponse response = service.upload(CONV, USER, file(longName, "x".getBytes()));

        assertThat(response.filename()).hasSize(255);
    }

    // TAG8.1: elenco vuoto → lista vuota
    @Test
    void listVuoto_restituisceListaVuota() {
        when(attachmentRepository.findByConversationIdOrderByCreatedAtAsc(CONV)).thenReturn(List.of());

        assertThat(service.list(CONV, USER)).isEmpty();
    }

    // TAG8.1: elenco con allegati → ordine cronologico + metadati
    @Test
    void listConAllegati_restituisceIMetadati() {
        AssistantAttachment first = new AssistantAttachment("att-1", CONV, "a.png", "image/png",
                10, LocalDateTime.of(2026, 1, 1, 10, 0));
        AssistantAttachment second = new AssistantAttachment("att-2", CONV, "b.txt", "text/plain",
                20, LocalDateTime.of(2026, 1, 2, 11, 0));
        when(attachmentRepository.findByConversationIdOrderByCreatedAtAsc(CONV))
                .thenReturn(List.of(first, second));

        List<AttachmentResponse> attachments = service.list(CONV, USER);

        assertThat(attachments).extracting(AttachmentResponse::id).containsExactly("att-1", "att-2");
        assertThat(attachments.get(0).filename()).isEqualTo("a.png");
        assertThat(attachments.get(1).size()).isEqualTo(20);
    }

    // TAG8.1: elenco di conversazione altrui → 404
    @Test
    void listConversazioneAltrui_lanciaResourceNotFoundException() {
        assertThatThrownBy(() -> service.list(CONV, OTHER))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // TAG8.1: delete valida → riga + file rimossi
    @Test
    void deleteValida_rimuoveRigaEFile() throws Exception {
        Path file = tempDir.resolve(CONV).resolve("att-1");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "content");
        AssistantAttachment attachment = new AssistantAttachment("att-1", CONV, "a.png",
                "image/png", 7, LocalDateTime.now());
        when(attachmentRepository.findByIdAndConversationId("att-1", CONV))
                .thenReturn(Optional.of(attachment));

        service.delete(CONV, "att-1", USER);

        assertThat(Files.exists(file)).isFalse();
        verify(attachmentRepository).delete(attachment);
    }

    // TAG8.1: delete di allegato sconosciuto → 404
    @Test
    void deleteAllegatoSconosciuto_lanciaResourceNotFoundException() {
        when(attachmentRepository.findByIdAndConversationId("att-x", CONV))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(CONV, "att-x", USER))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // TAG8.1: delete su conversazione altrui → 404
    @Test
    void deleteConversazioneAltrui_lanciaResourceNotFoundException() {
        assertThatThrownBy(() -> service.delete(CONV, "att-1", OTHER))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // TAG8.1: delete con file già assente su disco → nessun errore, riga rimossa
    @Test
    void deleteFileGiaAssente_rimuoveSoloLaRiga() {
        AssistantAttachment attachment = new AssistantAttachment("att-1", CONV, "a.png",
                "image/png", 7, LocalDateTime.now());
        when(attachmentRepository.findByIdAndConversationId("att-1", CONV))
                .thenReturn(Optional.of(attachment));

        service.delete(CONV, "att-1", USER);

        verify(attachmentRepository).delete(attachment);
    }

    // TAG8.1: cascata — elimina tutti i file e le riga della conversazione
    @Test
    void deleteAllForConversation_rimuoveFileERighe() throws Exception {
        Path file1 = tempDir.resolve(CONV).resolve("att-1");
        Path file2 = tempDir.resolve(CONV).resolve("att-2");
        Files.createDirectories(file1.getParent());
        Files.writeString(file1, "uno");
        Files.writeString(file2, "due");
        AssistantAttachment first = new AssistantAttachment("att-1", CONV, "a.png",
                "image/png", 3, LocalDateTime.now());
        AssistantAttachment second = new AssistantAttachment("att-2", CONV, "b.txt",
                "text/plain", 3, LocalDateTime.now());
        when(attachmentRepository.findByConversationId(CONV)).thenReturn(List.of(first, second));

        service.deleteAllForConversation(CONV);

        assertThat(Files.exists(file1)).isFalse();
        assertThat(Files.exists(file2)).isFalse();
        verify(attachmentRepository).deleteAll(List.of(first, second));
    }

    // TAG8.1: cascata senza allegati → nessun errore
    @Test
    void deleteAllForConversationSenzaAllegati_nonFaNulla() {
        when(attachmentRepository.findByConversationId(CONV)).thenReturn(List.of());

        service.deleteAllForConversation(CONV);

        verify(attachmentRepository, org.mockito.Mockito.never()).deleteAll(any());
    }

    // TAG8.2: resolveForChat — allegati validi della conversazione del chiamante
    @Test
    void resolveForChatAllegatiValidi_restituisceGliAllegati() {
        AssistantAttachment first = new AssistantAttachment("att-1", CONV, "a.png",
                "image/png", 3, LocalDateTime.now());
        AssistantAttachment second = new AssistantAttachment("att-2", CONV, "b.txt",
                "text/plain", 3, LocalDateTime.now());
        when(attachmentRepository.findByIdAndConversationId("att-1", CONV)).thenReturn(Optional.of(first));
        when(attachmentRepository.findByIdAndConversationId("att-2", CONV)).thenReturn(Optional.of(second));

        List<AssistantAttachment> resolved = service.resolveForChat(CONV, USER, List.of("att-1", "att-2"));

        assertThat(resolved).extracting(AssistantAttachment::getId).containsExactly("att-1", "att-2");
    }

    // TAG8.2: resolveForChat — allegato sconosciuto → 404
    @Test
    void resolveForChatAllegatoSconosciuto_lanciaResourceNotFoundException() {
        when(attachmentRepository.findByIdAndConversationId("att-x", CONV)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.resolveForChat(CONV, USER, List.of("att-x")))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // TAG8.2: resolveForChat — conversazione altrui → 404
    @Test
    void resolveForChatConversazioneAltrui_lanciaResourceNotFoundException() {
        assertThatThrownBy(() -> service.resolveForChat(CONV, OTHER, List.of("att-1")))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // TAG8.2: extractText — documento txt letto come UTF-8
    @Test
    void extractTextDocumentoTxt_leggeIlContenuto() throws Exception {
        Path file = tempDir.resolve(CONV).resolve("att-txt");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "ciao mondo");
        AssistantAttachment attachment = new AssistantAttachment("att-txt", CONV, "note.txt",
                "text/plain", 10, LocalDateTime.now());

        assertThat(service.extractText(attachment)).isEqualTo("ciao mondo");
    }

    // TAG8.2: extractText — documento lungo → troncato a 20k caratteri
    @Test
    void extractTextDocumentoLungo_troncatoA20k() throws Exception {
        Path file = tempDir.resolve(CONV).resolve("att-lungo");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "a".repeat(25_000));
        AssistantAttachment attachment = new AssistantAttachment("att-lungo", CONV, "lungo.txt",
                "text/plain", 25_000, LocalDateTime.now());

        assertThat(service.extractText(attachment)).hasSize(AssistantAttachmentService.MAX_EXTRACTED_CHARS);
    }

    // TAG8.2: extractText — PDF → testo estratto via PDFBox
    @Test
    void extractTextPdf_estraeIlTesto() throws Exception {
        Path file = tempDir.resolve(CONV).resolve("att-pdf");
        Files.createDirectories(file.getParent());
        try (org.apache.pdfbox.pdmodel.PDDocument document = new org.apache.pdfbox.pdmodel.PDDocument()) {
            org.apache.pdfbox.pdmodel.PDPage page = new org.apache.pdfbox.pdmodel.PDPage();
            document.addPage(page);
            try (org.apache.pdfbox.pdmodel.PDPageContentStream stream =
                         new org.apache.pdfbox.pdmodel.PDPageContentStream(document, page)) {
                stream.beginText();
                stream.setFont(new org.apache.pdfbox.pdmodel.font.PDType1Font(
                        org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName.HELVETICA), 12);
                stream.showText("Hello PDF");
                stream.endText();
            }
            document.save(file.toFile());
        }
        AssistantAttachment attachment = new AssistantAttachment("att-pdf", CONV, "doc.pdf",
                "application/pdf", Files.size(file), LocalDateTime.now());

        assertThat(service.extractText(attachment)).contains("Hello PDF");
    }

    // TAG8.2: extractText — file assente su disco → 400
    @Test
    void extractTextFileAssente_lanciaBusinessException() {
        AssistantAttachment attachment = new AssistantAttachment("att-x", CONV, "note.txt",
                "text/plain", 10, LocalDateTime.now());

        assertThatThrownBy(() -> service.extractText(attachment))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Impossibile leggere");
    }

    // TAG8.2: imageDataUrl — data URL base64 con il contentType dell'allegato
    @Test
    void imageDataUrl_restituisceLaDataUrl() throws Exception {
        Path file = tempDir.resolve(CONV).resolve("att-img");
        Files.createDirectories(file.getParent());
        byte[] bytes = new byte[]{1, 2, 3};
        Files.write(file, bytes);
        AssistantAttachment attachment = new AssistantAttachment("att-img", CONV, "foto.png",
                "image/png", 3, LocalDateTime.now());

        assertThat(service.imageDataUrl(attachment))
                .isEqualTo("data:image/png;base64," + java.util.Base64.getEncoder().encodeToString(bytes));
    }

    // TAG8.2: imageDataUrl — file assente su disco → 400
    @Test
    void imageDataUrlFileAssente_lanciaBusinessException() {
        AssistantAttachment attachment = new AssistantAttachment("att-x", CONV, "foto.png",
                "image/png", 3, LocalDateTime.now());

        assertThatThrownBy(() -> service.imageDataUrl(attachment))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Impossibile leggere");
    }
}
