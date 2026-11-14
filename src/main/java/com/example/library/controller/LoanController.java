package com.example.library.controller;

import com.example.library.dto.LoanRequest;
import com.example.library.dto.LoanResponse;
import com.example.library.service.LoanService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/loans")
public class LoanController {

    private final LoanService loanService;

    // T1.3: constructor injection, nessun @Autowired sui campi
    public LoanController(LoanService loanService) {
        this.loanService = loanService;
    }

    // GET /api/loans - elenco di tutti i prestiti
    @GetMapping
    public ResponseEntity<List<LoanResponse>> getAllLoans() {
        return ResponseEntity.ok(loanService.findAll());
    }

    // GET /api/loans/{id} - singolo prestito per ID
    @GetMapping("/{id}")
    public ResponseEntity<LoanResponse> getLoanById(@PathVariable Long id) {
        return ResponseEntity.ok(loanService.findById(id));
    }

    // POST /api/loans - crea un nuovo prestito (check-out)
    // T1.4: nessun try/catch — gli errori sono gestiti dal GlobalExceptionHandler
    @PostMapping
    public ResponseEntity<LoanResponse> createLoan(@Valid @RequestBody LoanRequest loan) {
        LoanResponse saved = loanService.save(loan);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    // POST /api/loans/{id}/return - restituisce un prestito
    // T1.4: nessun try/catch — gli errori sono gestiti dal GlobalExceptionHandler
    @PostMapping("/{id}/return")
    public ResponseEntity<LoanResponse> returnLoan(@PathVariable Long id) {
        return ResponseEntity.ok(loanService.returnLoan(id));
    }

    // GET /api/loans/member/{name} - prestiti per nome dell'iscritto (alias, rimosso in M5)
    @GetMapping("/member/{name}")
    public ResponseEntity<List<LoanResponse>> getLoansByMember(@PathVariable String name) {
        return ResponseEntity.ok(loanService.findByMember(name));
    }
}
