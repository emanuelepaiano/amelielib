package com.emanuelepaiano.amelielib.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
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
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * AG3 (TAG3.3): integration test di {@code POST /api/assistant/chat} contro
 * un server HTTP mock OpenAI-compatibile (JDK {@code HttpServer}, nessuna
 * dipendenza aggiuntiva): 401 senza token, 503 senza provider configurato,
 * round-trip completo con esecuzione tool (actions nella risposta), 502 su
 * errore del provider, chiave API LLM mascherata in {@code GET /api/admin/advanced}.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {"app.auth.enabled=true"})
class AssistantApiIntegrationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Path ADVANCED_FILE = Path.of("target/test/amelilib-advanced.json");

    private static HttpServer llmServer;
    private static String llmBaseUrl;
    private static final AtomicInteger llmRequests = new AtomicInteger();
    private static volatile boolean llmReturnsError = false;

    @Autowired
    private TestRestTemplate restTemplate;

    @LocalServerPort
    private int port;

    @BeforeAll
    static void startMockLlm() throws IOException {
        llmServer = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        llmServer.createContext("/v1/chat/completions", exchange -> {
            exchange.getRequestBody().readAllBytes();
            llmRequests.incrementAndGet();
            int status;
            String body;
            if (llmReturnsError) {
                status = 500;
                body = "{\"error\":\"mock provider failure\"}";
            } else if (llmRequests.get() % 2 == 1) {
                // prima chiamata della conversazione: il modello richiede un tool
                status = 200;
                body = "{\"choices\":[{\"message\":{\"content\":null,"
                        + "\"tool_calls\":[{\"id\":\"call_1\",\"type\":\"function\","
                        + "\"function\":{\"name\":\"list_books\",\"arguments\":\"{}\"}}]}}]}";
            } else {
                status = 200;
                body = "{\"choices\":[{\"message\":{\"content\":\"Ho eseguito la ricerca: 0 libri in catalogo.\"}}]}";
            }
            byte[] out = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, out.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(out);
            }
        });
        llmServer.start();
        llmBaseUrl = "http://localhost:" + llmServer.getAddress().getPort() + "/v1";
    }

    @AfterAll
    static void stopMockLlm() throws IOException {
        llmServer.stop(0);
        Files.deleteIfExists(ADVANCED_FILE);
    }

    @BeforeEach
    void resetState() throws IOException {
        Files.deleteIfExists(ADVANCED_FILE);
        llmRequests.set(0);
        llmReturnsError = false;
    }

    private HttpHeaders jsonHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return headers;
    }

    private String login() {
        String body = "{\"username\":\"admin\",\"password\":\"admin\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/auth/login",
                new HttpEntity<>(body, jsonHeaders(null)), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        try {
            return MAPPER.readTree(response.getBody()).path("token").asText();
        } catch (IOException e) {
            throw new IllegalStateException("Login response non valida", e);
        }
    }

    private void configureLlm(String token) {
        String body = "{\"loanDays\":14,\"llmBaseUrl\":\"" + llmBaseUrl
                + "\",\"llmApiKey\":\"sk-test\",\"llmModel\":\"test-model\"}";
        ResponseEntity<String> response = restTemplate.exchange("/api/admin/advanced",
                HttpMethod.PUT, new HttpEntity<>(body, jsonHeaders(token)), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    // TAG3.3: senza token → 401
    @Test
    void chatSenzaToken_401() throws Exception {
        // java.net.http.HttpClient: the JDK HttpURLConnection (used by
        // TestRestTemplate) throws HttpRetryException on a 401 when the body
        // is sent in streaming mode, so the 401 case uses the modern client
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + "/api/assistant/chat"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"message\":\"Ciao\"}", StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> response = HttpClient.newHttpClient().send(request,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        assertThat(response.statusCode()).isEqualTo(401);
        JsonNode json = MAPPER.readTree(response.body());
        assertThat(json.path("status").asInt()).isEqualTo(401);
    }

    // TAG3.3: nessun provider configurato → 503
    @Test
    void chatSenzaProvider_503() {
        String token = login();
        String body = "{\"message\":\"Ciao\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/assistant/chat",
                new HttpEntity<>(body, jsonHeaders(token)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getBody()).contains("Nessun provider LLM configurato");
    }

    // TAG3.3: round-trip completo — il provider richiede un tool, il service lo
    // esegue e il modello risponde: reply + actions + conversationId
    @Test
    void chatConProvider_rispostaConAzioni() {
        String token = login();
        configureLlm(token);

        String body = "{\"message\":\"Ci sono libri in catalogo?\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/assistant/chat",
                new HttpEntity<>(body, jsonHeaders(token)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode json = parse(response.getBody());
        assertThat(json.path("reply").asText()).contains("Ho eseguito la ricerca");
        assertThat(json.path("actions").get(0).asText()).isEqualTo("list_books");
        assertThat(json.path("conversationId").asText()).isNotBlank();
        assertThat(llmRequests.get()).isEqualTo(2);
    }

    // TAG3.3: errore del provider (HTTP 500) → 502
    @Test
    void chatProviderErrore_502() {
        String token = login();
        configureLlm(token);
        llmReturnsError = true;

        String body = "{\"message\":\"Ciao\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/assistant/chat",
                new HttpEntity<>(body, jsonHeaders(token)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
        assertThat(response.getBody()).contains("500");
    }

    // TAG3.3: la chiave API LLM non esce mai in chiaro (pattern AM3)
    @Test
    void getAdvanced_chiaveLlmMascherata() {
        String token = login();
        configureLlm(token);

        ResponseEntity<String> response = restTemplate.exchange("/api/admin/advanced",
                HttpMethod.GET, new HttpEntity<>(jsonHeaders(token)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode json = parse(response.getBody());
        assertThat(json.path("llmBaseUrl").asText()).isEqualTo(llmBaseUrl);
        assertThat(json.path("llmModel").asText()).isEqualTo("test-model");
        assertThat(json.path("llmApiKey").asText()).isEqualTo("••••••");
        assertThat(response.getBody()).doesNotContain("sk-test");
    }

    private JsonNode parse(String body) {
        try {
            return MAPPER.readTree(body);
        } catch (IOException e) {
            throw new IllegalStateException("Response non valida", e);
        }
    }
}
