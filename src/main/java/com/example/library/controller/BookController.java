package com.example.library.controller;

import com.example.library.dto.BookRequest;
import com.example.library.dto.BookResponse;
import com.example.library.service.BookService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/books")
public class BookController {

    private final BookService bookService;

    // T1.3: constructor injection, nessun @Autowired sui campi
    public BookController(BookService bookService) {
        this.bookService = bookService;
    }

    // GET /api/books - elenco di tutti i libri
    @GetMapping
    public ResponseEntity<List<BookResponse>> getAllBooks() {
        return ResponseEntity.ok(bookService.findAll());
    }

    // GET /api/books/{id} - singolo libro per ID
    @GetMapping("/{id}")
    public ResponseEntity<BookResponse> getBookById(@PathVariable Long id) {
        return ResponseEntity.ok(bookService.findById(id));
    }

    // POST /api/books - crea un nuovo libro
    @PostMapping
    public ResponseEntity<BookResponse> createBook(@RequestBody BookRequest book) {
        BookResponse saved = bookService.save(book);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    // PUT /api/books/{id} - aggiorna un libro esistente
    @PutMapping("/{id}")
    public ResponseEntity<BookResponse> updateBook(@PathVariable Long id,
                                                    @RequestBody BookRequest book) {
        BookResponse updated = bookService.update(id, book.title(), book.author(),
                                                   book.isbn(), book.publishedDate(),
                                                   book.genre(), book.status());
        return ResponseEntity.ok(updated);
    }

    // DELETE /api/books/{id} - elimina un libro
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteBook(@PathVariable Long id) {
        bookService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
