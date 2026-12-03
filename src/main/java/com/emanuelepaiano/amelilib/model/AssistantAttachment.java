package com.emanuelepaiano.amelielib.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * AG8 (TAG8.1): allegato di una conversazione dell'assistente (immagine o
 * documento da analizzare). L'id è un UUID (stringa) generato dal server;
 * il file binario vive su disco in
 * {@code <attachments-dir>/<conversationId>/<id>} (fuori dal DB business,
 * stesso pattern dei template NS2), qui sono conservati solo i metadati.
 * La conversazione di appartenenza è identificata da {@code conversationId}
 * (l'ownership è quella della conversazione, AG6).
 */
@Entity
@Table(name = "assistant_attachment")
public class AssistantAttachment {

    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "conversation_id", nullable = false, length = 36)
    private String conversationId;

    @Column(nullable = false, length = 255)
    private String filename;

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @Column(nullable = false)
    private long size;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected AssistantAttachment() {
    }

    public AssistantAttachment(String id, String conversationId, String filename,
                              String contentType, long size, LocalDateTime createdAt) {
        this.id = id;
        this.conversationId = conversationId;
        this.filename = filename;
        this.contentType = contentType;
        this.size = size;
        this.createdAt = createdAt;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getConversationId() { return conversationId; }
    public void setConversationId(String conversationId) { this.conversationId = conversationId; }

    public String getFilename() { return filename; }
    public void setFilename(String filename) { this.filename = filename; }

    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }

    public long getSize() { return size; }
    public void setSize(long size) { this.size = size; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
