package com.emanuelepaiano.amelielib.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * AM4 (TAM4.3): richiesta di aggiornamento delle impostazioni avanzate.
 * `loanDays` = durata predefinita del prestito in giorni (≥ 1): si applica
 * ai nuovi check-out senza `dueDate` esplicita.
 * AM12 (TAM12.1): `csvDelimiter` = carattere separatore di colonne dei CSV
 * (opzionale: assente → invariato; deve essere un singolo carattere diverso
 * da virgoletta e da spazi/a capo, validato dal service).
 * AM13: `appName` = nome dell'app, `appTagline` = slogan (opzionali: assenti
 * → invariati; validati dal service: non vuoti, max 100/200 caratteri),
 * `logo` = data URL PNG personalizzata (opzionale: assente → invariato;
 * validata dal service: PNG, max 256 KB).
 * AG2 (TAG2.1): `agentEnabled` = abilitazione del modulo agent (MCP)
 * (opzionale: assente → invariato; priorità env &gt; file &gt; proprietà).
 * AG3 (TAG3.1): `llmBaseUrl`/`llmApiKey`/`llmModel` = configurazione del
 * provider LLM per l'assistente in-app (OpenAI-compatibile; opzionali:
 * assenti → invariati; `llmBaseUrl`/`llmModel` vuoti → cancellati,
 * `llmApiKey` vuota → invariata).
 * NS1 (TNS1.1): `smtpHost`/`smtpPort`/`smtpUsername`/`smtpPassword`/
 * `smtpFrom`/`smtpFromName`/`smtpUseTls` = configurazione SMTP per le
 * notifiche email (opzionali: assenti → invariati; `smtpPort` 1–65535,
 * `smtpFrom` email valida, validati dal service; `smtpPassword` vuota →
 * invariata, mai restituita in chiaro).
 * OPS4 (TAG4.1): `overdueRemindersEnabled` = abilitazione dei promemoria
 * email programmati per i prestiti scaduti (opzionale: assente → invariato;
 * default `false`), `overdueRemindersEveryDays` = intervallo in giorni tra
 * un promemoria e il successivo per ogni iscritto (opzionale: assente →
 * invariato; ≥ 1, default 7).
 */
public record AdvancedSettingsRequest(
        @NotNull @Min(1)
        Integer loanDays,
        String csvDelimiter,
        String appName,
        String appTagline,
        String logo,
        Boolean agentEnabled,
        String llmBaseUrl,
        String llmApiKey,
        String llmModel,
        String smtpHost,
        @Min(1) @Max(65535)
        Integer smtpPort,
        String smtpUsername,
        String smtpPassword,
        String smtpFrom,
        String smtpFromName,
        Boolean smtpUseTls,
        Boolean overdueRemindersEnabled,
        @Min(1)
        Integer overdueRemindersEveryDays) {
}
