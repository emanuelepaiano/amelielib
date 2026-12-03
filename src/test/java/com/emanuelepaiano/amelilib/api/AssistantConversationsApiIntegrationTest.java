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

import static org.assertj.core.api.Assertions.assertThat;

/**
 * AG6 (TAG6.2): integration test degli endpoint delle conversazioni
 * dell'assistente ({@code /api/assistant/conversations}): 401 senza token,
 * creazione (201, titolo opzionale), elenco solo delle proprie conversazioni,
 * dettaglio con i messaggi, eliminazione (204), 404 per conversazioni altrui
 * (dettaglio/eliminazione/chat) e persistenza della conversazione creata
 * dal primo messaggio di {@code POST /api/assistant/chat} (server HTTP mock
 * OpenAI-compatibile, JDK {@code HttpServer}).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {"app.auth.enabled=true"})
class AssistantConversationsApiIntegrationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Path ADVANCED_FILE = Path.of("target/test/amelilib-advanced.json");

    private static HttpServer llmServer;
    private static String llmBaseUrl;

    @Autowired
    private TestRestTemplate restTemplate;

    @LocalServerPort
    private int port;

    @BeforeAll
    static void startMockLlm() throws IOException {
        llmServer = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        llmServer.createContext("/v1/chat/completions", exchange -> {
            exchange.getRequestBody().readAllBytes();
            String body = "{\"choices\":[{\"message\":{\"content\":\"Risposta dell'assistente.\"}}]}";
            byte[] out = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, out.length);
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
    }

    private HttpHeaders jsonHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return headers;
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

    private String adminToken() {
        return login("admin", "admin");
    }

    /** Crea un secondo utente (username univoco) e restituisce il suo token. */
    private String secondUserToken() {
        String username = "conv-user-" + System.nanoTime();
        String body = "{\"username\":\"" + username + "\",\"password\":\"password123\",\"role\":\"OPERATOR\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/admin/users",
                new HttpEntity<>(body, jsonHeaders(adminToken())), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return login(username, "password123");
    }

    private void configureLlm(String token) {
        String body = "{\"loanDays\":14,\"llmBaseUrl\":\"" + llmBaseUrl
                + "\",\"llmApiKey\":\"sk-test\",\"llmModel\":\"test-model\"}";
        ResponseEntity<String> response = restTemplate.exchange("/api/admin/advanced",
                HttpMethod.PUT, new HttpEntity<>(body, jsonHeaders(token)), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private String createConversation(String token, String title) {
        String body = title == null ? "{}" : "{\"title\":\"" + title + "\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/assistant/conversations",
                new HttpEntity<>(body, jsonHeaders(token)), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        try {
            return MAPPER.readTree(response.getBody()).path("id").asText();
        } catch (IOException e) {
            throw new IllegalStateException("Response non valida", e);
        }
    }

    private List<String> conversationIds(String token) {
        ResponseEntity<String> response = restTemplate.exchange("/api/assistant/conversations",
                HttpMethod.GET, new HttpEntity<>(jsonHeaders(token)), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        try {
            JsonNode json = MAPPER.readTree(response.getBody());
            List<String> ids = new ArrayList<>();
            json.path("content").forEach(node -> ids.add(node.path("id").asText()));
            return ids;
        } catch (IOException e) {
            throw new IllegalStateException("Response non valida", e);
        }
    }

    private JsonNode parse(String body) {
        try {
            return MAPPER.readTree(body);
        } catch (IOException e) {
            throw new IllegalStateException("Response non valida", e);
        }
    }

    // TAG6.2: senza token → 401
    @Test
    void conversationsSenzaToken_401() throws Exception {
        // java.net.http.HttpClient: the JDK HttpURLConnection (used by
        // TestRestTemplate) throws HttpRetryException on a 401, so the 401
        // case uses the modern client
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + "/api/assistant/conversations"))
                .GET()
                .build();
        HttpResponse<String> response = HttpClient.newHttpClient().send(request,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        assertThat(response.statusCode()).isEqualTo(401);
        JsonNode json = MAPPER.readTree(response.body());
        assertThat(json.path("status").asInt()).isEqualTo(401);
    }

    // TAG6.2: crea una conversazione con titolo → 201
    @Test
    void creaConversazione_201() {
        String token = adminToken();
        String body = "{\"title\":\"La mia chat\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/assistant/conversations",
                new HttpEntity<>(body, jsonHeaders(token)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode json = parse(response.getBody());
        assertThat(json.path("id").asText()).isNotBlank();
        assertThat(json.path("title").asText()).isEqualTo("La mia chat");
        assertThat(json.path("createdAt").asText()).isNotBlank();
    }

    // TAG6.2: body assente → 201 con titolo null (impostato dal primo messaggio)
    @Test
    void creaConversazioneTitoloAssente_201() {
        String token = adminToken();
        ResponseEntity<String> response = restTemplate.postForEntity("/api/assistant/conversations",
                new HttpEntity<>("{}", jsonHeaders(token)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode json = parse(response.getBody());
        assertThat(json.path("id").asText()).isNotBlank();
        assertThat(json.path("title").isNull()).isTrue();
    }

    // TAG6.2: elenco — solo le conversazioni del chiamante
    @Test
    void elencoConversazioni_soloLeProprie() {
        String admin = adminToken();
        String other = secondUserToken();
        String own1 = createConversation(admin, "Propria 1");
        String own2 = createConversation(admin, "Propria 2");
        String foreign = createConversation(other, "Altrui");

        List<String> ids = conversationIds(admin);

        assertThat(ids).contains(own1, own2);
        assertThat(ids).doesNotContain(foreign);
    }

    // TAG6.2: dettaglio — i messaggi della conversazione
    @Test
    void dettaglioConversazione_conMessaggi() {
        String token = adminToken();
        configureLlm(token);
        String body = "{\"message\":\"Ciao assistente\"}";
        ResponseEntity<String> chat = restTemplate.postForEntity("/api/assistant/chat",
                new HttpEntity<>(body, jsonHeaders(token)), String.class);
        assertThat(chat.getStatusCode()).isEqualTo(HttpStatus.OK);
        String conversationId = parse(chat.getBody()).path("conversationId").asText();

        ResponseEntity<String> response = restTemplate.exchange(
                "/api/assistant/conversations/" + conversationId, HttpMethod.GET,
                new HttpEntity<>(jsonHeaders(token)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode json = parse(response.getBody());
        assertThat(json.path("id").asText()).isEqualTo(conversationId);
        assertThat(json.path("title").asText()).isEqualTo("Ciao assistente");
        JsonNode messages = json.path("messages");
        assertThat(messages.size()).isEqualTo(2);
        assertThat(messages.get(0).path("role").asText()).isEqualTo("user");
        assertThat(messages.get(0).path("content").asText()).isEqualTo("Ciao assistente");
        assertThat(messages.get(1).path("role").asText()).isEqualTo("assistant");
        assertThat(messages.get(1).path("content").asText()).isEqualTo("Risposta dell'assistente.");
    }

    // TAG6.2: elimina → 204 e la conversazione scompare dall'elenco
    @Test
    void eliminaConversazione_204() {
        String token = adminToken();
        String id = createConversation(token, "Da eliminare");

        ResponseEntity<Void> response = restTemplate.exchange(
                "/api/assistant/conversations/" + id, HttpMethod.DELETE,
                new HttpEntity<>(jsonHeaders(token)), Void.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(conversationIds(token)).doesNotContain(id);
    }

    // TAG6.2: conversazione altrui → 404 (dettaglio ed eliminazione)
    @Test
    void conversazioneAltrui_404() {
        String admin = adminToken();
        String other = secondUserToken();
        String foreign = createConversation(other, "Altrui");

        ResponseEntity<String> detail = restTemplate.exchange(
                "/api/assistant/conversations/" + foreign, HttpMethod.GET,
                new HttpEntity<>(jsonHeaders(admin)), String.class);
        assertThat(detail.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        ResponseEntity<Void> delete = restTemplate.exchange(
                "/api/assistant/conversations/" + foreign, HttpMethod.DELETE,
                new HttpEntity<>(jsonHeaders(admin)), Void.class);
        assertThat(delete.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    // TAG6.2: chat con una conversazione altrui → 404
    @Test
    void chatConversazioneAltrui_404() {
        String admin = adminToken();
        String other = secondUserToken();
        String foreign = createConversation(other, "Altrui");
        configureLlm(admin);

        String body = "{\"message\":\"Ciao\",\"conversationId\":\"" + foreign + "\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/assistant/chat",
                new HttpEntity<>(body, jsonHeaders(admin)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    // TAG6.1/TAG6.2: chat senza conversationId → conversazione persistita,
    // visibile nell'elenco con il titolo dal primo messaggio
    @Test
    void chatCreaConversazionePersistita() {
        String token = adminToken();
        configureLlm(token);

        String body = "{\"message\":\"Quanti libri in catalogo?\"}";
        ResponseEntity<String> chat = restTemplate.postForEntity("/api/assistant/chat",
                new HttpEntity<>(body, jsonHeaders(token)), String.class);
        assertThat(chat.getStatusCode()).isEqualTo(HttpStatus.OK);
        String conversationId = parse(chat.getBody()).path("conversationId").asText();
        assertThat(conversationId).isNotBlank();

        assertThat(conversationIds(token)).contains(conversationId);
        JsonNode detail = parse(restTemplate.exchange(
                "/api/assistant/conversations/" + conversationId, HttpMethod.GET,
                new HttpEntity<>(jsonHeaders(token)), String.class).getBody());
        assertThat(detail.path("title").asText()).isEqualTo("Quanti libri in catalogo?");
    }
}
