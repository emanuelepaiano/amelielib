package com.emanuelepaiano.amelielib.controller;

import com.emanuelepaiano.amelielib.dto.ResetResponse;
import com.emanuelepaiano.amelielib.service.ResetService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AM11 (TAM11.1): operazioni di amministrazione a livello di database
 * (solo Administrator — il guard {@code /api/admin/**} è applicato
 * dall'`AuthFilter`: 403 per gli altri ruoli, 401 senza token valido).
 */
@RestController
@RequestMapping("/api/admin")
@Tag(name = "Amministrazione", description = "Gestione utenti e impostazioni database (solo Administrator)")
public class AdminController {

    private final ResetService resetService;

    public AdminController(ResetService resetService) {
        this.resetService = resetService;
    }

    @PostMapping("/reset")
    @Operation(summary = "Reset del database",
            description = "Elimina tutti i dati di business (prestiti, tag, libri, iscritti, utenti) "
                    + "e ricrea l'utente di default `admin`/`admin`, subito loggabile. "
                    + "La configurazione in file (data/amelilib-settings.json, "
                    + "data/amelilib-advanced.json) resta invariata. Tutti i token di sessione "
                    + "vengono invalidati. Solo Administrator: 403 per gli altri ruoli, "
                    + "401 senza token valido. Ritorna i conteggi dei record eliminati "
                    + "(loans, books, members, users, tags).")
    public ResetResponse reset() {
        return resetService.reset();
    }
}
