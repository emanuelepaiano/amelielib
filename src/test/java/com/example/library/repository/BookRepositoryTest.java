package com.example.library.repository;

import com.example.library.model.Book;
import com.example.library.model.BookStatus;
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
        Book book = new Book(title, "Autore", "isbn", LocalDate.now(), "Fantasy", status);
        return bookRepository.save(book);
    }

    // Stessa logica di BookService.buildSpecification, replicata qui per testare la query
    private Specification<Book> spec(String title, BookStatus status) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new java.util.ArrayList<>();
            if (title != null && !title.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("title")), "%" + title.trim().toLowerCase() + "%"));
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

        Page<Book> page = bookRepository.findAll(spec("rosa", null), PageRequest.of(0, 10));

        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getContent().get(0).getTitle()).isEqualTo("Il Nome della Rosa");
    }

    @Test
    void findAll_conStatoFiltraPerStato() {
        saveBook("Dune", BookStatus.AVAILABLE);
        saveBook("Il Nome della Rosa", BookStatus.CHECKED_OUT);

        Page<Book> page = bookRepository.findAll(spec(null, BookStatus.CHECKED_OUT), PageRequest.of(0, 10));

        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getContent().get(0).getStatus()).isEqualTo(BookStatus.CHECKED_OUT);
    }

    @Test
    void findAll_conEntrambiIFiltri_applicaEntrambi() {
        saveBook("Dune", BookStatus.AVAILABLE);
        saveBook("Dune Messiah", BookStatus.CHECKED_OUT);
        saveBook("Il Nome della Rosa", BookStatus.CHECKED_OUT);

        Page<Book> page = bookRepository.findAll(spec("dune", BookStatus.CHECKED_OUT), PageRequest.of(0, 10));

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

    @Test
    void findAll_senzaFiltri_conPaginazione_rispettaSize() {
        for (int i = 0; i < 12; i++) {
            saveBook("Libro " + i, BookStatus.AVAILABLE);
        }

        Page<Book> page0 = bookRepository.findAll(spec(null, null), PageRequest.of(0, 10));
        Page<Book> page1 = bookRepository.findAll(spec(null, null), PageRequest.of(1, 10));

        assertThat(page0.getTotalElements()).isEqualTo(12);
        assertThat(page0.getContent()).hasSize(10);
        assertThat(page1.getContent()).hasSize(2);
    }
}
