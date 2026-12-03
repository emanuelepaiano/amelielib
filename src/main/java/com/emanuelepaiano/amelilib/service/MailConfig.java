package com.emanuelepaiano.amelielib.service;

/**
 * NS1 (TNS1.1): configurazione SMTP per le notifiche email, letta dalle
 * impostazioni avanzate ({@code data/amelilib-advanced.json}).
 * `host` e `from` sono i campi obbligatori: se ne manca anche uno il
 * servizio email è disabilitato (503). `port` default 587, `useTls`
 * default `true`. La password non deve mai uscire in chiaro dall'API.
 */
public record MailConfig(String host, Integer port, String username, String password,
                         String from, String fromName, Boolean useTls) {

    /** Port SMTP di default (storia: 587, STARTTLS). */
    public static final int DEFAULT_PORT = 587;

    /** Servizio email abilitato solo se host e from sono impostati. */
    public boolean configured() {
        return notBlank(host) && notBlank(from);
    }

    /** Port effettiva: il valore configurato o il default 587. */
    public int effectivePort() {
        return port == null || port < 1 || port > 65535 ? DEFAULT_PORT : port;
    }

    /** TLS (STARTTLS) abilitato per default. */
    public boolean tlsEnabled() {
        return useTls == null || useTls;
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
