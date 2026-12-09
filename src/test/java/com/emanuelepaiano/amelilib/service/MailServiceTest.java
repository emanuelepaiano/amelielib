package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.dto.AdvancedSettingsRequest;
import com.emanuelepaiano.amelielib.exception.MailNotConfiguredException;
import com.emanuelepaiano.amelielib.exception.MailSendException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.ServerSetup;
import jakarta.mail.Message;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.env.StandardEnvironment;

import java.io.IOException;
import java.net.ServerSocket;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * NS1 (TNS1.3): unit tests of {@link MailService} against a fake SMTP server
 * (GreenMail, test scope only): send OK (the message is received with the
 * right subject/body/recipient), SMTP authentication, fromName, not
 * configured → {@link MailNotConfiguredException} (503), transport failure →
 * {@link MailSendException} (502), and the {@link MailConfig} branches.
 */
class MailServiceTest {

    @TempDir
    Path tempDir;

    private AdvancedSettingsService settings;
    private MailService mailService;
    private GreenMail greenMail;

    @BeforeEach
    void setUp() {
        settings = new AdvancedSettingsService(new ObjectMapper(),
                tempDir.resolve("amelilib-advanced.json").toString(), new StandardEnvironment());
        mailService = new MailService(settings);
    }

    @AfterEach
    void tearDown() {
        if (greenMail != null) {
            greenMail.stop();
        }
    }

    // TNS1.3: send OK — the message arrives at the fake SMTP server
    @Test
    void sendConSmtpConfigurato_inviaIlMessaggio() throws Exception {
        int port = startFakeSmtp();
        configureSmtp(port, null, null, null);

        mailService.send("membro@example.com", "Oggetto di prova", "Corpo del messaggio");

        Message[] received = greenMail.getReceivedMessages();
        assertThat(received).hasSize(1);
        Message message = received[0];
        assertThat(message.getSubject()).isEqualTo("Oggetto di prova");
        assertThat((String) message.getContent()).contains("Corpo del messaggio");
        assertThat(message.getFrom()[0].toString()).contains("noreply@example.com");
        assertThat(message.getAllRecipients()[0].toString()).contains("membro@example.com");
    }

    // TNS1.3: fromName → the sender address carries the display name
    @Test
    void sendConFromName_mittenteConNome() throws Exception {
        int port = startFakeSmtp();
        configureSmtp(port, null, null, "Amelielib");

        mailService.send("membro@example.com", "Oggetto", "Corpo");

        Message message = greenMail.getReceivedMessages()[0];
        assertThat(message.getFrom()[0].toString()).contains("Amelielib");
        assertThat(message.getFrom()[0].toString()).contains("noreply@example.com");
    }

    // TNS1.3: SMTP authentication — the server requires the configured credentials
    @Test
    void sendConAutenticazione_credenzialiCorrette() {
        int port = startFakeSmtp();
        greenMail.setUser("smtp-user", "smtp-pass");
        configureSmtp(port, "smtp-user", "smtp-pass", null);

        mailService.send("membro@example.com", "Oggetto", "Corpo");

        assertThat(greenMail.getReceivedMessages()).hasSize(1);
    }

    // TNS1.3: not configured (missing host or from) → MailNotConfiguredException (503)
    @Test
    void sendSenzaConfigurazione_lanciaMailNotConfigured() {
        assertThatThrownBy(() -> mailService.send("membro@example.com", "s", "b"))
                .isInstanceOf(MailNotConfiguredException.class)
                .hasMessageContaining("non configurato");
    }

    // TNS1.3: transport failure (no SMTP server on the port) → MailSendException (502)
    @Test
    void sendConSmtpInaccessibile_lanciaMailSend() {
        int deadPort = freePort();
        configureSmtp(deadPort, null, null, null);

        assertThatThrownBy(() -> mailService.send("membro@example.com", "s", "b"))
                .isInstanceOf(MailSendException.class)
                .hasMessageContaining("fallito");
    }

    // TNS1.3: MailConfig — configured()/effectivePort()/tlsEnabled() branches
    @Test
    void mailConfigDefaultPortETls() {
        MailConfig notConfigured = new MailConfig(null, null, null, null, null, null, null);
        assertThat(notConfigured.configured()).isFalse();
        assertThat(notConfigured.effectivePort()).isEqualTo(MailConfig.DEFAULT_PORT);
        assertThat(notConfigured.tlsEnabled()).isTrue();

        MailConfig configured = new MailConfig("localhost", 2525, null, null, "noreply@example.com", null, false);
        assertThat(configured.configured()).isTrue();
        assertThat(configured.effectivePort()).isEqualTo(2525);
        assertThat(configured.tlsEnabled()).isFalse();
    }

    private int startFakeSmtp() {
        int port = freePort();
        greenMail = new GreenMail(new ServerSetup(port, "localhost", ServerSetup.PROTOCOL_SMTP));
        greenMail.start();
        return port;
    }

    private void configureSmtp(int port, String username, String password, String fromName) {
        settings.save(new AdvancedSettingsRequest(
                14, null, null, null, null, null,
                null, null, null,
                "localhost", port, username, password,
                "noreply@example.com", fromName, false, null, null));
    }

    private static int freePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException("Unable to find a free port", e);
        }
    }
}
