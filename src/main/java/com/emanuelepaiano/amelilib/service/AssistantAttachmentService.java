package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.dto.AttachmentResponse;
import com.emanuelepaiano.amelielib.exception.BusinessException;
import com.emanuelepaiano.amelielib.exception.ResourceNotFoundException;
import com.emanuelepaiano.amelielib.model.AssistantAttachment;
import com.emanuelepaiano.amelielib.model.AssistantConversation;
import com.emanuelepaiano.amelielib.repository.AssistantAttachmentRepository;
import com.emanuelepaiano.amelielib.repository.AssistantConversationRepository;
import com.emanuelepaiano.amelielib.service.AuthService.AuthenticatedUser;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * AG8 (TAG8.1): allegati delle conversazioni dell'assistente (immagini e
 * documenti da analizzare). I file binari vivono su disco in
 * {@code <attachments-dir>/<conversationId>/<attachmentId>} (fuori dal DB
 * business, stesso pattern dei template NS2); i metadati sono in una riga
 * JPA {@link AssistantAttachment}. L'ownership è quella della conversazione
 * (AG6): conversazione sconosciuta o di un altro utente → 404.
 *
 * <p>Tipi ammessi: immagini PNG/JPEG/WebP/GIF, documenti PDF/TXT/CSV/MD;
 * dimensione massima 5 MB per file. Il {@code contentType} è derivato
 * dall'estensione (non si fida del valore dichiarato dal client).
 */
@Service
public class AssistantAttachmentService {

    /** AG8 (TAG8.1): dimensione massima di un allegato (5 MB). */
    public static final long MAX_SIZE = 5L * 1024 * 1024;

    /** AG8 (TAG8.2): limite di caratteri del testo estratto da un documento per il modello. */
    public static final int MAX_EXTRACTED_CHARS = 20_000;

    /** Estensioni ammesse → contentType derivato (immagini + documenti). */
    private static final Map<String, String> ALLOWED_TYPES = Map.ofEntries(
            Map.entry("png", "image/png"),
            Map.entry("jpg", "image/jpeg"),
            Map.entry("jpeg", "image/jpeg"),
            Map.entry("webp", "image/webp"),
            Map.entry("gif", "image/gif"),
            Map.entry("pdf", "application/pdf"),
            Map.entry("txt", "text/plain"),
            Map.entry("csv", "text/csv"),
            Map.entry("md", "text/markdown"));

    private static final int FILENAME_MAX_LENGTH = 255;

    private static final Logger log = LoggerFactory.getLogger(AssistantAttachmentService.class);

    private final AssistantConversationRepository conversationRepository;
    private final AssistantAttachmentRepository attachmentRepository;
    private final Path storageDir;

    public AssistantAttachmentService(
            AssistantConversationRepository conversationRepository,
            AssistantAttachmentRepository attachmentRepository,
            @Value("${amelilib.attachments-dir:data/attachments}") String attachmentsDir) {
        this.conversationRepository = conversationRepository;
        this.attachmentRepository = attachmentRepository;
        this.storageDir = Path.of(attachmentsDir);
    }

    /**
     * Carica un allegato in una conversazione del chiamante.
     *
     * @throws ResourceNotFoundException 404 se la conversazione non è del chiamante
     * @throws BusinessException         400 se il file è vuoto, oversize o di tipo non ammesso
     */
    @Transactional
    public AttachmentResponse upload(String conversationId, AuthenticatedUser user, MultipartFile file) {
        AssistantConversation conversation = requireConversation(conversationId, user);

        String originalName = file.getOriginalFilename();
        if (originalName == null || originalName.isBlank()) {
            throw new BusinessException("Nome file non valido");
        }
        String contentType = allowedContentType(originalName);
        if (file.isEmpty()) {
            throw new BusinessException("File vuoto");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new BusinessException("File troppo grande (max 5 MB)");
        }

        String id = UUID.randomUUID().toString();
        Path target = storageDir.resolve(conversationId).resolve(id);
        try {
            Files.createDirectories(target.getParent());
            Files.copy(file.getInputStream(), target,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException("Impossibile salvare l'allegato", e);
        }

        String filename = originalName.length() > FILENAME_MAX_LENGTH
                ? originalName.substring(0, FILENAME_MAX_LENGTH)
                : originalName;
        AssistantAttachment attachment = new AssistantAttachment(
                id, conversationId, filename, contentType, file.getSize(), LocalDateTime.now());
        return toResponse(attachmentRepository.save(attachment));
    }

    /**
     * Elenco degli allegati di una conversazione del chiamante (ordine cronologico).
     *
     * @throws ResourceNotFoundException 404 se la conversazione non è del chiamante
     */
    @Transactional(readOnly = true)
    public List<AttachmentResponse> list(String conversationId, AuthenticatedUser user) {
        requireConversation(conversationId, user);
        return attachmentRepository.findByConversationIdOrderByCreatedAtAsc(conversationId)
                .stream()
                .map(AssistantAttachmentService::toResponse)
                .toList();
    }

    /**
     * Elimina un allegato (riga + file su disco) da una conversazione del chiamante.
     *
     * @throws ResourceNotFoundException 404 se la conversazione o l'allegato non è del chiamante
     */
    @Transactional
    public void delete(String conversationId, String attachmentId, AuthenticatedUser user) {
        requireConversation(conversationId, user);
        AssistantAttachment attachment = attachmentRepository
                .findByIdAndConversationId(attachmentId, conversationId)
                .orElseThrow(() -> new ResourceNotFoundException("Allegato non trovato"));
        deleteFile(conversationId, attachmentId);
        attachmentRepository.delete(attachment);
    }

    /**
     * Cascata alla {@code DELETE /api/assistant/conversations/{id}} (AG8):
     * elimina i file su disco e le riga degli allegati della conversazione.
     * Chiamato dal servizio conversazioni dopo aver verificato l'ownership.
     */
    @Transactional
    public void deleteAllForConversation(String conversationId) {
        List<AssistantAttachment> attachments =
                attachmentRepository.findByConversationId(conversationId);
        for (AssistantAttachment attachment : attachments) {
            deleteFile(conversationId, attachment.getId());
        }
        if (!attachments.isEmpty()) {
            attachmentRepository.deleteAll(attachments);
        }
    }

    /**
     * AG8 (TAG8.2): risolve gli allegati da allegare a un turno di chat:
     * la conversazione e ogni allegato devono appartenere al chiamante
     * (404 se sconosciuti o altrui).
     *
     * @throws ResourceNotFoundException 404 se la conversazione o un allegato non è del chiamante
     */
    @Transactional(readOnly = true)
    public List<AssistantAttachment> resolveForChat(String conversationId, AuthenticatedUser user, List<String> attachmentIds) {
        requireConversation(conversationId, user);
        List<AssistantAttachment> result = new ArrayList<>();
        for (String attachmentId : attachmentIds) {
            AssistantAttachment attachment = attachmentRepository
                    .findByIdAndConversationId(attachmentId, conversationId)
                    .orElseThrow(() -> new ResourceNotFoundException("Allegato non trovato"));
            result.add(attachment);
        }
        return result;
    }

    /**
     * AG8 (TAG8.2): estrae il testo di un documento allegato — TXT/CSV/MD
     * letti direttamente come UTF-8, PDF via PDFBox — troncato a
     * {@link #MAX_EXTRACTED_CHARS} caratteri (limite di contesto per il modello).
     *
     * @throws BusinessException 400 se il file non è leggibile
     */
    public String extractText(AssistantAttachment attachment) {
        Path file = storageDir.resolve(attachment.getConversationId()).resolve(attachment.getId());
        String text;
        if ("application/pdf".equals(attachment.getContentType())) {
            text = extractPdfText(file);
        } else {
            try {
                text = Files.readString(file, java.nio.charset.StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new BusinessException("Impossibile leggere l'allegato: " + attachment.getFilename());
            }
        }
        return text.length() > MAX_EXTRACTED_CHARS
                ? text.substring(0, MAX_EXTRACTED_CHARS)
                : text;
    }

    /**
     * AG8 (TAG8.2): immagine allegata come data URL base64
     * ({@code data:<contentType>;base64,...}) per il provider vision.
     *
     * @throws BusinessException 400 se il file non è leggibile
     */
    public String imageDataUrl(AssistantAttachment attachment) {
        Path file = storageDir.resolve(attachment.getConversationId()).resolve(attachment.getId());
        try {
            byte[] bytes = Files.readAllBytes(file);
            return "data:" + attachment.getContentType() + ";base64," + Base64.getEncoder().encodeToString(bytes);
        } catch (IOException e) {
            throw new BusinessException("Impossibile leggere l'allegato: " + attachment.getFilename());
        }
    }

    /** AG8 (TAG8.2): testo di un PDF via PDFBox. */
    private static String extractPdfText(Path file) {
        try (PDDocument document = Loader.loadPDF(file.toFile())) {
            return new PDFTextStripper().getText(document);
        } catch (IOException e) {
            throw new BusinessException("Impossibile leggere il PDF: " + file.getFileName());
        }
    }

    /** Conversazione del chiamante per id, altrimenti 404 (stesso pattern AG6). */
    private AssistantConversation requireConversation(String conversationId, AuthenticatedUser user) {
        return conversationRepository.findByIdAndUserId(conversationId, user.id())
                .orElseThrow(() -> new ResourceNotFoundException("Conversazione non trovata"));
    }

    /** contentType derivato dall'estensione; estensione non ammessa → 400. */
    private static String allowedContentType(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            throw new BusinessException("Tipo di file non supportato");
        }
        String extension = filename.substring(dot + 1).toLowerCase(Locale.ROOT);
        String contentType = ALLOWED_TYPES.get(extension);
        if (contentType == null) {
            throw new BusinessException("Tipo di file non supportato");
        }
        return contentType;
    }

    /** Rimuove il file su disco (silenzioso se già assente). */
    private void deleteFile(String conversationId, String attachmentId) {
        try {
            Files.deleteIfExists(storageDir.resolve(conversationId).resolve(attachmentId));
        } catch (IOException e) {
            log.warn("Impossibile eliminare il file dell'allegato {}: {}", attachmentId, e.getMessage());
        }
    }

    private static AttachmentResponse toResponse(AssistantAttachment attachment) {
        return new AttachmentResponse(
                attachment.getId(),
                attachment.getConversationId(),
                attachment.getFilename(),
                attachment.getContentType(),
                attachment.getSize(),
                attachment.getCreatedAt());
    }
}
