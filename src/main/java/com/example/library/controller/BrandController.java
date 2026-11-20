package com.example.library.controller;

import com.example.library.dto.BrandResponse;
import com.example.library.service.AdvancedSettingsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AM13: identità dell'app (nome, slogan, logo) per la sidebar dopo il login.
 * Tutti i ruoli autenticati (il guard ADMIN si applica solo a /api/admin/**).
 */
@RestController
@RequestMapping("/api/brand")
@Tag(name = "Brand")
public class BrandController {

    private final AdvancedSettingsService advancedSettingsService;

    public BrandController(AdvancedSettingsService advancedSettingsService) {
        this.advancedSettingsService = advancedSettingsService;
    }

    @GetMapping
    @Operation(summary = "Identità dell'app (nome, slogan, logo)",
            description = "AM13: `name` e `tagline` sono sempre valorizzati (default \"Amelielib\" / \"la libreria di amelie\" "
                    + "se non configurati in Impostazioni → Avanzate); `logo` è la data URL PNG personalizzata o null. "
                    + "Richiede autenticazione, visibile a entrambi i ruoli.")
    public BrandResponse get() {
        return advancedSettingsService.brand();
    }
}
