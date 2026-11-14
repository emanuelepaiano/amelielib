package com.example.library.controller;

import com.example.library.dto.LoanResponse;
import com.example.library.dto.MemberRequest;
import com.example.library.dto.MemberResponse;
import com.example.library.service.LoanService;
import com.example.library.service.MemberService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/members")
public class MemberController {

    private final MemberService memberService;
    private final LoanService loanService;

    // T1.3: constructor injection, nessun @Autowired sui campi
    public MemberController(MemberService memberService, LoanService loanService) {
        this.memberService = memberService;
        this.loanService = loanService;
    }

    // T2.6: GET /api/members?firstName=&lastName=&active=&page=&size=
    @GetMapping
    public ResponseEntity<Page<MemberResponse>> getAllMembers(
            @RequestParam(required = false) String firstName,
            @RequestParam(required = false) String lastName,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(memberService.findAll(firstName, lastName, active, page, size));
    }

    // GET /api/members/{id} - singolo iscritto per ID
    @GetMapping("/{id}")
    public ResponseEntity<MemberResponse> getMemberById(@PathVariable Long id) {
        return ResponseEntity.ok(memberService.findById(id));
    }

    // T2.1: GET /api/members/{id}/loans - prestiti di un iscritto (sostituisce
    // l'alias /api/loans/member/{name}, deprecato e rimosso in M5)
    @GetMapping("/{id}/loans")
    public ResponseEntity<List<LoanResponse>> getLoansByMember(@PathVariable Long id) {
        return ResponseEntity.ok(loanService.findByMemberId(id));
    }

    // POST /api/members - crea un nuovo iscritto
    @PostMapping
    public ResponseEntity<MemberResponse> createMember(@Valid @RequestBody MemberRequest member) {
        MemberResponse saved = memberService.save(member);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    // PUT /api/members/{id} - aggiorna un iscritto
    @PutMapping("/{id}")
    public ResponseEntity<MemberResponse> updateMember(@PathVariable Long id,
                                                         @Valid @RequestBody MemberRequest member) {
        MemberResponse updated = memberService.update(id, member.firstName(),
                                                        member.lastName(),
                                                        member.email(),
                                                        member.phone());
        return ResponseEntity.ok(updated);
    }

    // DELETE /api/members/{id} - elimina un iscritto (400 se ha prestiti in corso, T2.5)
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteMember(@PathVariable Long id) {
        memberService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
