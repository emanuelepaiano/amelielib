package com.emanuelepaiano.amelielib.model;

import jakarta.persistence.*;

/**
 * AM7: posizione di un libro nella biblioteca (scaffale/corridio).
 * Associazione molti-a-uno con i libri: `Book.locationId` nullable —
 * nessun record generico di default, i libri possono restare senza posizione.
 */
@Entity
@Table(name = "location")
public class Location {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    // Corridio (es. "Corridoio A"); opzionale
    @Column(length = 100)
    private String corridor;

    public Location() {
    }

    /** Display composto: "Corridoio A · Scaffale 3" (o solo il nome senza corridio). */
    public String displayName() {
        if (corridor != null && !corridor.isBlank()) {
            return corridor.trim() + " · " + name;
        }
        return name;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getCorridor() { return corridor; }
    public void setCorridor(String corridor) { this.corridor = corridor; }
}
