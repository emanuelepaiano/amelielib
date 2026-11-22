package com.emanuelepaiano.amelielib.controller;

import com.emanuelepaiano.amelielib.dto.LoanExtendRequest;
import com.emanuelepaiano.amelielib.dto.LoanRequest;
import com.emanuelepaiano.amelielib.dto.LoanResponse;
import com.emanuelepaiano.amelielib.model.LoanStatus;
import com.emanuelepaiano.amelielib.service.LoanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Prestiti", description = "Check-out e restituzione dei libri, con stato sincronizzato sul libro")
@RestController
@RequestMapping("/api/loans")
public class LoanController {

    private final LoanService loanService;

    // T1.3: constructor injection, nessun @Autowired sui campi
    public LoanController(LoanService loanService) {
        this.loanService = loanService;
    }

    // T2.4/T2.6: GET /api/loans?status=&overdue=&q=&sort=&page=&size=
    // FE5 (S17): q = ricerca (sottoset, case-insensitive) su titolo/autore del libro o nome/cognome dell'iscritto
    // FE6 (TFE6.1): sort = "campo" oppure "campo,asc|desc" (campi: id, checkoutDate, dueDate, returnDate, status)
    @Operation(summary = "Elenco prestiti (paginato)", description = "Filtri: status (PENDING, RETURNED), overdue=true (solo PENDING con dueDate nel passato), q (sottoset case-insensitive su titolo/autore del libro o nome/cognome dell'iscritto). Ordine: sort=campo oppure sort=campo,asc|desc (campi: id, checkoutDate, dueDate, returnDate, status; campo non ordinabile → 400). Parametri di pagina: page (default 0), size (default 10). Ogni prestito è arricchito con `bookTitle`, `memberName` e `locationName` (display della posizione del libro, AM7; null se il libro non ne ha); esposto anche `memberId` per il dettaglio dell'iscritto (UX3).")
    @GetMapping
    public ResponseEntity<Page<LoanResponse>> getAllLoans(
            @RequestParam(required = false) LoanStatus status,
            @RequestParam(required = false) Boolean overdue,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(loanService.findAll(status, overdue, q, page, size, sort));
    }

    // GET /api/loans/{id} - singolo prestito per ID
    @Operation(summary = "Prestito per ID", description = "Arricchito con titolo del libro, nome dell'iscritto, posizione del libro (`locationName`, null se assente) e flag overdue; esposto anche `memberId` per il dettaglio dell'iscritto (UX3).")
    @GetMapping("/{id}")
    public ResponseEntity<LoanResponse> getLoanById(@PathVariable Long id) {
        return ResponseEntity.ok(loanService.findById(id));
    }

    // POST /api/loans - crea un nuovo prestito (check-out)
    // T1.4: nessun try/catch — gli errori sono gestiti dal GlobalExceptionHandler
    @Operation(summary = "Check-out (crea un prestito)", description = "body: bookId e memberId obbligatori; checkoutDate di default oggi, dueDate di default oggi + durata predefinita del prestito (configurabile via /api/admin/advanced, default 14 giorni). FE7: prestito consentito finché i prestiti attivi sono < copie del libro; il libro resta CHECKED_OUT solo se nessuna copia è disponibile. 404 se libro/iscritto assenti, 400 se iscritto inattivo o senza copie disponibili.")
    @PostMapping
    public ResponseEntity<LoanResponse> createLoan(@Valid @RequestBody LoanRequest loan) {
        LoanResponse saved = loanService.save(loan);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    // POST /api/loans/{id}/return - restituisce un prestito
    // T1.4: nessun try/catch — gli errori sono gestiti dal GlobalExceptionHandler
    @Operation(summary = "Restituzione", description = "Imposta returnDate e riporta il libro ad AVAILABLE. 400 se il prestito è già stato restituito.")
    @PostMapping("/{id}/return")
    public ResponseEntity<LoanResponse> returnLoan(@PathVariable Long id) {
        return ResponseEntity.ok(loanService.returnLoan(id));
    }

    // POST /api/loans/{id}/extend - LE1: estende un prestito attivo a una nuova scadenza
    @Operation(summary = "Estensione del prestito",
            description = "body: dueDate (nuova data di scadenza, YYYY-MM-DD). Solo per prestiti PENDING non scaduti; "
                    + "la nuova data deve essere successiva a quella attuale → 400 altrimenti. 404 se il prestito è assente.")
    @PostMapping("/{id}/extend")
    public ResponseEntity<LoanResponse> extendLoan(
            @PathVariable Long id, @Valid @RequestBody LoanExtendRequest request) {
        return ResponseEntity.ok(loanService.extend(id, request.dueDate()));
    }
}
