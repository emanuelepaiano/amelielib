package com.emanuelepaiano.amelielib.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/**
 * FE9: utente di autenticazione. La password è conservata solo come hash
 * SHA-256 con salt casuale per utente (mai in chiaro).
 */
@Entity
@Table(name = "app_user") // B-26: "user" è keyword riservata in H2
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    private String username;

    @Column(nullable = false)
    private String salt;

    @Column(nullable = false)
    private String passwordHash;

    // AM2: enum persistita come stringa (i valori esistenti "ADMIN" restano leggibili)
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false)
    private Role role;

    // AM2 (TAM2.4): stato attivo dell'utente. NULL per le righe pre-AM2 → letta come true
    private Boolean active = true;

    // AV1: avatar utente opzionale (data URL base64, tipi png/jpeg/webp/gif, max 256 KB);
    // NULL → la UI mostra l'iniziale del nome utente
    @Column(name = "avatar", columnDefinition = "TEXT")
    private String avatar;

    private LocalDateTime createdAt;

    public User() {}

    public User(String username, String salt, String passwordHash, Role role) {
        this.username = username;
        this.salt = salt;
        this.passwordHash = passwordHash;
        this.role = role;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getSalt() { return salt; }
    public void setSalt(String salt) { this.salt = salt; }

    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }

    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }

    // AM2 (TAM2.4): le righe pre-AM2 con NULL restano attive
    public boolean isActive() { return active == null || active; }
    public void setActive(Boolean active) { this.active = active; }

    public String getAvatar() { return avatar; }
    public void setAvatar(String avatar) { this.avatar = avatar; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
