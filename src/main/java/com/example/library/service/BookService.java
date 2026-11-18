package com.example.library.service;

import com.example.library.dto.BookRequest;
import com.example.library.dto.BookResponse;
import com.example.library.exception.BusinessException;
import com.example.library.exception.ResourceNotFoundException;
import com.example.library.model.Book;
import com.example.library.model.BookStatus;
import com.example.library.model.Loan;
import com.example.library.model.LoanStatus;
import com.example.library.repository.BookRepository;
import com.example.library.repository.LoanRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class BookService {

    private final BookRepository bookRepository;
    private final LoanRepository loanRepository;

    // T1.3: constructor injection, nessun @Autowired sui campi
    public BookService(BookRepository bookRepository, LoanRepository loanRepository) {
        this.bookRepository = bookRepository;
        this.loanRepository = loanRepository;
    }

    // FE6 (TFE6.1): campi ordinabili lato API (whitelist; campo non ordinabile → 400)
    // AM6: `genre` aggiunto alla whitelist
    private static final Set<String> SORTABLE = Set.of("title", "author", "publishedDate", "genre", "status");

    // T2.6: ricerca con filtri (title contiene, status) e paginazione; FE6: ordine via `sort`
    // FE7: availableCopies calcolata in batch (una sola query per la pagina)
    // FE8: filtro language (sottoset case-insensitive, stesso pattern di title)
    // AM6: filtro genre (sottoset case-insensitive, stesso pattern di title/language)
    public Page<BookResponse> findAll(String title, String language, String genre, BookStatus status,
                                      int page, int size, String sort) {
        Specification<Book> spec = buildSpecification(title, language, genre, status);
        Page<Book> books = bookRepository.findAll(spec,
                PageRequest.of(page, size, SortSpec.parse(sort, SORTABLE)));
        Map<Long, Long> activeByBook = countActiveLoans(
                books.getContent().stream().map(Book::getId).toList());
        return books.map(book -> toResponse(book, activeByBook.getOrDefault(book.getId(), 0L)));
    }

    /** FE7: prestiti PENDING per i libri della pagina (una query batch). */
    private Map<Long, Long> countActiveLoans(List<Long> bookIds) {
        if (bookIds.isEmpty()) {
            return Map.of();
        }
        return loanRepository.findAllByBookIdInAndStatus(bookIds, LoanStatus.PENDING).stream()
                .collect(Collectors.groupingBy(Loan::getBookId, Collectors.counting()));
    }

    private Specification<Book> buildSpecification(String title, String language, String genre, BookStatus status) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (title != null && !title.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("title")),
                        "%" + title.trim().toLowerCase() + "%"));
            }
            // FE8: sottoset case-insensitive, stesso pattern del filtro title
            if (language != null && !language.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("language")),
                        "%" + language.trim().toLowerCase() + "%"));
            }
            // AM6: sottoset case-insensitive, stesso pattern del filtro title
            if (genre != null && !genre.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("genre")),
                        "%" + genre.trim().toLowerCase() + "%"));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return predicates.isEmpty() ? cb.conjunction()
                    : cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    // FE7: availableCopies derivata dal numero di prestiti PENDING sul libro
    public BookResponse findById(Long id) {
        return bookRepository.findById(id)
                .map(book -> toResponse(book, loanRepository.countByBookIdAndStatus(id, LoanStatus.PENDING)))
                .orElseThrow(() -> new ResourceNotFoundException("Libro non trovato con ID " + id));
    }

    // T1.8: transazione sui metodi writer
    @Transactional
    public BookResponse save(BookRequest request) {
        Book book = new Book(request.title(), request.author(), request.isbn(),
                              request.publishedDate(), request.genre(), request.status());
        book.setCopies(request.copies() != null ? request.copies() : 1);
        // FE8: language opzionale (assente → null)
        book.setLanguage(request.language());
        // AM6: description opzionale (assente → null)
        book.setDescription(request.description());
        Book saved = bookRepository.save(book);
        return toResponse(saved, 0);
    }

    // T1.6 (B-14): l'aggiornamento accetta un unico DTO, non 7 parametri
    @Transactional
    public BookResponse update(Long id, BookRequest request) {
        Book book = bookRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Libro non trovato con ID " + id));
        book.setTitle(request.title());
        book.setAuthor(request.author());
        book.setIsbn(request.isbn());
        book.setPublishedDate(request.publishedDate());
        book.setGenre(request.genre());
        book.setStatus(request.status());
        // FE8: language aggiornato dal DTO (assente → null)
        book.setLanguage(request.language());
        // AM6: description aggiornata dal DTO (assente → null)
        book.setDescription(request.description());
        // FE7: copies assente → invariata
        if (request.copies() != null) {
            book.setCopies(request.copies());
        }
        Book saved = bookRepository.save(book);
        return toResponse(saved, loanRepository.countByBookIdAndStatus(id, LoanStatus.PENDING));
    }

    // T2.5: un libro con prestiti attivi (PENDING) non può essere eliminato
    @Transactional
    public void delete(Long id) {
        if (!bookRepository.existsById(id)) {
            throw new ResourceNotFoundException("Libro non trovato con ID " + id);
        }
        if (loanRepository.findActiveByBookId(id).isPresent()) {
            throw new BusinessException(
                    "Impossibile eliminare il libro con ID " + id + ": ha prestiti in corso.");
        }
        bookRepository.deleteById(id);
    }

    // FE7: arricchisce il libro con il totale copie e le copie disponibili
    // (derivati: copie − prestiti PENDING; i dati pre-FE7 con NULL sono letti come 1).
    private BookResponse toResponse(Book book, long activeLoans) {
        int copies = book.copiesOrOne();
        int available = Math.max(0, copies - (int) activeLoans);
        return new BookResponse(book.getId(), book.getTitle(), book.getAuthor(), book.getIsbn(),
                                book.getPublishedDate(), book.getGenre(), book.getStatus(),
                                copies, available, book.getLanguage(), book.getDescription());
    }
}
