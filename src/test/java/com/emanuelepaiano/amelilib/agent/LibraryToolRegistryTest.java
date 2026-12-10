package com.emanuelepaiano.amelielib.agent;

import com.emanuelepaiano.amelielib.exception.MailNotConfiguredException;
import com.emanuelepaiano.amelielib.exception.MailSendException;
import com.emanuelepaiano.amelielib.mcp.LibraryMcpTools;
import com.emanuelepaiano.amelielib.model.Role;
import com.emanuelepaiano.amelielib.service.AdvancedSettingsService;
import com.emanuelepaiano.amelielib.service.AuthService.AuthenticatedUser;
import com.emanuelepaiano.amelielib.service.MailService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.env.StandardEnvironment;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * AG5 (TAG5.3): unit test di {@link LibraryToolRegistry} con fakes a mano
 * (nessuna libreria di mock): il tool {@code send_email} è esposto ed
 * eseguito solo per il ruolo ADMIN, validazione degli argomenti, mapping
 * degli errori del servizio email (503/502) in testo d'errore del tool.
 */
class LibraryToolRegistryTest {

    @TempDir
    Path tempDir;

    private LibraryToolRegistry registry;
    private FakeMailService mail;

    private static final AuthenticatedUser ADMIN = new AuthenticatedUser(1L, "admin", Role.ADMIN);
    private static final AuthenticatedUser OPERATOR = new AuthenticatedUser(2L, "operatore", Role.OPERATOR);

    @BeforeEach
    void setUp() {
        mail = new FakeMailService(tempDir);
        // Gli handler MCP non sono usati in questi test: si verifica solo la
        // spec e il percorso send_email (i servizi business restano null).
        LibraryMcpTools mcpTools = new LibraryMcpTools(null, null, null, null, null, new ObjectMapper());
        registry = new LibraryToolRegistry(mcpTools, mail);
    }

    // TAG5.2: la spec include send_email solo per il ruolo ADMIN
    @Test
    void specsAdmin_includonoSendEmail() {
        assertThat(registry.specs(ADMIN)).extracting(ToolSpec::name).contains("send_email");
    }

    @Test
    void specsOperator_nonIncludonoSendEmail() {
        assertThat(registry.specs(OPERATOR)).extracting(ToolSpec::name).doesNotContain("send_email");
    }

    @Test
    void specsSenzaUtente_nonIncludonoSendEmail() {
        assertThat(registry.specs(null)).extracting(ToolSpec::name).doesNotContain("send_email");
    }

    // TAG5.1: argomenti validi → email inviata via MailService
    @Test
    void executeSendEmailAdmin_inviaLEmail() {
        String result = registry.execute("send_email",
                Map.of("to", "membro@example.com", "subject", "Promemoria", "body", "Ciao"), ADMIN);

        assertThat(result).contains("inviata");
        assertThat(mail.sent).hasSize(1);
        assertThat(mail.sent.get(0)).containsExactly("membro@example.com", "Promemoria", "Ciao");
    }

    // TAG5.2: ruolo non ADMIN → esecuzione rifiutata, nessuna email inviata
    @Test
    void executeSendEmailNonAdmin_rifiutato() {
        String result = registry.execute("send_email",
                Map.of("to", "membro@example.com", "subject", "Promemoria", "body", "Ciao"), OPERATOR);

        assertThat(result).contains("riservato");
        assertThat(mail.sent).isEmpty();
    }

    @Test
    void executeSendEmailSenzaUtente_rifiutato() {
        String result = registry.execute("send_email",
                Map.of("to", "membro@example.com", "subject", "Promemoria", "body", "Ciao"), null);

        assertThat(result).contains("riservato");
        assertThat(mail.sent).isEmpty();
    }

    // TAG5.1: destinatario non valido → errore del tool
    @Test
    void executeSendEmailDestinatarioInvalido_errore() {
        String result = registry.execute("send_email",
                Map.of("to", "non-email", "subject", "Promemoria", "body", "Ciao"), ADMIN);

        assertThat(result).contains("email valido");
        assertThat(mail.sent).isEmpty();
    }

    // TAG5.1: oggetto assente → errore del tool
    @Test
    void executeSendEmailSoggettoAssente_errore() {
        String result = registry.execute("send_email",
                Map.of("to", "membro@example.com", "body", "Ciao"), ADMIN);

        assertThat(result).contains("subject");
        assertThat(mail.sent).isEmpty();
    }

    // TAG5.1: oggetto troppo lungo (max 200) → errore del tool
    @Test
    void executeSendEmailSoggettoTropoLungo_errore() {
        String result = registry.execute("send_email",
                Map.of("to", "membro@example.com", "subject", "x".repeat(201), "body", "Ciao"), ADMIN);

        assertThat(result).contains("200");
        assertThat(mail.sent).isEmpty();
    }

    // TAG5.1: corpo troppo lungo (max 4000) → errore del tool
    @Test
    void executeSendEmailCorpoTropoLungo_errore() {
        String result = registry.execute("send_email",
                Map.of("to", "membro@example.com", "subject", "Promemoria", "body", "x".repeat(4001)), ADMIN);

        assertThat(result).contains("4000");
        assertThat(mail.sent).isEmpty();
    }

    // TAG5.1: servizio email non configurato (503) → errore del tool
    @Test
    void executeSendEmailNonConfigurato_errore503() {
        mail.failure = new MailNotConfiguredException("Servizio email non configurato");

        String result = registry.execute("send_email",
                Map.of("to", "membro@example.com", "subject", "Promemoria", "body", "Ciao"), ADMIN);

        assertThat(result).contains("503");
        assertThat(mail.sent).isEmpty();
    }

    // TAG5.1: errore di trasporto SMTP (502) → errore del tool
    @Test
    void executeSendEmailTrasportoFallito_errore502() {
        mail.failure = new MailSendException("SMTP fallimento", new RuntimeException("cause"));

        String result = registry.execute("send_email",
                Map.of("to", "membro@example.com", "subject", "Promemoria", "body", "Ciao"), ADMIN);

        assertThat(result).contains("502");
        assertThat(mail.sent).isEmpty();
    }

    // Comportamento esistente: tool sconosciuto → errore
    @Test
    void executeToolSconosciuto_errore() {
        String result = registry.execute("unknown_tool", Map.of(), ADMIN);

        assertThat(result).contains("sconosciuto");
    }

    /** Fake di {@link MailService}: registra le email inviate, fallimento configurabile. */
    private static class FakeMailService extends MailService {
        final List<String[]> sent = new ArrayList<>();
        RuntimeException failure;

        FakeMailService(Path dir) {
            super(new AdvancedSettingsService(new ObjectMapper(),
                    dir.resolve("amelilib-advanced.json").toString(), new StandardEnvironment()));
        }

        @Override
        public void send(String to, String subject, String body) {
            if (failure != null) {
                throw failure;
            }
            sent.add(new String[]{to, subject, body});
        }
    }
}
