package com.emanuelepaiano.amelielib.controller;

import com.emanuelepaiano.amelielib.dto.BackupExportResponse;
import com.emanuelepaiano.amelielib.dto.BackupImportRequest;
import com.emanuelepaiano.amelielib.dto.BackupImportResponse;
import com.emanuelepaiano.amelielib.service.BackupService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AM5 (TAM5.1): backup completo dei dati (solo Administrator — il guard
 * {@code /api/admin/**} è applicato dall'`AuthFilter`). L'export produce un
 * JSON con books/members/loans/users e i loro ID stabili; l'import è
 * atomico (una riga invalida → 400 con dettaglio per riga, nessun dato
 * importato) e può essere usato per la migrazione tra engine di DB (AM3).
 */
@RestController
@RequestMapping("/api/admin/backup")
@Tag(name = "Amministrazione", description = "Gestione utenti e impostazioni (solo Administrator)")
public class BackupController {

    private final BackupService backupService;

    public BackupController(BackupService backupService) {
        this.backupService = backupService;
    }

    @GetMapping("/export")
    @Operation(summary = "Esporta un backup completo dei dati",
            description = "JSON con tutte le entità (books, members, loans, users) e i loro ID: "
                    + "i prestiti riferiscono gli ID del backup. Gli utenti includono salt e hash "
                    + "SHA-256 della password (mai in chiaro) e l'eventuale avatar. "
                    + "AM15: ogni libro include i nomi dei suoi tag (ordinati).")
    public BackupExportResponse export() {
        return backupService.export();
    }

    @PostMapping("/import")
    @Operation(summary = "Importa un backup JSON",
            description = "Atomico: se anche una sola riga è invalida → 400 con il dettaglio per riga "
                    + "e nessun dato viene importato. Le entità vengono create con gli ID assegnati dal "
                    + "database; i riferimenti dei prestiti (bookId/memberId) sono rimappati sugli ID "
                    + "importati, quindi l'import può avvenire anche su un database non vuoto "
                    + "(i libri/iscritti/prestiti vengono aggiunti, mai sovrascritti). "
                    + "Gli utenti sono identificati dall'username: se esiste già nel database viene aggiornato "
                    + "(salt/hash/ruolo/attivo/avatar/createdAt) — necessario per la migrazione tra engine. "
                    + "AM15: i tag sono identificati dal nome — se esiste già nel database viene riusato, "
                    + "altrimenti viene creato (upsert per nome normalizzato).")
    public BackupImportResponse importData(@RequestBody BackupImportRequest request) {
        return backupService.importData(request);
    }
}
