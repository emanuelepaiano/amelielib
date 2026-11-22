package com.emanuelepaiano.amelielib.controller;

import com.emanuelepaiano.amelielib.dto.DbSettingsRequest;
import com.emanuelepaiano.amelielib.dto.DbSettingsResponse;
import com.emanuelepaiano.amelielib.service.DbSettingsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AM3 (TAM3.3): impostazioni database (solo Administrator — il guard
 * {@code /api/admin/**} è applicato dall'`AuthFilter`). La configurazione
 * è conservata in un file JSON fuori dal database di business e diventa
 * effettiva dopo il restart dell'app.
 */
@RestController
@RequestMapping("/api/admin/settings")
@Tag(name = "Amministrazione", description = "Gestione utenti e impostazioni database (solo Administrator)")
public class SettingsController {

    private final DbSettingsService settingsService;

    public SettingsController(DbSettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @GetMapping
    @Operation(summary = "Impostazioni database correnti",
            description = "Ritorna il tipo di database attivo e i campi di connessione "
                    + "(dal file data/amelilib-settings.json se presente, altrimenti dal "
                    + "profilo/env attivo). La password è mascherata.")
    public DbSettingsResponse current() {
        return settingsService.current();
    }

    @PutMapping
    @Operation(summary = "Salva le impostazioni database",
            description = "dbType: h2, sqlite, postgres, mysql. postgres/mysql richiedono "
                    + "name/username/password (o jdbcUrl esplicito); h2/sqlite ignorano i "
                    + "campi server. Il nuovo engine è attivo dopo il restart dell'app. "
                    + "400 se la configurazione è invalida.")
    public DbSettingsResponse save(@Valid @RequestBody DbSettingsRequest request) {
        return settingsService.save(request);
    }
}
