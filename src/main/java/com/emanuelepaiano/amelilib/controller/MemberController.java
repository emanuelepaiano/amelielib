package com.emanuelepaiano.amelielib.controller;

import com.emanuelepaiano.amelielib.dto.LoanResponse;
import com.emanuelepaiano.amelielib.dto.MemberRequest;
import com.emanuelepaiano.amelielib.dto.MemberResponse;
import com.emanuelepaiano.amelielib.service.LoanService;
import com.emanuelepaiano.amelielib.service.MemberService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "Iscritti", description = "CRUD degli iscritti della biblioteca")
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

    // T2.6: GET /api/members?firstName=&lastName=&active=&sort=&page=&size=
    // FE6 (TFE6.1): sort = "campo" oppure "campo,asc|desc" (campi: firstName, lastName, registrationDate, active)
    @Operation(summary = "Elenco iscritti (paginato)", description = "Filtri: firstName, lastName (sottoset), active. Ordine: sort=campo oppure sort=campo,asc|desc (campi: firstName, lastName, registrationDate, active; campo non ordinabile → 400). Parametri di pagina: page (default 0), size (default 10).")
    @GetMapping
    public ResponseEntity<Page<MemberResponse>> getAllMembers(
            @RequestParam(required = false) String firstName,
            @RequestParam(required = false) String lastName,
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(memberService.findAll(firstName, lastName, active, page, size, sort));
    }

    // GET /api/members/{id} - singolo iscritto per ID
    @Operation(summary = "Iscritto per ID")
    @GetMapping("/{id}")
    public ResponseEntity<MemberResponse> getMemberById(@PathVariable Long id) {
        return ResponseEntity.ok(memberService.findById(id));
    }

    // T2.1: GET /api/members/{id}/loans - prestiti di un iscritto
    @Operation(summary = "Prestiti di un iscritto", description = "Restituisce la lista (non paginata) dei prestiti dell'iscritto, arricchita con titolo del libro e nome dell'iscritto.")
    @GetMapping("/{id}/loans")
    public ResponseEntity<List<LoanResponse>> getLoansByMember(@PathVariable Long id) {
        return ResponseEntity.ok(loanService.findByMemberId(id));
    }

    // POST /api/members - crea un nuovo iscritto
    // S48: street/zipCode/city/province opzionali (indirizzo di domicilio)
    @Operation(summary = "Crea un iscritto", description = "firstName, lastName ed email (valida) sono obbligatori; street/zipCode/city/province opzionali (indirizzo di domicilio); di default attivo=true e registrationDate=oggi.")
    @PostMapping
    public ResponseEntity<MemberResponse> createMember(@Valid @RequestBody MemberRequest member) {
        MemberResponse saved = memberService.save(member);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    // PUT /api/members/{id} - aggiorna un iscritto
    // S48: aggiorna anche l'indirizzo di domicilio e il flag `active` (opzionale: assente → invariato)
    @Operation(summary = "Aggiorna un iscritto", description = "Aggiorna firstName/lastName/email/phone e l'indirizzo di domicilio (street/zipCode/city/province, opzionali); `active` opzionale per attivare/disattivare l'iscritto (assente → invariato).")
    @PutMapping("/{id}")
    public ResponseEntity<MemberResponse> updateMember(@PathVariable Long id,
                                                         @Valid @RequestBody MemberRequest member) {
        MemberResponse updated = memberService.update(id, member);
        return ResponseEntity.ok(updated);
    }

    // DELETE /api/members/{id} - elimina un iscritto (400 se ha prestiti, T2.5 + Fix S58)
    @Operation(summary = "Elimina un iscritto", description = "400 se l'iscritto ha prestiti associati (in qualunque stato: bloccare la deletion evita prestiti orfani che romperebbero l'import dei backup AM5).")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteMember(@PathVariable Long id) {
        memberService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
