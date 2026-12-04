package com.emanuelepaiano.amelielib.controller;

import com.emanuelepaiano.amelielib.dto.BookRequest;
import com.emanuelepaiano.amelielib.dto.BookResponse;
import com.emanuelepaiano.amelielib.model.BookStatus;
import com.emanuelepaiano.amelielib.service.BookService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

// T2.6: l'elenco libri supporta filtri (title, status) e paginazione (page, size)
@Tag(name = "Libri", description = "CRUD dei libri con stato (AVAILABLE, CHECKED_OUT, RETURNED)")
@RestController
@RequestMapping("/api/books")
public class BookController {

    private final BookService bookService;

    // T1.3: constructor injection, nessun @Autowired sui campi
    public BookController(BookService bookService) {
        this.bookService = bookService;
    }

    // GET /api/books?title=&language=&genre=&status=&locationId=&tag=&sort=&page=&size= - elenco (paginato) di libri
    // FE6 (TFE6.1): sort = "campo" oppure "campo,asc|desc" (campi: title, author, publishedDate, genre, status)
    // FE8 (TFE8.2): language = sottoset case-insensitive sulla lingua del libro
    // AM6 (TAM6.1): genre = sottoset case-insensitive sul genere del libro
    // AM7 (TAM7.1): locationId = ID esatto della posizione
    // AM15 (TAG15.2): tag = nome esatto (case-insensitive) di un tag del libro
    @Operation(summary = "Elenco libri (paginato)", description = "Filtri: title, language e genre (sottoset, case-insensitive — title cerca anche nella description e nei nomi dei tag), status e locationId (ID esatto della posizione), tag (nome esatto, case-insensitive). Ordine: sort=campo oppure sort=campo,asc|desc (campi: title, author, publishedDate, genre, status; campo non ordinabile → 400). Parametri di pagina: page (default 0), size (default 10).")
    @GetMapping
    public ResponseEntity<Page<BookResponse>> getAllBooks(
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String language,
            @RequestParam(required = false) String genre,
            @RequestParam(required = false) BookStatus status,
            @RequestParam(required = false) Long locationId,
            @RequestParam(required = false) String tag,
            @RequestParam(required = false) String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(bookService.findAll(title, language, genre, status, locationId, tag, page, size, sort));
    }

    // GET /api/books/{id} - singolo libro per ID
    @Operation(summary = "Libro per ID")
    @GetMapping("/{id}")
    public ResponseEntity<BookResponse> getBookById(@PathVariable Long id) {
        return ResponseEntity.ok(bookService.findById(id));
    }

    // POST /api/books - crea un nuovo libro
    @Operation(summary = "Crea un libro", description = "title e author sono obbligatori; status di default AVAILABLE; publishedDate in formato ISO-8601 (yyyy-MM-dd); FE7: copies opzionale (≥ 1, default 1); FE8: language opzionale (es. \"Italiano\", \"English\"); AM6: description opzionale (riassunto/recensione, max 4000 caratteri); AM7: locationId opzionale (posizione esistente, altrimenti 400); AM15: tags opzionale (lista di nomi di tag esistenti, 400 se un nome non esiste).")
    @PostMapping
    public ResponseEntity<BookResponse> createBook(@Valid @RequestBody BookRequest book) {
        BookResponse saved = bookService.save(book);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    // PUT /api/books/{id} - aggiorna un libro esistente
    @Operation(summary = "Aggiorna un libro")
    @PutMapping("/{id}")
    public ResponseEntity<BookResponse> updateBook(@PathVariable Long id,
                                                     @Valid @RequestBody BookRequest book) {
        BookResponse updated = bookService.update(id, book);
        return ResponseEntity.ok(updated);
    }

    // DELETE /api/books/{id} - elimina un libro (400 se ha prestiti, T2.5 + Fix S58)
    @Operation(summary = "Elimina un libro", description = "400 se il libro ha prestiti associati (in qualunque stato: bloccare la deletion evita prestiti orfani che romperebbero l'import dei backup AM5).")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteBook(@PathVariable Long id) {
        bookService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
