package com.example.library.controller;

import com.example.library.dto.LoanRequest;
import com.example.library.dto.LoanResponse;
import com.example.library.model.LoanStatus;
import com.example.library.service.LoanService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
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

    // T2.4/T2.6: GET /api/loans?status=&overdue=&page=&size=
    @GetMapping
    public ResponseEntity<Page<LoanResponse>> getAllLoans(
            @RequestParam(required = false) LoanStatus status,
            @RequestParam(required = false) Boolean overdue,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(loanService.findAll(status, overdue, page, size));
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

    // T2.1: DEPRECATO — l'endpoint sostitutivo è GET /api/members/{id}/loans.
    // Mantenuto per compatibilità e rimosso in M5.
    @Deprecated
    @GetMapping("/member/{name}")
    public ResponseEntity<List<LoanResponse>> getLoansByMember(@PathVariable String name) {
        return ResponseEntity.ok(loanService.findByMember(name));
    }
}
