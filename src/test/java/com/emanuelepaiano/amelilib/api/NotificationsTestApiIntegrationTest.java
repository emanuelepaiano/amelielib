package com.emanuelepaiano.amelielib.api;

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

import static org.assertj.core.api.Assertions.assertThat;

/**
 * NS1 (TNS1.3): integration tests of {@code POST /api/admin/notifications/test}
 * against a fake SMTP server (GreenMail, test scope only). The auth filter is
 * active ({@code app.auth.enabled=true}): 401 without token, 403 for a
 * non-ADMIN role, 503 when the mail service is not configured, 502 on SMTP
 * transport failure, 200 with the message received by the fake server, and
 * the {@code smtpPassword} masked in {@code GET /api/admin/advanced}
 * (never in clear, pattern AM3).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = "app.auth.enabled=true")
class NotificationsTestApiIntegrationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Path ADVANCED_FILE = Path.of("target/test/amelilib-advanced.json");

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
        deleteAdvancedFile();
    }

    @BeforeEach
    void resetState() {
        deleteAdvancedFile();
        greenMail.reset();
    }

    // TNS1.3: no token → 401
    @Test
    void testSenzaToken_401() throws Exception {
        // java.net.http.HttpClient: the JDK HttpURLConnection (used by
        // TestRestTemplate) throws HttpRetryException on a 401 when the body
        // is sent in streaming mode, so the 401 case uses the modern client
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + "/api/admin/notifications/test"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"to\":\"membro@example.com\"}", StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> response = HttpClient.newHttpClient().send(request,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        assertThat(response.statusCode()).isEqualTo(401);
        JsonNode json = MAPPER.readTree(response.body());
        assertThat(json.path("status").asInt()).isEqualTo(401);
    }

    // TNS1.3: valid token but OPERATOR role → 403 (/api/admin/** requires ADMIN)
    @Test
    void testConRuoloOperator_403() {
        String adminToken = login("admin", "admin");
        createOperator(adminToken);
        String operatorToken = login("ns1-operator", "pw1");

        String body = "{\"to\":\"membro@example.com\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/admin/notifications/test",
                new HttpEntity<>(body, jsonHeaders(operatorToken)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).contains("Ruolo insufficiente");
    }

    // TNS1.3: mail service not configured (missing host or from) → 503
    @Test
    void testSmtpNonConfigurato_503() {
        String token = login("admin", "admin");

        String body = "{\"to\":\"membro@example.com\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/admin/notifications/test",
                new HttpEntity<>(body, jsonHeaders(token)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getBody()).contains("non configurato");
    }

    // TNS1.3: SMTP transport failure (no server on the port) → 502
    @Test
    void testSmtpInaccessibile_502() {
        String token = login("admin", "admin");
        configureSmtp(token, freePort(), null);

        String body = "{\"to\":\"membro@example.com\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/admin/notifications/test",
                new HttpEntity<>(body, jsonHeaders(token)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
        assertThat(response.getBody()).contains("fallito");
    }

    // TNS1.3: SMTP configured → 200 and the message is received by the fake server
    @Test
    void testSmtpConfigurato_200() throws Exception {
        String token = login("admin", "admin");
        configureSmtp(token, smtpPort, null);

        String body = "{\"to\":\"membro@example.com\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/admin/notifications/test",
                new HttpEntity<>(body, jsonHeaders(token)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode json = parse(response.getBody());
        assertThat(json.path("status").asText()).isEqualTo("sent");
        assertThat(json.path("to").asText()).isEqualTo("membro@example.com");

        Message[] received = greenMail.getReceivedMessages();
        assertThat(received).hasSize(1);
        assertThat(received[0].getSubject()).contains("Test email da");
        assertThat(received[0].getAllRecipients()[0].toString()).contains("membro@example.com");
    }

    // TNS1.3: the SMTP password is never exposed in clear (pattern AM3)
    @Test
    void getAdvanced_smtpPasswordMascherata() {
        String token = login("admin", "admin");
        configureSmtp(token, smtpPort, "smtp-pass-123");

        ResponseEntity<String> response = restTemplate.exchange("/api/admin/advanced",
                HttpMethod.GET, new HttpEntity<>(jsonHeaders(token)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode json = parse(response.getBody());
        assertThat(json.path("smtpPassword").asText()).isEqualTo("••••••");
        assertThat(response.getBody()).doesNotContain("smtp-pass-123");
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
        String body = "{\"username\":\"ns1-operator\",\"password\":\"pw1\",\"role\":\"OPERATOR\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/admin/users",
                new HttpEntity<>(body, jsonHeaders(adminToken)), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    private void configureSmtp(String token, int port, String password) {
        String body = "{\"loanDays\":14,\"smtpHost\":\"localhost\",\"smtpPort\":" + port
                + (password != null ? ",\"smtpPassword\":\"" + password + "\"" : "")
                + ",\"smtpFrom\":\"noreply@example.com\",\"smtpUseTls\":false}";
        ResponseEntity<String> response = restTemplate.exchange("/api/admin/advanced",
                HttpMethod.PUT, new HttpEntity<>(body, jsonHeaders(token)), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private JsonNode parse(String body) {
        try {
            return MAPPER.readTree(body);
        } catch (IOException e) {
            throw new IllegalStateException("Response non valida", e);
        }
    }

    private static void deleteAdvancedFile() {
        try {
            Files.deleteIfExists(ADVANCED_FILE);
        } catch (IOException e) {
            throw new IllegalStateException("Unable to delete the advanced settings file", e);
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

    private static int freePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException("Unable to find a free port", e);
        }
    }
}
