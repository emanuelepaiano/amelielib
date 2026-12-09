package com.emanuelepaiano.amelielib.api;

import com.emanuelepaiano.amelielib.model.OverdueReminderLog;
import com.emanuelepaiano.amelielib.repository.OverdueReminderLogRepository;
import com.emanuelepaiano.amelielib.service.OverdueReminderService;
import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.ServerSetup;
import jakarta.mail.Message;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;

import java.io.IOException;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * OPS4 (TAG4.1): end-to-end tests of the scheduled overdue-loan email
 * reminder job against the real Spring context (Flyway schema, JPA
 * {@code overdue_reminder_log} table, NS2 {@code NotificationService} and a
 * GreenMail fake SMTP server). The job is invoked directly
 * ({@link OverdueReminderService#runOverdueReminders()}) with a controllable
 * clock: feature disabled or mail not configured → no mail; overdue member →
 * the overdue template is emailed and a log row is written; a second run
 * within the interval is a no-op (cooldown); after the interval the member is
 * reminded again.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = "app.auth.enabled=true")
class OverdueRemindersIntegrationTest {

    private static final String ADVANCED_FILE = "target/test/amelilib-advanced.json";
    private static final String TEMPLATES_FILE = "target/test/amelilib-templates.json";

    private static GreenMail greenMail;
    private static int smtpPort;

    @Autowired
    private TestRestTemplate restTemplate;
    @Autowired
    private OverdueReminderService overdueReminderService;
    @Autowired
    private OverdueReminderLogRepository reminderLogRepository;
    @Autowired
    private MutableClock clock;

    private String adminToken;

    @BeforeAll
    static void startFakeSmtp() {
        smtpPort = freePort();
        greenMail = new GreenMail(new ServerSetup(smtpPort, "localhost", ServerSetup.PROTOCOL_SMTP));
        greenMail.start();
    }

    @AfterAll
    static void stopFakeSmtp() {
        greenMail.stop();
    }

    @BeforeEach
    void resetState() {
        // Reset the business DB (in-memory H2 shared across test classes) and
        // the reminder log (not wiped by POST /api/admin/reset).
        String token = login("admin", "admin");
        reset(token);
        adminToken = login("admin", "admin");
        reminderLogRepository.deleteAll();
        deleteFile(ADVANCED_FILE);
        deleteFile(TEMPLATES_FILE);
        greenMail.reset();
        clock.reset();
    }

    // OPS4: feature disabled (default) → the job does not send anything
    @Test
    void jobDisabilitato_nessunaEmail() {
        long a = createMember("Anna", "Disabilitato", "anna-dis@example.com");
        long book = createBook("Libro Scaduto", "Autore A");
        createLoan(book, a, LocalDate.now().minusDays(30), LocalDate.now().minusDays(3));

        overdueReminderService.runOverdueReminders();

        assertThat(greenMail.getReceivedMessages()).isEmpty();
        assertThat(reminderLogRepository.findAll()).isEmpty();
    }

    // OPS4: feature enabled but mail service not configured → no mail, no error
    @Test
    void jobConMailNonConfigurata_nessunaEmail() {
        enableReminders(null);
        long a = createMember("Anna", "SenzaSmtp", "anna-senzasmtp@example.com");
        long book = createBook("Libro Scaduto", "Autore A");
        createLoan(book, a, LocalDate.now().minusDays(30), LocalDate.now().minusDays(3));

        overdueReminderService.runOverdueReminders();

        assertThat(greenMail.getReceivedMessages()).isEmpty();
        assertThat(reminderLogRepository.findAll()).isEmpty();
    }

    // OPS4: no overdue loans → nothing to send
    @Test
    void jobSenzaPrestitiScaduti_nessunaEmail() {
        enableReminders(smtpPort);
        long a = createMember("Anna", "InTempo", "anna-intempo@example.com");
        long book = createBook("Libro InTempo", "Autore A");
        createLoan(book, a, LocalDate.now().minusDays(10), LocalDate.now().plusDays(4));

        overdueReminderService.runOverdueReminders();

        assertThat(greenMail.getReceivedMessages()).isEmpty();
        assertThat(reminderLogRepository.findAll()).isEmpty();
    }

    // OPS4: overdue member → the overdue template is emailed and a log row is
    // written for the member
    @Test
    void jobConIscrittoScaduto_inviaEmailERegistraIlLog() throws Exception {
        enableReminders(smtpPort);
        long a = createMember("Anna", "Scaduta", "anna-scaduta@example.com");
        long b = createMember("Bruno", "InTempo", "bruno-intempo@example.com");
        long bookA = createBook("Libro Scaduto", "Autore A");
        long bookB = createBook("Libro InTempo", "Autore B");
        createLoan(bookA, a, LocalDate.now().minusDays(30), LocalDate.now().minusDays(3));
        createLoan(bookB, b, LocalDate.now().minusDays(10), LocalDate.now().plusDays(4));

        overdueReminderService.runOverdueReminders();

        Message[] received = greenMail.getReceivedMessages();
        assertThat(received).hasSize(1);
        assertThat(received[0].getSubject()).isEqualTo("Prestiti in ritardo — Amelielib");
        assertThat((String) received[0].getContent())
                .contains("Gentile Anna Scaduta,")
                .contains("Libro Scaduto");
        assertThat(received[0].getAllRecipients()[0].toString()).contains("anna-scaduta@example.com");

        List<OverdueReminderLog> log = reminderLogRepository.findAll();
        assertThat(log).hasSize(1);
        assertThat(log.get(0).getMemberId()).isEqualTo(a);
    }

    // OPS4: second run within the interval → no new mail (per-member cooldown)
    @Test
    void secondaEsecuzioneInIntervallo_nessunaNuovaEmail() {
        enableReminders(smtpPort);
        long a = createMember("Anna", "Scaduta", "anna-scaduta@example.com");
        long book = createBook("Libro Scaduto", "Autore A");
        createLoan(book, a, LocalDate.now().minusDays(30), LocalDate.now().minusDays(3));

        overdueReminderService.runOverdueReminders();
        overdueReminderService.runOverdueReminders();

        assertThat(greenMail.getReceivedMessages()).hasSize(1);
        assertThat(reminderLogRepository.findAll()).hasSize(1);
    }

    // OPS4: after the configured interval (7 days) the member is reminded again
    @Test
    void dopoLIntervallo_inviaDiNuovo() {
        enableReminders(smtpPort);
        long a = createMember("Anna", "Scaduta", "anna-scaduta@example.com");
        long book = createBook("Libro Scaduto", "Autore A");
        createLoan(book, a, LocalDate.now().minusDays(30), LocalDate.now().minusDays(3));

        overdueReminderService.runOverdueReminders();
        clock.advanceDays(8);
        overdueReminderService.runOverdueReminders();

        assertThat(greenMail.getReceivedMessages()).hasSize(2);
        assertThat(reminderLogRepository.findAll()).hasSize(2);
    }

    // OPS4: multiple overdue loans of the same member → one reminder
    @Test
    void jobConDuplicati_unSoloPromemoria() {
        enableReminders(smtpPort);
        long a = createMember("Anna", "Duplicati", "anna-duplicati@example.com");
        long bookA = createBook("Libro Uno", "Autore A");
        long bookB = createBook("Libro Due", "Autore B");
        createLoan(bookA, a, LocalDate.now().minusDays(30), LocalDate.now().minusDays(3));
        createLoan(bookB, a, LocalDate.now().minusDays(20), LocalDate.now().minusDays(2));

        overdueReminderService.runOverdueReminders();

        assertThat(greenMail.getReceivedMessages()).hasSize(1);
        assertThat(reminderLogRepository.findAll()).hasSize(1);
    }

    private void enableReminders(Integer smtpPort) {
        String body = "{\"loanDays\":14,\"overdueRemindersEnabled\":true"
                + (smtpPort == null ? "" : ",\"smtpHost\":\"localhost\",\"smtpPort\":" + smtpPort
                + ",\"smtpFrom\":\"noreply@example.com\",\"smtpUseTls\":false")
                + "}";
        ResponseEntity<String> response = restTemplate.exchange("/api/admin/advanced",
                HttpMethod.PUT, new HttpEntity<>(body, jsonHeaders(adminToken)), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private String login(String username, String password) {
        String body = "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/auth/login",
                new HttpEntity<>(body, jsonHeaders(null)), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return response.getBody().split("\"token\":\"")[1].split("\"")[0];
    }

    private void reset(String token) {
        ResponseEntity<String> response = restTemplate.postForEntity("/api/admin/reset",
                new HttpEntity<>("", jsonHeaders(token)), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private long createMember(String firstName, String lastName, String email) {
        String body = "{\"firstName\":\"" + firstName + "\",\"lastName\":\"" + lastName
                + "\",\"email\":\"" + email + "\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/members",
                new HttpEntity<>(body, jsonHeaders(adminToken)), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return Long.parseLong(response.getBody().split("\"id\":")[1].split(",")[0].trim());
    }

    private long createBook(String title, String author) {
        String body = "{\"title\":\"" + title + "\",\"author\":\"" + author + "\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/books",
                new HttpEntity<>(body, jsonHeaders(adminToken)), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return Long.parseLong(response.getBody().split("\"id\":")[1].split(",")[0].trim());
    }

    private void createLoan(long bookId, long memberId, LocalDate checkoutDate, LocalDate dueDate) {
        String body = "{\"bookId\":" + bookId + ",\"memberId\":" + memberId
                + ",\"checkoutDate\":\"" + checkoutDate + "\",\"dueDate\":\"" + dueDate + "\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/loans",
                new HttpEntity<>(body, jsonHeaders(adminToken)), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    private static HttpHeaders jsonHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("Content-Type", "application/json");
        headers.set("Authorization", "Bearer " + token);
        return headers;
    }

    private static void deleteFile(String path) {
        try {
            Files.deleteIfExists(Path.of(path));
        } catch (IOException e) {
            throw new IllegalStateException("Unable to delete " + path, e);
        }
    }

    private static int freePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException("Unable to find a free port", e);
        }
    }

    /** Test clock: fixed instant, advanced by the tests to cross the interval. */
    @TestConfiguration
    static class TestClockConfig {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock();
        }
    }

    static class MutableClock extends Clock {
        private static final Instant START = Instant.parse("2026-12-09T12:00:00Z");

        private final AtomicReference<Instant> instant = new AtomicReference<>(START);

        void reset() {
            instant.set(START);
        }

        void advanceDays(long days) {
            instant.updateAndGet(i -> i.plus(days, ChronoUnit.DAYS));
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant.get();
        }
    }
}
