package com.emanuelepaiano.amelielib.repository;

import com.emanuelepaiano.amelielib.model.Book;
import com.emanuelepaiano.amelielib.model.BookStatus;
import jakarta.persistence.criteria.Predicate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * T3.3: test di slice (@DataJpaTest) di BookRepository —
 * filtri Specification (title contiene, status) e paginazione (T2.6).
 */
@DataJpaTest
class BookRepositoryTest {

    @Autowired
    private BookRepository bookRepository;

    private Book saveBook(String title, BookStatus status) {
        return saveBook(title, null, status);
    }

    private Book saveBook(String title, String language, BookStatus status) {
        return saveBook(title, "Fantasy", language, status);
    }

    private Book saveBook(String title, String genre, String language, BookStatus status) {
        Book book = new Book(title, "Autore", "isbn", LocalDate.now(), genre, status);
        book.setLanguage(language);
        return bookRepository.save(book);
    }

    // Stessa logica di BookService.buildSpecification, replicata qui per testare la query
    private Specification<Book> spec(String title, String language, String genre, BookStatus status) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new java.util.ArrayList<>();
            if (title != null && !title.isBlank()) {
                // S48: la ricerca titolo cerca anche nella descrizione
                String like = "%" + title.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), like),
                        cb.like(cb.lower(root.get("description")), like)));
            }
            if (language != null && !language.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("language")), "%" + language.trim().toLowerCase() + "%"));
            }
            if (genre != null && !genre.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("genre")), "%" + genre.trim().toLowerCase() + "%"));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return predicates.isEmpty() ? cb.conjunction() : cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    @Test
    void findAll_conTitoloFiltraPerSottosetStringa() {
        saveBook("Il Nome della Rosa", BookStatus.AVAILABLE);
        saveBook("Dune", BookStatus.AVAILABLE);

        Page<Book> page = bookRepository.findAll(spec("rosa", null, null, null), PageRequest.of(0, 10));

        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getContent().get(0).getTitle()).isEqualTo("Il Nome della Rosa");
    }

    @Test
    void findAll_conStatoFiltraPerStato() {
        saveBook("Dune", BookStatus.AVAILABLE);
        saveBook("Il Nome della Rosa", BookStatus.CHECKED_OUT);

        Page<Book> page = bookRepository.findAll(spec(null, null, null, BookStatus.CHECKED_OUT), PageRequest.of(0, 10));

        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getContent().get(0).getStatus()).isEqualTo(BookStatus.CHECKED_OUT);
    }

    @Test
    void findAll_conEntrambiIFiltri_applicaEntrambi() {
        saveBook("Dune", BookStatus.AVAILABLE);
        saveBook("Dune Messiah", BookStatus.CHECKED_OUT);
        saveBook("Il Nome della Rosa", BookStatus.CHECKED_OUT);

        Page<Book> page = bookRepository.findAll(spec("dune", null, null, BookStatus.CHECKED_OUT), PageRequest.of(0, 10));

        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getContent().get(0).getTitle()).isEqualTo("Dune Messiah");
    }

    @Test
    void findAllByTitleContainingIgnoreCase_cercaSottosetInsensibileAlCase() {
        Book match = bookRepository.save(
                new Book("Il Nome della Rosa", "Umberto Eco", "isbn", LocalDate.now(), "Romanzo", BookStatus.AVAILABLE));
        bookRepository.save(
                new Book("Dune", "Frank Herbert", "isbn", LocalDate.now(), "Fantasy", BookStatus.AVAILABLE));

        List<Book> result = bookRepository.findAllByTitleContainingIgnoreCase("Rosa");

        assertThat(result).containsExactly(match);
    }

    @Test
    void findAllByAuthorContainingIgnoreCase_cercaSottosetInsensibileAlCase() {
        Book match = bookRepository.save(
                new Book("Dune", "Frank Herbert", "isbn", LocalDate.now(), "Fantasy", BookStatus.AVAILABLE));
        bookRepository.save(
                new Book("Il Nome della Rosa", "Umberto Eco", "isbn", LocalDate.now(), "Romanzo", BookStatus.AVAILABLE));

        List<Book> result = bookRepository.findAllByAuthorContainingIgnoreCase("herbert");

        assertThat(result).containsExactly(match);
    }

    // ---- FE8 (TFE8.4): filtro language (sottoset case-insensitive) -------------

    @Test
    void findAll_conLinguaFiltraPerSottosetInsensibileAlCase() {
        saveBook("Il Nome della Rosa", "Italiano", BookStatus.AVAILABLE);
        saveBook("Dune", "English", BookStatus.AVAILABLE);

        Page<Book> page = bookRepository.findAll(spec(null, "ita", null, null), PageRequest.of(0, 10));

        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getContent().get(0).getTitle()).isEqualTo("Il Nome della Rosa");
    }

    @Test
    void findAll_conLinguaEStato_applicaEntrambi() {
        saveBook("Dune", "English", BookStatus.AVAILABLE);
        saveBook("Dune Messiah", "English", BookStatus.CHECKED_OUT);
        saveBook("Il Nome della Rosa", "Italiano", BookStatus.CHECKED_OUT);

        Page<Book> page = bookRepository.findAll(spec(null, "eng", null, BookStatus.CHECKED_OUT), PageRequest.of(0, 10));

        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getContent().get(0).getTitle()).isEqualTo("Dune Messiah");
    }

    // ---- AM6 (TAM6.3): filtro genre (sottoset case-insensitive) --------------------

    @Test
    void findAll_conGenereFiltraPerSottosetInsensibileAlCase() {
        saveBook("Dune", "Fantasy", null, BookStatus.AVAILABLE);
        saveBook("Il Nome della Rosa", "Romanzo storico", null, BookStatus.AVAILABLE);

        Page<Book> page = bookRepository.findAll(spec(null, null, "fant", null), PageRequest.of(0, 10));

        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getContent().get(0).getTitle()).isEqualTo("Dune");
    }

    @Test
    void findAll_conGenereEStato_applicaEntrambi() {
        saveBook("Dune", "Fantasy", null, BookStatus.AVAILABLE);
        saveBook("Dune Messiah", "Fantasy", null, BookStatus.CHECKED_OUT);
        saveBook("Il Nome della Rosa", "Romanzo storico", null, BookStatus.CHECKED_OUT);

        Page<Book> page = bookRepository.findAll(spec(null, null, "fant", BookStatus.CHECKED_OUT), PageRequest.of(0, 10));

        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getContent().get(0).getTitle()).isEqualTo("Dune Messiah");
    }

    @Test
    void findAll_senzaFiltri_conPaginazione_rispettaSize() {
        for (int i = 0; i < 12; i++) {
            saveBook("Libro " + i, BookStatus.AVAILABLE);
        }

        Page<Book> page0 = bookRepository.findAll(spec(null, null, null, null), PageRequest.of(0, 10));
        Page<Book> page1 = bookRepository.findAll(spec(null, null, null, null), PageRequest.of(1, 10));

        assertThat(page0.getTotalElements()).isEqualTo(12);
        assertThat(page0.getContent()).hasSize(10);
        assertThat(page1.getContent()).hasSize(2);
    }

    // ---- S48: la ricerca per titolo cerca anche nella descrizione ------------------

    private Book saveBookWithDescription(String title, String description, BookStatus status) {
        Book book = new Book(title, "Autore", "isbn", LocalDate.now(), "Fantasy", status);
        book.setDescription(description);
        return bookRepository.save(book);
    }

    @Test
    void findAll_conTitoloCercaAncheNellaDescrizione() {
        saveBookWithDescription("Un certo giorno", "Storia ambientata nel deserto di Arrakis.", BookStatus.AVAILABLE);
        saveBook("Dune", BookStatus.AVAILABLE);

        // "arrakis" compare solo nella descrizione
        Page<Book> page = bookRepository.findAll(spec("arrakis", null, null, null), PageRequest.of(0, 10));

        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getContent().get(0).getTitle()).isEqualTo("Un certo giorno");
    }

    @Test
    void findAll_conTitoloNellaDescrizione_insensibileAlCase() {
        saveBookWithDescription("Un certo giorno", "Storia ambientata nel Deserto di Arrakis.", BookStatus.AVAILABLE);

        Page<Book> page = bookRepository.findAll(spec("DESErto", null, null, null), PageRequest.of(0, 10));

        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getContent().get(0).getTitle()).isEqualTo("Un certo giorno");
    }

    // ---- AM7 (TAM7.3): conteggio libri per posizione (guard delete) -------------

    @Test
    void countByLocationId_contaSoloILibriConQuellaPosizione() {
        Book positioned = saveBook("Dune", BookStatus.AVAILABLE);
        positioned.setLocationId(7L);
        bookRepository.save(positioned);
        Book other = saveBook("Dune Messiah", BookStatus.AVAILABLE);
        other.setLocationId(8L);
        bookRepository.save(other);
        saveBook("Il Nome della Rosa", BookStatus.AVAILABLE);

        assertThat(bookRepository.countByLocationId(7L)).isEqualTo(1L);
        assertThat(bookRepository.countByLocationId(99L)).isZero();
    }
}
