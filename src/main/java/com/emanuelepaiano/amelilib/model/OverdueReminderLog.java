package com.emanuelepaiano.amelielib.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * OPS4 (TAG4.1): registro dei promemoria email inviati per i prestiti
 * scaduti — una riga per ogni promemoria effettivamente inviato (status
 * SENT), per iscritto. Usato per il cooldown per iscritto (intervallo
 * configurabile in giorni) e per l'idempotenza del job programmato.
 */
@Entity
@Table(name = "overdue_reminder_log")
public class OverdueReminderLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(name = "sent_at", nullable = false)
    private LocalDateTime sentAt;

    public OverdueReminderLog() {
    }

    public OverdueReminderLog(Long memberId, LocalDateTime sentAt) {
        this.memberId = memberId;
        this.sentAt = sentAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getMemberId() { return memberId; }
    public void setMemberId(Long memberId) { this.memberId = memberId; }

    public LocalDateTime getSentAt() { return sentAt; }
    public void setSentAt(LocalDateTime sentAt) { this.sentAt = sentAt; }
}
