package com.emanuelepaiano.amelielib.model;

import com.emanuelepaiano.amelielib.agent.ChatMessage;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * AG6 (TAG6.1): conversazione persistente dell'assistente in-app.
 * L'id è un UUID (stringa) generato dal server; il proprietario è l'utente
 * autenticato ({@code userId}). Il titolo è il primo messaggio utente
 * troncato (nessuna chiamata LLM aggiuntiva). I messaggi sono conservati in
 * una colonna JSON TEXT (multi-DB: H2/SQLite/PostgreSQL/MySQL): il DB tiene
 * lo storico completo, la finestra LLM è gli ultimi 40 messaggi.
 */
@Entity
@Table(name = "assistant_conversation")
public class AssistantConversation {

    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(length = 200)
    private String title;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    // AG6 (TAG6.1): storico completo della conversazione (coppie user/assistant)
    // serializzato come JSON in una colonna TEXT
    @Convert(converter = ChatMessageListConverter.class)
    @Column(columnDefinition = "TEXT")
    private List<ChatMessage> messages = new ArrayList<>();

    protected AssistantConversation() {
    }

    public AssistantConversation(String id, Long userId, LocalDateTime createdAt) {
        this.id = id;
        this.userId = userId;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
        this.messages = new ArrayList<>();
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }

    public List<ChatMessage> getMessages() { return messages; }
    public void setMessages(List<ChatMessage> messages) { this.messages = messages; }
}
