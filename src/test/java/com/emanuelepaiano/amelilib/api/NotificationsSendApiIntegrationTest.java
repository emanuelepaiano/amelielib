package com.emanuelepaiano.amelielib.api;

import com.emanuelepaiano.amelielib.model.Member;
import com.emanuelepaiano.amelielib.repository.MemberRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.ServerSetup;
import jakarta.mail.Message;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * NS2 (TNS2.3): integration tests of {@code POST /api/notifications/send}
 * against a fake SMTP server (GreenMail, test scope only).
 * The auth filter is active ({@code app.auth.enabled=true}): 401 without
 * token, 403 for a non-ADMIN role, 200 for the ADMIN (MEMBERS/OVERDUE
 * recipients, per-member results, subject/body overrides), 503 when the
 * mail service is not configured, 404 for unknown template/member, 400 for
 * an invalid body. The business DB is reset before each test
 * ({@code POST /api/admin/reset}) so that the OVERDUE recipient selection
 * is hermetic (the in-memory H2 is shared across test classes).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = "app.auth.enabled=true")
class NotificationsSendApiIntegrationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Path TEMPLATES_FILE = Path.of("target/test/amelilib-templates.json");
    private static final Path ADVANCED_FILE = Path.of("target/test/amelilib-advanced.json");
    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ITALIAN);

    private static GreenMail greenMail;
    private static int smtpPort;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private MemberRepository memberRepository;

    @LocalServerPort
    private int port;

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
        // Reset the business DB (in-memory H2 shared across test classes):
        // the OVERDUE recipient selection must see only the data of this test.
        String token = login("admin", "admin");
        reset(token);
        adminToken = login("admin", "admin");
        deleteFile(TEMPLATES_FILE);
        deleteFile(ADVANCED_FILE);
        greenMail.reset();
    }

    // TNS2.3: no token → 401
    @Test
    void sendSenzaToken_401() throws Exception {
        // java.net.http.HttpClient: the JDK HttpURLConnection (used by
        // TestRestTemplate) throws HttpRetryException on a 401 when the body
        // is sent in streaming mode, so the 401 case uses the modern client
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + "/api/notifications/send"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"templateId\":\"overdue\",\"recipients\":{\"kind\":\"MEMBERS\",\"memberIds\":[1]}}",
                        StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> response = HttpClient.newHttpClient().send(request,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        assertThat(response.statusCode()).isEqualTo(401);
    }

    // TNS2.3: valid token but OPERATOR role → 403 (/api/notifications/** requires ADMIN)
    @Test
    void sendConRuoloOperator_403() {
        createOperator(adminToken);
        String operatorToken = login("ns2send-operator", "pw1");

        String body = "{\"templateId\":\"overdue\",\"recipients\":{\"kind\":\"MEMBERS\",\"memberIds\":[1]}}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/notifications/send",
                new HttpEntity<>(body, jsonHeaders(operatorToken)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).contains("Ruolo insufficiente");
    }

    // TNS2.3: ADMIN sends to explicit members → 200; members without an
    // email are skipped (NO_EMAIL), the others receive the rendered template
    @Test
    void sendConIscrittiConEmail_200() throws Exception {
        configureSmtp(smtpPort);
        long a = createMember("Anna", "Bianchi", "anna-send@example.com");
        long b = createMember("Bruno", "Verdi", "bruno-send@example.com");
        // a member without email cannot be created via the API (email is
        // required): insert it directly to cover the NO_EMAIL case
        Member noEmail = memberRepository.save(new Member("Carla", "Neri", null, null, LocalDate.now()));
        long c = noEmail.getId();

        String body = "{\"templateId\":\"overdue\",\"recipients\":{\"kind\":\"MEMBERS\",\"memberIds\":["
                + a + "," + b + "," + c + "]}}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/notifications/send",
                new HttpEntity<>(body, jsonHeaders(adminToken)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode json = parse(response.getBody());
        assertThat(json.path("sent").asInt()).isEqualTo(2);
        assertThat(json.path("failed").asInt()).isEqualTo(0);
        assertThat(json.path("skipped").asInt()).isEqualTo(1);
        assertThat(json.path("details")).hasSize(3);
        assertThat(json.path("details").get(0).path("memberId").asLong()).isEqualTo(a);
        assertThat(json.path("details").get(0).path("email").asText()).isEqualTo("anna-send@example.com");
        assertThat(json.path("details").get(0).path("status").asText()).isEqualTo("SENT");
        assertThat(json.path("details").get(1).path("status").asText()).isEqualTo("SENT");
        assertThat(json.path("details").get(2).path("memberId").asLong()).isEqualTo(c);
        assertThat(json.path("details").get(2).path("email").isNull());
        assertThat(json.path("details").get(2).path("status").asText()).isEqualTo("NO_EMAIL");

        Message[] received = greenMail.getReceivedMessages();
        assertThat(received).hasSize(2);
        assertThat(received[0].getSubject()).isEqualTo("Prestiti in ritardo — Amelielib");
        assertThat((String) received[0].getContent()).contains("Gentile Anna Bianchi,");
        assertThat(received[0].getAllRecipients()[0].toString()).contains("anna-send@example.com");
    }

    // TNS2.3: kind=OVERDUE → exactly the members with an overdue PENDING loan
    // are emailed (same rule as GET /api/loans?overdue=true)
    @Test
    void sendConOverdue_200() throws Exception {
        configureSmtp(smtpPort);
        long a = createMember("Anna", "Overdue", "anna-overdue@example.com");
        long b = createMember("Bruno", "InTempo", "bruno-intempo@example.com");
        long c = createMember("Carla", "SenzaPrestiti", "carla-senza@example.com");
        long bookA = createBook("Libro Ritardato", "Autore A");
        long bookB = createBook("Libro InTempo", "Autore B");
        createLoan(bookA, a, LocalDate.now().minusDays(30), LocalDate.now().minusDays(3));
        createLoan(bookB, b, LocalDate.now().minusDays(10), LocalDate.now().plusDays(4));

        String body = "{\"templateId\":\"overdue\",\"recipients\":{\"kind\":\"OVERDUE\"}}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/notifications/send",
                new HttpEntity<>(body, jsonHeaders(adminToken)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode json = parse(response.getBody());
        assertThat(json.path("sent").asInt()).isEqualTo(1);
        assertThat(json.path("failed").asInt()).isEqualTo(0);
        assertThat(json.path("skipped").asInt()).isEqualTo(0);
        assertThat(json.path("details")).hasSize(1);
        assertThat(json.path("details").get(0).path("memberId").asLong()).isEqualTo(a);
        assertThat(json.path("details").get(0).path("status").asText()).isEqualTo("SENT");

        Message[] received = greenMail.getReceivedMessages();
        assertThat(received).hasSize(1);
        assertThat(received[0].getAllRecipients()[0].toString()).contains("anna-overdue@example.com");
        assertThat((String) received[0].getContent())
                .contains("Gentile Anna Overdue,")
                .contains("1 prestiti in ritardo")
                .contains("Libro Ritardato");
    }

    // TNS2.3: mail service not configured → 503 before any send
    @Test
    void sendConSmtpNonConfigurato_503() {
        long a = createMember("Anna", "SenzaSmtp", "anna-senzasmtp@example.com");

        String body = "{\"templateId\":\"overdue\",\"recipients\":{\"kind\":\"MEMBERS\",\"memberIds\":[" + a + "]}}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/notifications/send",
                new HttpEntity<>(body, jsonHeaders(adminToken)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getBody()).contains("non configurato");
        assertThat(greenMail.getReceivedMessages()).isEmpty();
    }

    // TNS2.3: SMTP unreachable → 200 with every member FAILED (the batch is
    // not aborted) and no mail received
    @Test
    void sendConSmtpInaccessibile_tuttiFalliti() {
        configureSmtp(freePort());
        long a = createMember("Anna", "Fallita", "anna-fallita@example.com");

        String body = "{\"templateId\":\"overdue\",\"recipients\":{\"kind\":\"MEMBERS\",\"memberIds\":[" + a + "]}}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/notifications/send",
                new HttpEntity<>(body, jsonHeaders(adminToken)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode json = parse(response.getBody());
        assertThat(json.path("sent").asInt()).isEqualTo(0);
        assertThat(json.path("failed").asInt()).isEqualTo(1);
        assertThat(json.path("skipped").asInt()).isEqualTo(0);
        assertThat(json.path("details")).hasSize(1);
        assertThat(json.path("details").get(0).path("status").asText()).isEqualTo("FAILED");
        assertThat(json.path("details").get(0).path("error").asText()).contains("fallito");
        assertThat(greenMail.getReceivedMessages()).isEmpty();
    }

    // TNS2.3: subject/body in the request override the template's values
    // (still rendered with the placeholders)
    @Test
    void sendConOverrideSubjectBody_200() throws Exception {
        configureSmtp(smtpPort);
        long a = createMember("Anna", "Custom", "anna-custom@example.com");

        String body = "{\"templateId\":\"generic\",\"recipients\":{\"kind\":\"MEMBERS\",\"memberIds\":[" + a
                + "]},\"subject\":\"Oggetto custom per {{firstName}}\",\"body\":\"Corpo custom\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/notifications/send",
                new HttpEntity<>(body, jsonHeaders(adminToken)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode json = parse(response.getBody());
        assertThat(json.path("sent").asInt()).isEqualTo(1);

        Message[] received = greenMail.getReceivedMessages();
        assertThat(received).hasSize(1);
        assertThat(received[0].getSubject()).isEqualTo("Oggetto custom per Anna");
        assertThat(received[0].getContent()).isEqualTo("Corpo custom");
    }

    // TNS2.3: unknown template id → 404
    @Test
    void sendConTemplateSconosciuto_404() {
        configureSmtp(smtpPort);
        long a = createMember("Anna", "Template", "anna-template@example.com");

        String body = "{\"templateId\":\"unknown\",\"recipients\":{\"kind\":\"MEMBERS\",\"memberIds\":[" + a + "]}}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/notifications/send",
                new HttpEntity<>(body, jsonHeaders(adminToken)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).contains("unknown");
    }

    // TNS2.3: unknown member id (kind=MEMBERS) → 404
    @Test
    void sendConIscrittoSconosciuto_404() {
        configureSmtp(smtpPort);

        String body = "{\"templateId\":\"overdue\",\"recipients\":{\"kind\":\"MEMBERS\",\"memberIds\":[999999]}}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/notifications/send",
                new HttpEntity<>(body, jsonHeaders(adminToken)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).contains("999999");
    }

    // TNS2.3: empty memberIds (kind=MEMBERS) → 400
    @Test
    void sendConMemberIdsVuoti_400() {
        configureSmtp(smtpPort);

        String body = "{\"templateId\":\"overdue\",\"recipients\":{\"kind\":\"MEMBERS\",\"memberIds\":[]}}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/notifications/send",
                new HttpEntity<>(body, jsonHeaders(adminToken)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).contains("memberIds");
    }

    // TNS2.3: invalid kind → 400 (Jackson cannot deserialize the enum)
    @Test
    void sendConKindInvalido_400() {
        String body = "{\"templateId\":\"overdue\",\"recipients\":{\"kind\":\"FOO\",\"memberIds\":[1]}}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/notifications/send",
                new HttpEntity<>(body, jsonHeaders(adminToken)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).contains("Corpo di richiesta non valido");
    }

    private String login(String username, String password) {
        String body = "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/auth/login",
                new HttpEntity<>(body, jsonHeaders(null)), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        try {
            return MAPPER.readTree(response.getBody()).path("token").asText();
        } catch (IOException e) {
            throw new IllegalStateException("Login response non valida", e);
        }
    }

    private void reset(String token) {
        ResponseEntity<String> response = restTemplate.postForEntity("/api/admin/reset",
                new HttpEntity<>(jsonHeaders(token)), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private void createOperator(String adminToken) {
        String body = "{\"username\":\"ns2send-operator\",\"password\":\"pw1\",\"role\":\"OPERATOR\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/admin/users",
                new HttpEntity<>(body, jsonHeaders(adminToken)), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    private void configureSmtp(int port) {
        String body = "{\"loanDays\":14,\"smtpHost\":\"localhost\",\"smtpPort\":" + port
                + ",\"smtpFrom\":\"noreply@example.com\",\"smtpUseTls\":false}";
        ResponseEntity<String> response = restTemplate.exchange("/api/admin/advanced",
                HttpMethod.PUT, new HttpEntity<>(body, jsonHeaders(adminToken)), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private long createMember(String firstName, String lastName, String email) {
        String body = "{\"firstName\":\"" + firstName + "\",\"lastName\":\"" + lastName
                + "\",\"email\":\"" + email + "\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/members",
                new HttpEntity<>(body, jsonHeaders(adminToken)), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return parse(response.getBody()).path("id").asLong();
    }

    private long createBook(String title, String author) {
        String body = "{\"title\":\"" + title + "\",\"author\":\"" + author
                + "\",\"isbn\":\"isbn-" + title + "\",\"publishedDate\":\"1954-07-16\",\"genre\":\"Fantasy\",\"status\":\"AVAILABLE\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/books",
                new HttpEntity<>(body, jsonHeaders(adminToken)), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return parse(response.getBody()).path("id").asLong();
    }

    private void createLoan(long bookId, long memberId, LocalDate checkoutDate, LocalDate dueDate) {
        String body = "{\"bookId\":" + bookId + ",\"memberId\":" + memberId
                + ",\"checkoutDate\":\"" + checkoutDate + "\",\"dueDate\":\"" + dueDate + "\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/loans",
                new HttpEntity<>(body, jsonHeaders(adminToken)), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    private JsonNode parse(String body) {
        try {
            return MAPPER.readTree(body);
        } catch (IOException e) {
            throw new IllegalStateException("Response non valida", e);
        }
    }

    private static HttpHeaders jsonHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return headers;
    }

    private static void deleteFile(Path path) {
        try {
            Files.deleteIfExists(path);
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
}
