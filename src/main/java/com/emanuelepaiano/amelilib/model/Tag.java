package com.emanuelepaiano.amelielib.model;

import jakarta.persistence.*;

/**
 * AM15: tag (etichetta) applicabile a uno o più libri.
 * Il nome è normalizzato in minuscolo e unico (case-insensitive) —
 * l'univocità è garantita da una colonna `unique` sul nome normalizzato,
 * portabile su H2/SQLite/PostgreSQL/MySQL (nessun collation dipendente dal DB).
 * Associazione molti-a-molti con i libri tramite la join table `book_tag`
 * (definita su {@link Book#getTags()}); nessun record di default.
 */
@Entity
@Table(name = "tag")
public class Tag {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Normalizzato in minuscolo; unico (case-insensitive)
    @Column(nullable = false, length = 50, unique = true)
    private String name;

    public Tag() {
    }

    public Tag(String name) {
        this.name = name;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
}
