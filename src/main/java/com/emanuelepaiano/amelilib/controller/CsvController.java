package com.emanuelepaiano.amelielib.controller;

import com.emanuelepaiano.amelielib.dto.CsvImportResponse;
import com.emanuelepaiano.amelielib.service.CsvService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;

/**
 * AM10 (TAM10.1): export CSV di libri/iscritti/prestiti e import CSV
 * atomico di libri/iscritti — disponibile a <b>tutti i ruoli autenticati</b>
 * (l'`AuthFilter` protegge `/api/**`; questi endpoint NON sono sotto
 * `/api/admin/**`, quindi anche l'Operator può usarli).
 *
 * <p>L'export produce CSV UTF-8 con BOM (compatibilità Excel) con tutte le
 * righe; l'import è atomico: una riga invalida → 400 con il dettaglio per
 * riga e nessun dato viene importato.
 */
@RestController
@RequestMapping("/api")
@Tag(name = "CSV", description = "Export/import CSV delle tabelle (tutti i ruoli autenticati)")
public class CsvController {

    private final CsvService csvService;

    public CsvController(CsvService csvService) {
        this.csvService = csvService;
    }

    @GetMapping("/export/books")
    @Operation(summary = "Esporta tutti i libri in CSV",
            description = "CSV UTF-8 con BOM, tutte le righe (no paginazione), ordinate per ID. "
                    + "Colonne: title, author, isbn, publishedDate, genre, language, copies, status, "
                    + "description, location, tags — `location` è il display composto della posizione "
                    + "(vuoto se il libro non ce l'ha); `tags` sono i nomi dei tag uniti con `;` "
                    + "(separatore fisso, distinto dal delimiter configurabile; vuoto se il libro non ne ha). "
                    + "Separatore di colonne configurabile nelle impostazioni avanzate (default virgola).")
    @ApiResponse(responseCode = "200", description = "CSV",
            content = @Content(mediaType = "text/csv", schema = @Schema(type = "string")))
    public ResponseEntity<String> exportBooks() {
        return csvResponse("books", csvService.exportBooks());
    }

    @GetMapping("/export/members")
    @Operation(summary = "Esporta tutti gli iscritti in CSV",
            description = "CSV UTF-8 con BOM, tutte le righe (no paginazione), ordinate per ID. "
                    + "Colonne: firstName, lastName, email, active, registrationDate. "
                    + "Separatore di colonne configurabile nelle impostazioni avanzate (default virgola).")
    @ApiResponse(responseCode = "200", description = "CSV",
            content = @Content(mediaType = "text/csv", schema = @Schema(type = "string")))
    public ResponseEntity<String> exportMembers() {
        return csvResponse("members", csvService.exportMembers());
    }

    @GetMapping("/export/loans")
    @Operation(summary = "Esporta tutti i prestiti in CSV",
            description = "CSV UTF-8 con BOM, tutte le righe (no paginazione), ordinate per ID. "
                    + "Colonne: bookId, memberId, checkoutDate, dueDate, returnDate, status. "
                    + "(Solo export: l'import dei prestiti non è previsto.)")
    @ApiResponse(responseCode = "200", description = "CSV",
            content = @Content(mediaType = "text/csv", schema = @Schema(type = "string")))
    public ResponseEntity<String> exportLoans() {
        return csvResponse("loans", csvService.exportLoans());
    }

    @PostMapping("/import/books")
    @Operation(summary = "Importa libri da un CSV",
            description = "Multipart con la parte `file` (CSV UTF-8, con o senza BOM). Atomico: se anche "
                    + "una riga è invalida → 400 con il dettaglio per riga (\"Riga N: motivo\", la riga 1 è "
                    + "l'intestazione) e nessun dato viene importato. Colonne: `title` e `author` "
                    + "obbligatorie; `isbn`, `publishedDate` (ISO-8601), `genre`, `language`, `copies` "
                    + "(intero ≥ 1), `status` (AVAILABLE/CHECKED_OUT/RETURNED, case-insensitive; vuoto → "
                    + "AVAILABLE), `description` (max 4000 caratteri), `location` (display esatto di una "
                    + "posizione esistente; vuoto → nessuna), `tags` (nomi dei tag uniti con `;`, "
                    + "separatore fisso; ogni tag deve esistere già nel database, altrimenti riga in errore; "
                    + "vuoto → nessun tag). Le colonne extra (es. `id`) sono ignorate.")
    public CsvImportResponse importBooks(@RequestParam("file") MultipartFile file) {
        return csvService.importBooks(file);
    }

    @PostMapping("/import/members")
    @Operation(summary = "Importa iscritti da un CSV",
            description = "Multipart con la parte `file` (CSV UTF-8, con o senza BOM). Atomico: se anche "
                    + "una riga è invalida → 400 con il dettaglio per riga (\"Riga N: motivo\", la riga 1 è "
                    + "l'intestazione) e nessun dato viene importato. Colonne: `firstName`, `lastName` e "
                    + "`email` obbligatorie; `active` (true/false, case-insensitive; vuoto → true), "
                    + "`registrationDate` (ISO-8601; vuoto → oggi). Le colonne extra (es. `id`) sono ignorate.")
    public CsvImportResponse importMembers(@RequestParam("file") MultipartFile file) {
        return csvService.importMembers(file);
    }

    /** Response CSV: content type UTF-8 + allegato con nome file canonico. */
    private static ResponseEntity<String> csvResponse(String name, String csv) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "text/csv;charset=UTF-8")
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + name + "-" + LocalDate.now() + ".csv\"")
                .body(csv);
    }
}
