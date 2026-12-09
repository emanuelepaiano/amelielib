package com.emanuelepaiano.amelielib.dto;

/**
 * AM4 (TAM4.3): impostazioni avanzate correnti.
 * AM12 (TAM12.1): + `csvDelimiter` (default `,`).
 * AM13: + `appName` (default `Amelielib`), `appTagline` (default
 * `la libreria di amelie`) e `logo` (data URL PNG o `null`).
 * AG2 (TAG2.1): + `agentEnabled` = abilitazione EFFETTIVA del modulo agent
 * (MCP), con priorità env &gt; file &gt; proprietà (default `false`).
 * AG3 (TAG3.1): + `llmBaseUrl`/`llmModel` (configurazione provider LLM per
 * l'assistente in-app) e `llmApiKey` (MASCHERATA, mai in chiaro).
 * NS1 (TNS1.1): + `smtpHost`/`smtpPort` (default 587)/`smtpUsername`/
 * `smtpFrom`/`smtpFromName`/`smtpUseTls` (default `true`) e
 * `smtpPassword` (MASCHERATA, mai in chiaro).
 * OPS4 (TAG4.1): + `overdueRemindersEnabled` (default `false`) e
 * `overdueRemindersEveryDays` (default 7) — promemoria email programmati
 * per i prestiti scaduti.
 */
public record AdvancedSettingsResponse(
        Integer loanDays,
        String csvDelimiter,
        String appName,
        String appTagline,
        String logo,
        Boolean agentEnabled,
        String llmBaseUrl,
        String llmModel,
        String llmApiKey,
        String smtpHost,
        Integer smtpPort,
        String smtpUsername,
        String smtpFrom,
        String smtpFromName,
        Boolean smtpUseTls,
        String smtpPassword,
        Boolean overdueRemindersEnabled,
        Integer overdueRemindersEveryDays) {
}
