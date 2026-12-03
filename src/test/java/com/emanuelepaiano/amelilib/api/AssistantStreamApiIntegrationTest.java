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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * ST1 (TST1.3): integration test di {@code POST /api/assistant/chat/stream}
 * contro un server HTTP mock OpenAI-compatibile in streaming (JDK
 * {@code HttpServer}, nessuna dipendenza aggiuntiva): 401 senza token,
 * 503 JSON prima dell'inizio dello stream senza provider configurato,
 * round-trip completo (eventi {@code token}/{@code action}/{@code done}),
 * evento {@code error} 502 su errore del provider, evento {@code error}
 * 504 su timeout.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {"app.auth.enabled=true"})
class AssistantStreamApiIntegrationTest {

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
                // prima chiamata della conversazione: il modello richiede un tool (chunk SSE)
                status = 200;
                body = "data: {\"choices\":[{\"delta\":{\"content\":null,"
                        + "\"tool_calls\":[{\"index\":0,\"id\":\"call_1\",\"type\":\"function\","
                        + "\"function\":{\"name\":\"list_books\",\"arguments\":\"{}\"}}]}}]}\n\n"
                        + "data: [DONE]\n\n";
            } else {
                status = 200;
                body = "data: {\"choices\":[{\"delta\":{\"content\":\"Ho eseguito\"}}]}\n\n"
                        + "data: {\"choices\":[{\"delta\":{\"content\":\" la ricerca: 0 libri.\"}}]}\n\n"
                        + "data: [DONE]\n\n";
            }
            byte[] out = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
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

    // ST1 (TST1.3): senza token → 401
    @Test
    void streamSenzaToken_401() throws Exception {
        HttpResponse<String> response = postStream(null, "Ciao");

        assertThat(response.statusCode()).isEqualTo(401);
        JsonNode json = parse(response.body());
        assertThat(json.path("status").asInt()).isEqualTo(401);
    }

    // ST1 (TST1.3): nessun provider configurato → 503 JSON prima dell'inizio dello stream
    @Test
    void streamSenzaProvider_503JsonPrimaDelFlusso() throws Exception {
        String token = login();

        HttpResponse<String> response = postStream(token, "Ciao");

        assertThat(response.statusCode()).isEqualTo(503);
        assertThat(response.headers().firstValue("Content-Type").orElse(""))
                .startsWith("application/json");
        JsonNode json = parse(response.body());
        assertThat(json.path("status").asInt()).isEqualTo(503);
        assertThat(json.path("message").asText()).contains("Nessun provider LLM configurato");
    }

    // ST1 (TST1.3): round-trip completo — eventi token, action e done con conversationId
    @Test
    void streamConProvider_emetteTokenActionEDone() throws Exception {
        String token = login();
        configureLlm(token);

        HttpResponse<String> response = postStream(token, "Ci sono libri in catalogo?");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type").orElse(""))
                .startsWith("text/event-stream");
        List<Map.Entry<String, JsonNode>> events = parseSse(response.body());
        // l'azione precede i token della risposta finale (il tool gira prima della
        // chiamata LLM che produce la risposta)
        assertThat(events.stream().map(Map.Entry::getKey).toList())
                .containsExactly("action", "token", "token", "done");
        assertThat(events.get(0).getValue().path("tool").asText()).isEqualTo("list_books");
        assertThat(events.get(1).getValue().path("text").asText()).isEqualTo("Ho eseguito");
        assertThat(events.get(2).getValue().path("text").asText()).isEqualTo(" la ricerca: 0 libri.");
        JsonNode done = events.get(3).getValue();
        assertThat(done.path("conversationId").asText()).isNotBlank();
        assertThat(done.path("actions").get(0).asText()).isEqualTo("list_books");
        assertThat(llmRequests.get()).isEqualTo(2);
    }

    // ST1 (TST1.3): errore del provider (HTTP 500) → evento error con status 502
    @Test
    void streamProviderErrore_emetteEventoError502() throws Exception {
        String token = login();
        configureLlm(token);
        llmReturnsError = true;

        HttpResponse<String> response = postStream(token, "Ciao");

        assertThat(response.statusCode()).isEqualTo(200);
        List<Map.Entry<String, JsonNode>> events = parseSse(response.body());
        assertThat(events).hasSize(1);
        assertThat(events.get(0).getKey()).isEqualTo("error");
        assertThat(events.get(0).getValue().path("status").asInt()).isEqualTo(502);
        assertThat(events.get(0).getValue().path("message").asText()).contains("500");
    }

    // ST1 (TST1.3): provider inaccessibile → evento error con status 504
    @Test
    void streamTimeout_emetteEventoError504() throws Exception {
        String token = login();
        // provider configurato ma inaccessibile (connessione rifiutata → 504)
        String body = "{\"loanDays\":14,\"llmBaseUrl\":\"http://localhost:1/v1\","
                + "\"llmApiKey\":\"sk-test\",\"llmModel\":\"test-model\"}";
        ResponseEntity<String> response = restTemplate.exchange("/api/admin/advanced",
                HttpMethod.PUT, new HttpEntity<>(body, jsonHeaders(token)), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);

        HttpResponse<String> stream = postStream(token, "Ciao");

        assertThat(stream.statusCode()).isEqualTo(200);
        List<Map.Entry<String, JsonNode>> events = parseSse(stream.body());
        assertThat(events).hasSize(1);
        assertThat(events.get(0).getKey()).isEqualTo("error");
        assertThat(events.get(0).getValue().path("status").asInt()).isEqualTo(504);
    }

    private String login() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<String> response = restTemplate.exchange("/api/auth/login",
                HttpMethod.POST, new HttpEntity<>("{\"username\":\"admin\",\"password\":\"admin\"}", headers),
                String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        try {
            return MAPPER.readTree(response.getBody()).path("token").asText();
        } catch (IOException e) {
            throw new IllegalStateException("Login response non valida", e);
        }
    }

    private void configureLlm(String token) {
        String body = "{\"loanDays\":14,\"llmBaseUrl\":\"" + llmBaseUrl + "\","
                + "\"llmApiKey\":\"sk-test\",\"llmModel\":\"test-model\"}";
        ResponseEntity<String> response = restTemplate.exchange("/api/admin/advanced",
                HttpMethod.PUT, new HttpEntity<>(body, jsonHeaders(token)), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private HttpHeaders jsonHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(token);
        return headers;
    }

    /** POST a /api/assistant/chat/stream; restituisce la risposta grezza (SSE o JSON). */
    private HttpResponse<String> postStream(String token, String message) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + "/api/assistant/chat/stream"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"message\":\"" + message + "\"}", StandardCharsets.UTF_8));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return HttpClient.newHttpClient().send(builder.build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    /** Parsa gli eventi SSE: lista di (nome evento, payload JSON). */
    private List<Map.Entry<String, JsonNode>> parseSse(String body) throws IOException {
        List<Map.Entry<String, JsonNode>> events = new ArrayList<>();
        String name = null;
        for (String line : body.split("\n")) {
            if (line.startsWith("event:")) {
                name = line.substring("event:".length()).trim();
            } else if (line.startsWith("data:")) {
                if (name != null) {
                    events.add(Map.entry(name, parse(line.substring("data:".length()).trim())));
                    name = null;
                }
            }
        }
        return events;
    }

    private JsonNode parse(String body) {
        try {
            return MAPPER.readTree(body);
        } catch (IOException e) {
            throw new IllegalStateException("Response non valida", e);
        }
    }
}
