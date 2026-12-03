package com.emanuelepaiano.amelielib.repository;

import com.emanuelepaiano.amelielib.model.AssistantAttachment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * AG8 (TAG8.1): repository degli allegati delle conversazioni dell'assistente.
 */
public interface AssistantAttachmentRepository extends JpaRepository<AssistantAttachment, String> {

    /** Allegati di una conversazione, in ordine cronologico (per l'elenco). */
    List<AssistantAttachment> findByConversationIdOrderByCreatedAtAsc(String conversationId);

    /** Allegato di una conversazione per id (vuoto se sconosciuto o di un'altra conversazione). */
    Optional<AssistantAttachment> findByIdAndConversationId(String id, String conversationId);

    /** Tutti gli allegati di una conversazione (per la cascata alla delete). */
    List<AssistantAttachment> findByConversationId(String conversationId);
}
