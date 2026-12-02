package com.emanuelepaiano.amelielib.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.ServerSetup;
import com.sun.net.httpserver.HttpServer;
import jakarta.mail.Message;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * AG5 (TAG5.3): integration tests of the assistant's {@code send_email} tool
 * against a fake SMTP server (GreenMail, test scope only) and a mock
 * OpenAI-compatible LLM (JDK {@link HttpServer}): the ADMIN can send an
 * email (received by the fake server, {@code send_email} in the response
 * actions), the non-ADMIN role is blocked (tool error, no email), and an
 * unconfigured mail service produces a tool error (503) without crashing.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = "app.auth.enabled=true")
class AssistantEmailToolApiIntegrationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Path ADVANCED_FILE = Path.of("target/test/amelilib-advanced.json");

    private static GreenMail greenMail;
    private static int smtpPort;
    private static HttpServer llmServer;
    private static String llmBaseUrl;
    private static final AtomicInteger llmRequests = new AtomicInteger();
    private static volatile String lastLlmRequestBody;

    @Autowired
    private TestRestTemplate restTemplate;

    @BeforeAll
    static void startServers() throws IOException {
        smtpPort = freePort();
        greenMail = new GreenMail(new ServerSetup(smtpPort, "localhost", ServerSetup.PROTOCOL_SMTP));
        greenMail.start();

        // Mock OpenAI-compatible: la prima chiamata della conversazione
        // richiede il tool send_email, la seconda produce la risposta finale.
        llmServer = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        llmServer.createContext("/v1/chat/completions", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            lastLlmRequestBody = body;
            llmRequests.incrementAndGet();
            String response;
            if (llmRequests.get() % 2 == 1) {
                String args = "{\"to\":\"membro@example.com\",\"subject\":\"Promemoria libri scaduti\","
                        + "\"body\":\"Ciao, hai dei libri in ritardo.\"}";
                response = "{\"choices\":[{\"message\":{\"content\":null,"
                        + "\"tool_calls\":[{\"id\":\"call_1\",\"type\":\"function\","
                        + "\"function\":{\"name\":\"send_email\",\"arguments\":\""
                        + args.replace("\"", "\\\"") + "\"}}]}}]}";
            } else {
                response = "{\"choices\":[{\"message\":{\"content\":\"Ho inviato l'email come richiesto.\"}}]}";
            }
            byte[] out = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, out.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(out);
            }
        });
        llmServer.start();
        llmBaseUrl = "http://localhost:" + llmServer.getAddress().getPort() + "/v1";
    }

    @AfterAll
    static void stopServers() {
        llmServer.stop(0);
        greenMail.stop();
        deleteAdvancedFile();
    }

    @BeforeEach
    void resetState() {
        deleteAdvancedFile();
        greenMail.reset();
        llmRequests.set(0);
        lastLlmRequestBody = null;
    }

    // TAG5.3: l'ADMIN chiede un'email → l'email è realmente inviata (SMTP finto)
    @Test
    void adminChiedeEmail_lEmailVieneInviata() throws Exception {
        String adminToken = login("admin", "admin");
        configureLlmAndSmtp(adminToken);

        ResponseEntity<String> response = postChat(adminToken, "Invia un'email a Marco");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode json = parse(response.getBody());
        assertThat(json.path("actions").toString()).contains("send_email");

        Message[] messages = greenMail.getReceivedMessages();
        assertThat(messages).hasSize(1);
        assertThat(messages[0].getSubject()).isEqualTo("Promemoria libri scaduti");
        assertThat(String.valueOf(messages[0].getContent())).contains("libri in ritardo");
    }

    // TAG5.3: ruolo non ADMIN → il tool è bloccato, nessuna email inviata
    @Test
    void operatorNonPuoInviareEmail() {
        String adminToken = login("admin", "admin");
        String operatorToken = createAndLoginOperator(adminToken);
        configureLlmAndSmtp(adminToken);

        ResponseEntity<String> response = postChat(operatorToken, "Invia un'email a Marco");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        // L'errore del tool è passato al modello (visibile nella seconda chiamata LLM)
        assertThat(lastLlmRequestBody).contains("riservato");
        assertThat(greenMail.getReceivedMessages()).isEmpty();
    }

    // TAG5.3: servizio email non configurato → errore del tool (503), nessun crash
    @Test
    void emailNonConfigurata_erroreNelTool() {
        String adminToken = login("admin", "admin");
        configureLlmOnly(adminToken);

        ResponseEntity<String> response = postChat(adminToken, "Invia un'email a Marco");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(lastLlmRequestBody).contains("503");
        assertThat(greenMail.getReceivedMessages()).isEmpty();
    }

    // ---- helpers -------------------------------------------------------------

    private String login(String username, String password) {
        HttpHeaders headers = jsonHeaders(null);
        ResponseEntity<String> response = restTemplate.exchange("/api/auth/login",
                HttpMethod.POST,
                new HttpEntity<>("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}", headers),
                String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        try {
            return MAPPER.readTree(response.getBody()).path("token").asText();
        } catch (IOException e) {
            throw new IllegalStateException("Login response non valida", e);
        }
    }

    private String createAndLoginOperator(String adminToken) {
        // Username univoco per run: l'H2 in memoria è condiviso tra le classi di test
        String username = "op-ag5-" + System.nanoTime();
        HttpHeaders headers = jsonHeaders(adminToken);
        String body = "{\"username\":\"" + username + "\",\"password\":\"op-pass-1\",\"role\":\"OPERATOR\"}";
        ResponseEntity<String> created = restTemplate.exchange("/api/admin/users",
                HttpMethod.POST, new HttpEntity<>(body, headers), String.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return login(username, "op-pass-1");
    }

    private void configureLlmAndSmtp(String token) {
        configureAdvanced(token, "{\"loanDays\":14,\"llmBaseUrl\":\"" + llmBaseUrl + "\",\"llmApiKey\":\"sk-test\","
                + "\"llmModel\":\"test-model\",\"smtpHost\":\"localhost\",\"smtpPort\":" + smtpPort
                + ",\"smtpFrom\":\"amelilib@example.com\",\"smtpUseTls\":false}");
    }

    private void configureLlmOnly(String token) {
        configureAdvanced(token, "{\"loanDays\":14,\"llmBaseUrl\":\"" + llmBaseUrl + "\",\"llmApiKey\":\"sk-test\","
                + "\"llmModel\":\"test-model\"}");
    }

    private void configureAdvanced(String token, String body) {
        ResponseEntity<String> response = restTemplate.exchange("/api/admin/advanced",
                HttpMethod.PUT, new HttpEntity<>(body, jsonHeaders(token)), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private ResponseEntity<String> postChat(String token, String message) {
        return restTemplate.exchange("/api/assistant/chat",
                HttpMethod.POST,
                new HttpEntity<>("{\"message\":\"" + message + "\"}", jsonHeaders(token)),
                String.class);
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

    private static void deleteAdvancedFile() {
        try {
            Files.deleteIfExists(ADVANCED_FILE);
        } catch (IOException e) {
            throw new IllegalStateException("Unable to delete the advanced settings file", e);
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
