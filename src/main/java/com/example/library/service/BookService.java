package com.example.library.service;

import com.example.library.dto.BookRequest;
import com.example.library.dto.BookResponse;
import com.example.library.exception.BusinessException;
import com.example.library.exception.ResourceNotFoundException;
import com.example.library.model.Book;
import com.example.library.model.BookStatus;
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
import java.util.Set;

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
    private static final Set<String> SORTABLE = Set.of("title", "author", "publishedDate", "status");

    // T2.6: ricerca con filtri (title contiene, status) e paginazione; FE6: ordine via `sort`
    public Page<BookResponse> findAll(String title, BookStatus status, int page, int size, String sort) {
        Specification<Book> spec = buildSpecification(title, status);
        Page<Book> books = bookRepository.findAll(spec,
                PageRequest.of(page, size, SortSpec.parse(sort, SORTABLE)));
        return books.map(this::toResponse);
    }

    private Specification<Book> buildSpecification(String title, BookStatus status) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (title != null && !title.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("title")),
                        "%" + title.trim().toLowerCase() + "%"));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return predicates.isEmpty() ? cb.conjunction()
                    : cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    public BookResponse findById(Long id) {
        return bookRepository.findById(id).map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Libro non trovato con ID " + id));
    }

    // T1.8: transazione sui metodi writer
    @Transactional
    public BookResponse save(BookRequest request) {
        Book book = new Book(request.title(), request.author(), request.isbn(),
                              request.publishedDate(), request.genre(), request.status());
        return toResponse(bookRepository.save(book));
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
        return toResponse(bookRepository.save(book));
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

    private BookResponse toResponse(Book book) {
        return new BookResponse(book.getId(), book.getTitle(), book.getAuthor(), book.getIsbn(),
                                book.getPublishedDate(), book.getGenre(), book.getStatus());
    }
}
