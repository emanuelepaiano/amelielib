package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.exception.MailNotConfiguredException;
import com.emanuelepaiano.amelielib.exception.MailSendException;
import jakarta.mail.Authenticator;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.PasswordAuthentication;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Properties;

/**
 * NS1 (TNS1.2): servizio email per le notifiche. La sessione SMTP è
 * costruita on demand dalle impostazioni avanzate (pattern AG2: no restart).
 * Se manca almeno uno dei campi obbligatori (host, from) → 503
 * ({@link MailNotConfiguredException}). Errore di trasporto SMTP → 502
 * ({@link MailSendException}).
 */
@Service
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);

    /** Timeout di connessione SMTP in millisecondi. */
    private static final int CONNECT_TIMEOUT_MS = 10_000;

    /** Timeout di lettura/scrittura SMTP in millisecondi. */
    private static final int IO_TIMEOUT_MS = 30_000;

    private final AdvancedSettingsService advancedSettingsService;

    public MailService(AdvancedSettingsService advancedSettingsService) {
        this.advancedSettingsService = advancedSettingsService;
    }

    /**
     * Invia un'email in testo semplice.
     *
     * @param to      destinatario (indirizzo email)
     * @param subject oggetto
     * @param body    corpo del messaggio (testo semplice)
     * @throws MailNotConfiguredException se il servizio email non è configurato (503)
     * @throws MailSendException          se l'invio è fallito (502)
     */
    public void send(String to, String subject, String body) {
        MailConfig config = advancedSettingsService.mailConfig();
        if (!config.configured()) {
            throw new MailNotConfiguredException(
                    "Servizio email non configurato: imposta host e mittente nelle impostazioni avanzate");
        }

        Session session = buildSession(config);
        try {
            MimeMessage message = new MimeMessage(session);
            message.setFrom(addressFrom(config));
            message.setRecipient(Message.RecipientType.TO, new InternetAddress(to));
            message.setSubject(subject);
            message.setText(body, "UTF-8");
            Transport.send(message);
            log.info("Email inviata a {}", to);
        } catch (MessagingException | java.io.UnsupportedEncodingException e) {
            log.error("Invio email a {} fallito: {}", to, e.getMessage());
            throw new MailSendException("Invio email fallito: " + e.getMessage(), e);
        }
    }

    /** Costruisce la sessione SMTP on demand dalla configurazione corrente. */
    private Session buildSession(MailConfig config) {
        Properties props = new Properties();
        props.put("mail.smtp.host", config.host());
        props.put("mail.smtp.port", String.valueOf(config.effectivePort()));
        if (notBlank(config.username())) {
            props.put("mail.smtp.auth", "true");
            props.put("mail.smtp.user", config.username());
        }
        if (config.tlsEnabled()) {
            props.put("mail.smtp.starttls.enable", "true");
        }
        props.put("mail.smtp.connectiontimeout", String.valueOf(CONNECT_TIMEOUT_MS));
        props.put("mail.smtp.timeout", String.valueOf(IO_TIMEOUT_MS));
        return Session.getInstance(props, authenticator(config));
    }

    /** Autenticatore SMTP (solo se username e password sono impostati). */
    private Authenticator authenticator(MailConfig config) {
        if (!notBlank(config.username()) || !notBlank(config.password())) {
            return null;
        }
        return new Authenticator() {
            @Override
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(config.username(), config.password());
            }
        };
    }

    /** Indirizzo mittente: from + fromName (se impostato). */
    private InternetAddress addressFrom(MailConfig config) throws MessagingException, java.io.UnsupportedEncodingException {
        if (notBlank(config.fromName())) {
            return new InternetAddress(config.from(), config.fromName());
        }
        return new InternetAddress(config.from());
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
