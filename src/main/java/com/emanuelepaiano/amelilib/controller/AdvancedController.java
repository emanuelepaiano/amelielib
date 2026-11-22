package com.emanuelepaiano.amelielib.controller;

import com.emanuelepaiano.amelielib.dto.AdvancedSettingsRequest;
import com.emanuelepaiano.amelielib.dto.AdvancedSettingsResponse;
import com.emanuelepaiano.amelielib.service.AdvancedSettingsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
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
            description = "Durata predefinita del prestito in giorni (default 14), separatore di colonne CSV (default `,`) e identità "
                    + "dell'app: appName (default \"Amelielib\"), appTagline (default \"la libreria di amelie\"), logo (data URL PNG o null). "
                    + "Solo Administrator.")
    public AdvancedSettingsResponse get() {
        return advancedSettingsService.current();
    }

    @PutMapping
    @Operation(summary = "Aggiorna le impostazioni avanzate",
            description = "body: loanDays (≥ 1), csvDelimiter opzionale (carattere singolo, diverso da \" e dai spazi/a capo; assente → invariato), "
                    + "appName/appTagline opzionali (non vuoti, max 100/200 caratteri; assenti → invariati) e logo opzionale (data URL PNG, max 256 KB; assente → invariato). "
                    + "Solo Administrator; i nuovi valori sono attivi per i check-out senza scadenza esplicita, per l'export/import CSV e per la sidebar (GET /api/brand).")
    public AdvancedSettingsResponse put(@Valid @RequestBody AdvancedSettingsRequest request) {
        return advancedSettingsService.save(request);
    }

    @DeleteMapping("/logo")
    @Operation(summary = "Rimuove il logo personalizzato",
            description = "AM13: rimuove il logo PNG configurato (torna al logo predefinito); 204 anche se già assente. "
                    + "Solo Administrator.")
    public ResponseEntity<Void> deleteLogo() {
        advancedSettingsService.removeLogo();
        return ResponseEntity.noContent().build();
    }
}
