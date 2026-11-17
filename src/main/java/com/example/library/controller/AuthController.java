package com.example.library.controller;

import com.example.library.config.AuthFilter;
import com.example.library.dto.AuthRequest;
import com.example.library.dto.ChangePasswordRequest;
import com.example.library.dto.LoginResponse;
import com.example.library.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * FE9: autenticazione — login/logout con token (utente di default `admin`/`admin`).
 */
@Tag(name = "Autenticazione", description = "Login/logout con token; utente di default admin/admin")
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @Operation(summary = "Login",
            description = "Verifica le credenziali e restituisce un token (valido 12 ore) da inviare negli endpoint protetti nell'header `Authorization: Bearer <token>`. Credenziali errate → 401.")
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody AuthRequest request) {
        AuthService.LoginResult result = authService.login(request.username(), request.password());
        return ResponseEntity.ok(new LoginResponse(
                result.token(), result.username(), result.role(), result.expiresAt()));
    }

    @Operation(summary = "Logout",
            description = "Invalida il token dell'header `Authorization: Bearer <token>` (il client deve rimuovere la sessione).")
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        authService.logout(AuthFilter.tokenFrom(authorization));
        return ResponseEntity.noContent().build();
    }

    // AM2 (TAM2.3): cambio password propria (richiede il token del chiamante)
    @Operation(summary = "Cambia la password",
            description = "Richiede il token dell'header `Authorization: Bearer <token>`. oldPassword errata → 401. Al successo invalida gli altri token dell'utente: il token corrente resta valido.")
    @PostMapping("/password")
    public ResponseEntity<Void> changePassword(
            @Valid @RequestBody ChangePasswordRequest request,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        authService.changePassword(AuthFilter.tokenFrom(authorization),
                request.oldPassword(), request.newPassword());
        return ResponseEntity.ok().build();
    }
}
