package com.example.library.controller;

import com.example.library.dto.BookRequest;
import com.example.library.dto.BookResponse;
import com.example.library.model.BookStatus;
import com.example.library.service.BookService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

// T2.6: l'elenco libri supporta filtri (title, status) e paginazione (page, size)
@RestController
@RequestMapping("/api/books")
public class BookController {

    private final BookService bookService;

    // T1.3: constructor injection, nessun @Autowired sui campi
    public BookController(BookService bookService) {
        this.bookService = bookService;
    }

    // GET /api/books?title=&status=&page=&size= - elenco (paginato) di libri
    @GetMapping
    public ResponseEntity<Page<BookResponse>> getAllBooks(
            @RequestParam(required = false) String title,
            @RequestParam(required = false) BookStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(bookService.findAll(title, status, page, size));
    }

    // GET /api/books/{id} - singolo libro per ID
    @GetMapping("/{id}")
    public ResponseEntity<BookResponse> getBookById(@PathVariable Long id) {
        return ResponseEntity.ok(bookService.findById(id));
    }

    // POST /api/books - crea un nuovo libro
    @PostMapping
    public ResponseEntity<BookResponse> createBook(@Valid @RequestBody BookRequest book) {
        BookResponse saved = bookService.save(book);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    // PUT /api/books/{id} - aggiorna un libro esistente
    @PutMapping("/{id}")
    public ResponseEntity<BookResponse> updateBook(@PathVariable Long id,
                                                     @Valid @RequestBody BookRequest book) {
        BookResponse updated = bookService.update(id, book);
        return ResponseEntity.ok(updated);
    }

    // DELETE /api/books/{id} - elimina un libro (400 se ha prestiti in corso, T2.5)
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteBook(@PathVariable Long id) {
        bookService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
