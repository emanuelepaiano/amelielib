package com.emanuelepaiano.amelielib.repository;

import com.emanuelepaiano.amelielib.model.AssistantConversation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * AG6 (TAG6.1): repository delle conversazioni persistenti dell'assistente.
 */
public interface AssistantConversationRepository extends JpaRepository<AssistantConversation, String> {

    /** Conversazioni del chiamante, ordinate per updatedAt decrescente (paginato). */
    Page<AssistantConversation> findByUserIdOrderByUpdatedAtDesc(Long userId, Pageable pageable);

    /** Conversazione del chiamante per id (vuota se sconosciuta o di un altro utente). */
    Optional<AssistantConversation> findByIdAndUserId(String id, Long userId);
}
