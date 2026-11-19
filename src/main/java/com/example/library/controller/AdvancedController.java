package com.example.library.controller;

import com.example.library.dto.AdvancedSettingsRequest;
import com.example.library.dto.AdvancedSettingsResponse;
import com.example.library.service.AdvancedSettingsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AM4 (TAM4.3): impostazioni avanzate (durata predefinita del prestito).
 * Solo Administrator: il guard `/api/admin/**` è applicato dall'AuthFilter.
 */
@RestController
@RequestMapping("/api/admin/advanced")
@Tag(name = "Amministrazione")
public class AdvancedController {

    private final AdvancedSettingsService advancedSettingsService;

    public AdvancedController(AdvancedSettingsService advancedSettingsService) {
        this.advancedSettingsService = advancedSettingsService;
    }

    @GetMapping
    @Operation(summary = "Impostazioni avanzate correnti",
            description = "Durata predefinita del prestito in giorni (default 14) e separatore di colonne CSV (default `,`). Solo Administrator.")
    public AdvancedSettingsResponse get() {
        return advancedSettingsService.current();
    }

    @PutMapping
    @Operation(summary = "Aggiorna le impostazioni avanzate",
            description = "body: loanDays (≥ 1) e csvDelimiter opzionale (carattere singolo, diverso da \" e dai spazi/a capo; assente → invariato). "
                    + "Solo Administrator; il nuovo valore è attivo per i check-out senza scadenza esplicita e per l'export/import CSV.")
    public AdvancedSettingsResponse put(@Valid @RequestBody AdvancedSettingsRequest request) {
        return advancedSettingsService.save(request);
    }
}
