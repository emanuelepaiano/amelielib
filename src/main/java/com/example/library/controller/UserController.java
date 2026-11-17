package com.example.library.controller;

import com.example.library.dto.UserCreateRequest;
import com.example.library.dto.UserResponse;
import com.example.library.dto.UserUpdateRequest;
import com.example.library.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * AM2 (TAM2.4): gestione utenti — solo ruolo Administrator (il guard
 * `/api/admin/**` è applicato dall'`AuthFilter`).
 */
@Tag(name = "Amministrazione", description = "Gestione utenti (solo Administrator)")
@RestController
@RequestMapping("/api/admin/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    // GET /api/admin/users?q=&page=&size= - elenco paginato degli utenti
    @Operation(summary = "Elenco utenti (paginato)",
            description = "Filtri: q (sottoset case-insensitive sull'username). Parametri di pagina: page (default 0), size (default 10). Solo Administrator.")
    @GetMapping
    public ResponseEntity<Page<UserResponse>> findAll(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(userService.findAll(q, page, size));
    }

    // POST /api/admin/users - crea un utente (username, password, role)
    @Operation(summary = "Crea un utente",
            description = "username, password e role sono obbligatori. Username già in uso → 400. Solo Administrator.")
    @PostMapping
    public ResponseEntity<UserResponse> create(@Valid @RequestBody UserCreateRequest request) {
        UserResponse created = userService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    // PUT /api/admin/users/{id} - aggiorna ruolo, password (reset) e/o stato attivo
    @Operation(summary = "Aggiorna un utente",
            description = "Aggiorna uno o più campi tra role, password (reset) e active. Nessun campo presente → 400; utente assente → 404. Solo Administrator.")
    @PutMapping("/{id}")
    public ResponseEntity<UserResponse> update(@PathVariable Long id,
                                               @Valid @RequestBody UserUpdateRequest request) {
        return ResponseEntity.ok(userService.update(id, request));
    }

    // DELETE /api/admin/users/{id} - elimina un utente e invalida i suoi token
    @Operation(summary = "Elimina un utente",
            description = "Elimina l'utente e invalida i suoi token in memoria. Utente assente → 404. Solo Administrator.")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        userService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
