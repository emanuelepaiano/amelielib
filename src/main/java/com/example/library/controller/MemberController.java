package com.example.library.controller;

import com.example.library.dto.MemberRequest;
import com.example.library.dto.MemberResponse;
import com.example.library.service.MemberService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/members")
public class MemberController {

    private final MemberService memberService;

    // T1.3: constructor injection, nessun @Autowired sui campi
    public MemberController(MemberService memberService) {
        this.memberService = memberService;
    }

    // GET /api/members - elenco di tutti gli iscritti
    @GetMapping
    public ResponseEntity<List<MemberResponse>> getAllMembers() {
        return ResponseEntity.ok(memberService.findAll());
    }

    // GET /api/members/{id} - singolo iscritto per ID
    @GetMapping("/{id}")
    public ResponseEntity<MemberResponse> getMemberById(@PathVariable Long id) {
        return ResponseEntity.ok(memberService.findById(id));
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

    // DELETE /api/members/{id} - elimina un iscritto
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteMember(@PathVariable Long id) {
        memberService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
