package com.example.library.service;

import com.example.library.dto.BookRequest;
import com.example.library.dto.BookResponse;
import com.example.library.exception.ResourceNotFoundException;
import com.example.library.model.Book;
import com.example.library.repository.BookRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class BookService {

    private final BookRepository bookRepository;

    // T1.3: constructor injection, nessun @Autowired sui campi
    public BookService(BookRepository bookRepository) {
        this.bookRepository = bookRepository;
    }

    public List<BookResponse> findAll() {
        return bookRepository.findAll().stream().map(this::toResponse).toList();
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

    @Transactional
    public void delete(Long id) {
        if (!bookRepository.existsById(id)) {
            throw new ResourceNotFoundException("Libro non trovato con ID " + id);
        }
        bookRepository.deleteById(id);
    }

    private BookResponse toResponse(Book book) {
        return new BookResponse(book.getId(), book.getTitle(), book.getAuthor(), book.getIsbn(),
                                book.getPublishedDate(), book.getGenre(), book.getStatus());
    }
}
