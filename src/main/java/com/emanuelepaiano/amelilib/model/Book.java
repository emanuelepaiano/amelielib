package com.emanuelepaiano.amelielib.model;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

@Entity
public class Book {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String title;
    private String author;
    private String isbn;
    private LocalDate publishedDate;
    private String genre;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private BookStatus status;

    // FE7: numero di copie del libro (default 1; i dati esistenti con NULL sono letti come 1)
    private Integer copies;

    // FE8: lingua del libro (es. "Italiano", "English"); opzionale
    private String language;

    // AM6: descrizione del libro (riassunto/recensione); opzionale, max 4000 caratteri
    @Column(length = 4000)
    private String description;

    // AM7: posizione del libro (scaffale/corridio); nullable — nessun record di default
    private Long locationId;

    // AM15: tag (etichette) applicabili al libro — molti-a-molti, join table `book_tag`
    // (lato proprietario: `book_id`/`tag_id`). Nessun record di default.
    @ManyToMany
    @JoinTable(name = "book_tag",
            joinColumns = @JoinColumn(name = "book_id"),
            inverseJoinColumns = @JoinColumn(name = "tag_id"))
    private Set<Tag> tags = new HashSet<>();

    public Book() {
        this.copies = 1;
    }

    public Book(String title, String author, String isbn, LocalDate publishedDate,
                String genre, BookStatus status) {
        this.title = title;
        this.author = author;
        this.isbn = isbn;
        this.publishedDate = publishedDate;
        this.genre = genre;
        this.status = status;
        this.copies = 1;
    }

    /** FE7: copie effettive (i dati pre-FE7 possono avere NULL → 1). */
    public int copiesOrOne() {
        return copies != null ? copies : 1;
    }

    // Getters e setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getAuthor() { return author; }
    public void setAuthor(String author) { this.author = author; }

    public String getIsbn() { return isbn; }
    public void setIsbn(String isbn) { this.isbn = isbn; }

    public LocalDate getPublishedDate() { return publishedDate; }
    public void setPublishedDate(LocalDate publishedDate) { this.publishedDate = publishedDate; }

    public String getGenre() { return genre; }
    public void setGenre(String genre) { this.genre = genre; }

    public BookStatus getStatus() { return status; }
    public void setStatus(BookStatus status) { this.status = status; }

    public Integer getCopies() { return copies; }
    public void setCopies(Integer copies) { this.copies = copies; }

    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public Long getLocationId() { return locationId; }
    public void setLocationId(Long locationId) { this.locationId = locationId; }

    public Set<Tag> getTags() { return tags; }
    public void setTags(Set<Tag> tags) { this.tags = tags; }
}
