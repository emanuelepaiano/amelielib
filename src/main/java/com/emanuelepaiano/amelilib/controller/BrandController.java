package com.emanuelepaiano.amelielib.controller;

import com.emanuelepaiano.amelielib.dto.BrandResponse;
import com.emanuelepaiano.amelielib.service.AdvancedSettingsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AM13: identità dell'app (nome, slogan, logo) per la sidebar dopo il login.
 * AM14: endpoint PUBBLICO (nessun token) — la schermata di login mostra
 * nome/slogan/logo anche prima dell'autenticazione.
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
                    + "AM14: endpoint pubblico (nessun token): usato dalla sidebar dopo il login e dalla schermata di login prima dell'autenticazione.")
    public BrandResponse get() {
        return advancedSettingsService.brand();
    }
}
