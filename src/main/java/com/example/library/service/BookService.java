package com.example.library.service;

import com.example.library.dto.BookRequest;
import com.example.library.dto.BookResponse;
import com.example.library.exception.ResourceNotFoundException;
import com.example.library.model.Book;
import com.example.library.model.BookStatus;
import com.example.library.repository.BookRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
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

    public BookResponse save(BookRequest request) {
        Book book = new Book(request.title(), request.author(), request.isbn(),
                              request.publishedDate(), request.genre(), request.status());
        return toResponse(bookRepository.save(book));
    }

    // Firma ancora con parametri singoli: diventa un unico DTO nel task T1.6 (B-14)
    public BookResponse update(Long id, String title, String author, String isbn,
                               LocalDate publishedDate, String genre, BookStatus status) {
        Book book = bookRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Libro non trovato con ID " + id));
        book.setTitle(title);
        book.setAuthor(author);
        book.setIsbn(isbn);
        book.setPublishedDate(publishedDate);
        book.setGenre(genre);
        book.setStatus(status);
        return toResponse(bookRepository.save(book));
    }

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
