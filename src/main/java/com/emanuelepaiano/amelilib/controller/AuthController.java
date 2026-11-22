package com.emanuelepaiano.amelielib.controller;

import com.emanuelepaiano.amelielib.config.AuthFilter;
import com.emanuelepaiano.amelielib.dto.AvatarRequest;
import com.emanuelepaiano.amelielib.dto.AuthRequest;
import com.emanuelepaiano.amelielib.dto.ChangePasswordRequest;
import com.emanuelepaiano.amelielib.dto.LoginResponse;
import com.emanuelepaiano.amelielib.dto.MeResponse;
import com.emanuelepaiano.amelielib.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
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

    // AV1: dati dell'utente autenticato (username, ruolo, avatar opzionale)
    @Operation(summary = "Dati dell'utente autenticato",
            description = "Richiede il token dell'header `Authorization: Bearer <token>`: restituisce username, ruolo e avatar (null se assente).")
    @GetMapping("/me")
    public ResponseEntity<MeResponse> me(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        return ResponseEntity.ok(authService.me(AuthFilter.tokenFrom(authorization)));
    }

    // AV1: imposta l'avatar (data URL base64 PNG/JPEG/WebP/GIF, max 256 KB)
    @Operation(summary = "Imposta l'avatar",
            description = "Body `avatar`: data URL base64 (PNG, JPEG, WebP o GIF, massimo 256 KB). "
                    + "Formato non valido o dimensione eccessiva → 400.")
    @PutMapping("/avatar")
    public ResponseEntity<Void> saveAvatar(
            @Valid @RequestBody AvatarRequest request,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        authService.saveAvatar(AuthFilter.tokenFrom(authorization), request.avatar());
        return ResponseEntity.noContent().build();
    }

    // AV1: rimuove l'avatar (204 anche se già assente)
    @Operation(summary = "Rimuove l'avatar",
            description = "Restituisce 204 anche se l'avatar era già assente.")
    @DeleteMapping("/avatar")
    public ResponseEntity<Void> removeAvatar(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        authService.removeAvatar(AuthFilter.tokenFrom(authorization));
        return ResponseEntity.noContent().build();
    }
}
