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
            description = "Durata predefinita del prestito in giorni (default 14), separatore di colonne CSV (default `,`), identità "
                    + "dell'app: appName (default \"Amelielib\"), appTagline (default \"la libreria di amelie\"), logo (data URL PNG o null) e "
                    + "agentEnabled (AG2: abilitazione EFFETTIVA del modulo agent/MCP, priorità env AMELIB_AGENT_ENABLED > file > proprietà "
                    + "amelilib.agent.enabled, default false). "
                    + "AG3: configurazione provider LLM per l'assistente in-app — llmBaseUrl, llmModel e llmApiKey (MASCHERATA, mai in chiaro); "
                    + "se manca anche uno dei tre campi l'assistente è disabilitato (POST /api/assistant/chat risponde 503). "
                    + "NS1: configurazione SMTP per le notifiche email — smtpHost, smtpPort (default 587), smtpUsername, smtpPassword (MASCHERATA, mai in chiaro), "
                    + "smtpFrom, smtpFromName (opzionale), smtpUseTls (default true); se manca host o from il servizio email è disabilitato "
                    + "(POST /api/admin/notifications/test risponde 503). "
                    + "OPS4: promemoria email programmati per i prestiti scaduti — overdueRemindersEnabled (default false) e "
                    + "overdueRemindersEveryDays (intervallo in giorni tra un promemoria e il successivo per iscritto, default 7). "
                    + "Solo Administrator.")
    public AdvancedSettingsResponse get() {
        return advancedSettingsService.current();
    }

    @PutMapping
    @Operation(summary = "Aggiorna le impostazioni avanzate",
            description = "body: loanDays (≥ 1), csvDelimiter opzionale (carattere singolo, diverso da \" e dai spazi/a capo; assente → invariato), "
                    + "appName/appTagline opzionali (non vuoti, max 100/200 caratteri; assenti → invariati), logo opzionale (data URL PNG, max 256 KB; assente → invariato) "
                    + "e agentEnabled opzionale (AG2: abilita/disabilita il modulo agent/MCP a runtime, senza restart; assente → invariato; "
                    + "la variabile d'ambiente AMELIB_AGENT_ENABLED ha priorità su questo valore). "
                    + "AG3: llmBaseUrl/llmApiKey/llmModel opzionali (configurazione provider LLM per l'assistente in-app, OpenAI-compatibile: "
                    + "OpenAI, Ollama, LM Studio, vLLM, Groq, OpenRouter; assenti → invariati; llmBaseUrl/llmModel vuoti → cancellati, "
                    + "llmApiKey vuota → invariata; la chiave non è mai restituita in chiaro). "
                    + "NS1: smtpHost/smtpPort/smtpUsername/smtpPassword/smtpFrom/smtpFromName/smtpUseTls opzionali (configurazione SMTP per le notifiche email; "
                    + "assenti → invariati; smtpHost/smtpFrom vuoti → cancellati; smtpPassword vuota → invariata, mai restituita in chiaro; "
                    + "smtpFrom deve essere un indirizzo email valido, 400 se non lo è). "
                    + "Solo Administrator; i nuovi valori sono attivi per i check-out senza scadenza esplicita, per l'export/import CSV, per la sidebar (GET /api/brand), per l'endpoint MCP (POST /mcp), per l'assistente (POST /api/assistant/chat) e per le notifiche email (POST /api/admin/notifications/test).")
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
