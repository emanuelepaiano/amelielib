package com.emanuelepaiano.amelielib.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.ServerSetup;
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
 * NS2 (TNS2.1 + TNS2.2): integration tests of the email notification
 * endpoints against a fake SMTP server (GreenMail, test scope only).
 * The auth filter is active ({@code app.auth.enabled=true}): 401 without
 * token, 403 for a non-ADMIN role, 200 for the ADMIN (templates seeded on
 * first access, update persisted, preview renders the placeholders without
 * sending anything), 404 for unknown template/member, 400 for an invalid
 * body.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = "app.auth.enabled=true")
class NotificationsTemplatesApiIntegrationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Path TEMPLATES_FILE = Path.of("target/test/amelilib-templates.json");
    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ITALIAN);

    private static GreenMail greenMail;
    private static int smtpPort;

    @Autowired
    private TestRestTemplate restTemplate;

    @LocalServerPort
    private int port;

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
        deleteTemplatesFile();
        greenMail.reset();
    }

    // TNS2.1: no token → 401
    @Test
    void templatesSenzaToken_401() {
        ResponseEntity<String> response = restTemplate.getForEntity("/api/notifications/templates", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    // TNS2.1: valid token but OPERATOR role → 403 (/api/notifications/** requires ADMIN)
    @Test
    void templatesConRuoloOperator_403() {
        String adminToken = login("admin", "admin");
        createOperator(adminToken);
        String operatorToken = login("ns2-operator", "pw1");

        ResponseEntity<String> response = restTemplate.exchange("/api/notifications/templates",
                HttpMethod.GET, new HttpEntity<>(jsonHeaders(operatorToken)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).contains("Ruolo insufficiente");
    }

    // TNS2.1: ADMIN → 200 with the two seeded defaults (overdue + generic)
    @Test
    void templatesConAdmin_200() {
        String token = login("admin", "admin");

        ResponseEntity<String> response = restTemplate.exchange("/api/notifications/templates",
                HttpMethod.GET, new HttpEntity<>(jsonHeaders(token)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode json = parse(response.getBody());
        assertThat(json.isArray()).isTrue();
        assertThat(json).hasSize(2);
        assertThat(json.get(0).path("id").asText()).isEqualTo("overdue");
        assertThat(json.get(0).path("subject").asText()).contains("{{appName}}");
        assertThat(json.get(0).path("body").asText()).contains("{{overdueBooks}}");
        assertThat(json.get(1).path("id").asText()).isEqualTo("generic");
        // the file is seeded on first access
        assertThat(Files.isRegularFile(TEMPLATES_FILE)).isTrue();
    }

    // TNS2.1: ADMIN customizes a template → 200 and the change is persisted
    @Test
    void updateTemplateConAdmin_200() {
        String token = login("admin", "admin");

        String body = "{\"subject\":\"Oggetto personalizzato\",\"body\":\"Ciao {{firstName}}!\"}";
        ResponseEntity<String> response = restTemplate.exchange("/api/notifications/templates/overdue",
                HttpMethod.PUT, new HttpEntity<>(body, jsonHeaders(token)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode json = parse(response.getBody());
        assertThat(json.path("id").asText()).isEqualTo("overdue");
        assertThat(json.path("subject").asText()).isEqualTo("Oggetto personalizzato");
        assertThat(json.path("body").asText()).isEqualTo("Ciao {{firstName}}!");

        // persisted: a fresh GET returns the customized template
        ResponseEntity<String> list = restTemplate.exchange("/api/notifications/templates",
                HttpMethod.GET, new HttpEntity<>(jsonHeaders(token)), String.class);
        JsonNode overdue = parse(list.getBody()).get(0);
        assertThat(overdue.path("subject").asText()).isEqualTo("Oggetto personalizzato");
    }

    // TNS2.1: unknown template id → 404
    @Test
    void updateTemplateConIdSconosciuto_404() {
        String token = login("admin", "admin");

        String body = "{\"subject\":\"s\",\"body\":\"b\"}";
        ResponseEntity<String> response = restTemplate.exchange("/api/notifications/templates/unknown",
                HttpMethod.PUT, new HttpEntity<>(body, jsonHeaders(token)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).contains("unknown");
    }

    // TNS2.1: blank subject → 400 (Bean Validation)
    @Test
    void updateTemplateConSubjectVuoto_400() {
        String token = login("admin", "admin");

        String body = "{\"subject\":\"  \",\"body\":\"b\"}";
        ResponseEntity<String> response = restTemplate.exchange("/api/notifications/templates/overdue",
                HttpMethod.PUT, new HttpEntity<>(body, jsonHeaders(token)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).contains("subject");
    }

    // TNS2.2: no token → 401
    @Test
    void previewSenzaToken_401() throws Exception {
        // java.net.http.HttpClient: the JDK HttpURLConnection (used by
        // TestRestTemplate) throws HttpRetryException on a 401 when the body
        // is sent in streaming mode, so the 401 case uses the modern client
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + "/api/notifications/preview"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"templateId\":\"overdue\",\"memberId\":1}", StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> response = HttpClient.newHttpClient().send(request,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        assertThat(response.statusCode()).isEqualTo(401);
    }

    // TNS2.2: valid token but OPERATOR role → 403
    @Test
    void previewConRuoloOperator_403() {
        String adminToken = login("admin", "admin");
        createOperator(adminToken);
        String operatorToken = login("ns2-operator", "pw1");

        String body = "{\"templateId\":\"overdue\",\"memberId\":1}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/notifications/preview",
                new HttpEntity<>(body, jsonHeaders(operatorToken)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).contains("Ruolo insufficiente");
    }

    // TNS2.2: ADMIN previews the overdue template for a member with an
    // overdue loan → 200 with the placeholders rendered, no mail sent
    @Test
    void previewConAdmin_200() {
        String token = login("admin", "admin");
        long memberId = createMember("Maria", "Rossi", "maria@example.com");
        long bookId = createBook("Il Signore degli Anelli", "Tolkien");
        createLoan(bookId, memberId, LocalDate.now().minusDays(30), LocalDate.now().minusDays(3));

        String body = "{\"templateId\":\"overdue\",\"memberId\":" + memberId + "}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/notifications/preview",
                new HttpEntity<>(body, jsonHeaders(token)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode json = parse(response.getBody());
        assertThat(json.path("subject").asText()).isEqualTo("Prestiti in ritardo — Amelielib");
        assertThat(json.path("body").asText())
                .contains("Gentile Maria Rossi,")
                .contains("1 prestiti in ritardo")
                .contains("Il Signore degli Anelli")
                .contains("Amelielib — la libreria di amelie")
                .contains(LocalDate.now().format(DATE_FORMAT));
        // the preview does not send anything
        assertThat(greenMail.getReceivedMessages()).isEmpty();
    }

    // TNS2.2: unknown template id → 404
    @Test
    void previewConTemplateSconosciuto_404() {
        String token = login("admin", "admin");
        long memberId = createMember("Maria", "Rossi", "maria@example.com");

        String body = "{\"templateId\":\"unknown\",\"memberId\":" + memberId + "}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/notifications/preview",
                new HttpEntity<>(body, jsonHeaders(token)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).contains("unknown");
    }

    // TNS2.2: unknown member id → 404
    @Test
    void previewConIscrittoSconosciuto_404() {
        String token = login("admin", "admin");

        String body = "{\"templateId\":\"overdue\",\"memberId\":999999}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/notifications/preview",
                new HttpEntity<>(body, jsonHeaders(token)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).contains("999999");
    }

    // TNS2.2: missing memberId → 400 (Bean Validation)
    @Test
    void previewConBodyNonValido_400() {
        String token = login("admin", "admin");

        String body = "{\"templateId\":\"overdue\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/notifications/preview",
                new HttpEntity<>(body, jsonHeaders(token)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).contains("memberId");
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

    private void createOperator(String adminToken) {
        String body = "{\"username\":\"ns2-operator\",\"password\":\"pw1\",\"role\":\"OPERATOR\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/admin/users",
                new HttpEntity<>(body, jsonHeaders(adminToken)), String.class);
        // the in-memory DB persists across the tests of this class: the user
        // created by a previous test is already there (400 = already in use)
        assertThat(response.getStatusCode())
                .isIn(HttpStatus.CREATED, HttpStatus.BAD_REQUEST);
    }

    private long createMember(String firstName, String lastName, String email) {
        String body = "{\"firstName\":\"" + firstName + "\",\"lastName\":\"" + lastName
                + "\",\"email\":\"" + email + "\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/members",
                new HttpEntity<>(body, jsonHeaders(login("admin", "admin"))), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return parse(response.getBody()).path("id").asLong();
    }

    private long createBook(String title, String author) {
        String body = "{\"title\":\"" + title + "\",\"author\":\"" + author
                + "\",\"isbn\":\"isbn-" + title + "\",\"publishedDate\":\"1954-07-16\",\"genre\":\"Fantasy\",\"status\":\"AVAILABLE\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/books",
                new HttpEntity<>(body, jsonHeaders(login("admin", "admin"))), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return parse(response.getBody()).path("id").asLong();
    }

    private void createLoan(long bookId, long memberId, LocalDate checkoutDate, LocalDate dueDate) {
        String body = "{\"bookId\":" + bookId + ",\"memberId\":" + memberId
                + ",\"checkoutDate\":\"" + checkoutDate + "\",\"dueDate\":\"" + dueDate + "\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/loans",
                new HttpEntity<>(body, jsonHeaders(login("admin", "admin"))), String.class);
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

    private static void deleteTemplatesFile() {
        try {
            Files.deleteIfExists(TEMPLATES_FILE);
        } catch (IOException e) {
            throw new IllegalStateException("Unable to delete the templates file", e);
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
