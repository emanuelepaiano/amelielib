package com.emanuelepaiano.amelielib.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * AG1 (TAG1.1): integration tests for the MCP endpoint ({@code POST /mcp}).
 * The agent module is enabled ({@code amelilib.agent.enabled=true}) and the
 * auth filter is active ({@code app.auth.enabled=true}): no token → 401,
 * valid token → MCP handshake and tool calls over Streamable HTTP.
 * Real server (RANDOM_PORT) because the MCP endpoint is a servlet outside
 * the DispatcherServlet (MockMvc cannot reach it).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {"app.auth.enabled=true", "amelilib.agent.enabled=true"})
class McpApiIntegrationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private TestRestTemplate restTemplate;

    @LocalServerPort
    private int port;

    @Test
    void mcpSenzaToken_401() throws Exception {
        // java.net.http.HttpClient: the JDK HttpURLConnection (used by
        // TestRestTemplate) throws HttpRetryException on a 401 when the body
        // is sent in streaming mode, so the 401 case uses the modern client
        String body = rpcBody(1, "initialize", initializeParams());
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + "/mcp"))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> response = HttpClient.newHttpClient().send(request,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        assertThat(response.statusCode()).isEqualTo(401);
        JsonNode json = MAPPER.readTree(response.body());
        assertThat(json.path("status").asInt()).isEqualTo(401);
        assertThat(json.path("error").asText()).isEqualTo("Unauthorized");
    }

    @Test
    void initialize_restituisceServerInfo() {
        String token = login();
        McpSession session = initialize(token);
        assertThat(session.sessionId()).isNotBlank();
        assertThat(session.initializeResult().path("serverInfo").path("name").asText()).isEqualTo("amelilib");
        assertThat(session.initializeResult().path("serverInfo").path("version").asText()).isEqualTo("2.2.0");
    }

    @Test
    void toolsList_contieneGliStrumenti() {
        String token = login();
        McpSession session = initialize(token);
        JsonNode body = read(post("/mcp", token, session.sessionId(),
                rpcBody(2, "tools/list", "{}")).getBody());
        List<String> names = new ArrayList<>();
        body.path("result").path("tools").forEach(t -> names.add(t.path("name").asText()));
        assertThat(names).containsExactlyInAnyOrder(
                "list_books", "get_book", "create_book", "update_book", "delete_book",
                "list_members", "get_member", "create_member", "update_member", "delete_member",
                "list_loans", "get_loan", "checkout_book", "return_loan", "extend_loan");
    }

    @Test
    void toolsCallListBooks_restituiscePaginaJson() {
        String token = login();
        McpSession session = initialize(token);
        JsonNode body = read(post("/mcp", token, session.sessionId(),
                rpcBody(3, "tools/call", "{\"name\":\"list_books\",\"arguments\":{}}")).getBody());
        JsonNode result = body.path("result");
        assertThat(result.path("isError").asBoolean(false)).isFalse();
        JsonNode page = json(result.path("content").get(0).path("text").asText());
        assertThat(page.path("totalElements").asInt()).isZero();
        assertThat(page.path("content").isArray()).isTrue();
    }

    @Test
    void toolsCallCheckout_creaPrestito() {
        String token = login();
        McpSession session = initialize(token);
        Long bookId = createBook(token, "Il nome della rosa", "Umberto Eco");
        Long memberId = createMember(token, "Amelia", "Rossi");
        JsonNode body = read(post("/mcp", token, session.sessionId(),
                rpcBody(3, "tools/call",
                        "{\"name\":\"checkout_book\",\"arguments\":{\"bookId\":" + bookId
                                + ",\"memberId\":" + memberId + "}}")).getBody());
        JsonNode result = body.path("result");
        assertThat(result.path("isError").asBoolean(false)).isFalse();
        JsonNode loan = json(result.path("content").get(0).path("text").asText());
        assertThat(loan.path("id").asLong()).isPositive();
        assertThat(loan.path("status").asText()).isEqualTo("PENDING");
        assertThat(loan.path("bookTitle").asText()).isEqualTo("Il nome della rosa");
        assertThat(loan.path("memberName").asText()).isEqualTo("Amelia Rossi");
    }

    @Test
    void toolsCallConIdInesistente_erroreConMessaggio() {
        String token = login();
        McpSession session = initialize(token);
        JsonNode body = read(post("/mcp", token, session.sessionId(),
                rpcBody(3, "tools/call", "{\"name\":\"get_book\",\"arguments\":{\"id\":999}}")).getBody());
        JsonNode result = body.path("result");
        assertThat(result.path("isError").asBoolean(false)).isTrue();
        assertThat(result.path("content").get(0).path("text").asText())
                .contains("Libro non trovato con ID 999");
    }

    // ---- MCP helpers -----------------------------------------------------------

    private record McpSession(String sessionId, JsonNode initializeResult) {}

    private McpSession initialize(String token) {
        ResponseEntity<String> response = post("/mcp", token, null,
                rpcBody(1, "initialize", initializeParams()));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = read(response.getBody());
        JsonNode result = body.path("result");
        assertThat(result.path("serverInfo").path("name").asText()).isEqualTo("amelilib");
        String sessionId = response.getHeaders().getFirst("Mcp-Session-Id");
        assertThat(sessionId).isNotBlank();
        // notifications/initialized: no response body expected (202)
        ResponseEntity<String> ack = post("/mcp", token, sessionId,
                "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}");
        assertThat(ack.getStatusCode()).isIn(HttpStatus.OK, HttpStatus.ACCEPTED);
        return new McpSession(sessionId, result);
    }

    private static String initializeParams() {
        return "{\"protocolVersion\":\"2025-06-18\",\"capabilities\":{},"
                + "\"clientInfo\":{\"name\":\"amelilib-test\",\"version\":\"1.0.0\"}}";
    }

    private static String rpcBody(int id, String method, String params) {
        return "{\"jsonrpc\":\"2.0\",\"id\":" + id + ",\"method\":\"" + method + "\",\"params\":" + params + "}";
    }

    private ResponseEntity<String> post(String path, String token, String sessionId, String body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setAccept(List.of(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM));
        if (token != null) {
            headers.setBearerAuth(token);
        }
        if (sessionId != null) {
            headers.set("Mcp-Session-Id", sessionId);
        }
        // Explicit Content-Length: without it the JDK HttpURLConnection sends the
        // body in streaming mode and throws HttpRetryException on the 401 response
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        headers.setContentLength(bytes.length);
        return restTemplate.postForEntity(path, new HttpEntity<>(bytes, headers), String.class);
    }

    /** Parses the response body: plain JSON or an SSE stream (last {@code data:} line). */
    private JsonNode read(String body) {
        if (body == null || body.isBlank()) {
            return MAPPER.createObjectNode();
        }
        String trimmed = body.trim();
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            return json(trimmed);
        }
        String data = null;
        for (String line : body.split("\\R")) {
            if (line.startsWith("data:")) {
                data = line.substring(5).trim();
            }
        }
        return data == null ? MAPPER.createObjectNode() : json(data);
    }

    private JsonNode json(String text) {
        try {
            return MAPPER.readTree(text);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("JSON non valido: " + text, e);
        }
    }

    // ---- REST helpers (auth + setup) --------------------------------------------

    private String login() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<String> response = restTemplate.postForEntity("/api/auth/login",
                new HttpEntity<>("{\"username\":\"admin\",\"password\":\"admin\"}", headers), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return json(response.getBody()).path("token").asText();
    }

    private Long createBook(String token, String title, String author) {
        HttpHeaders headers = jsonHeaders(token);
        ResponseEntity<String> response = restTemplate.postForEntity("/api/books",
                new HttpEntity<>("{\"title\":\"" + title + "\",\"author\":\"" + author + "\"}", headers),
                String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return json(response.getBody()).path("id").asLong();
    }

    private Long createMember(String token, String firstName, String lastName) {
        HttpHeaders headers = jsonHeaders(token);
        String body = "{\"firstName\":\"" + firstName + "\",\"lastName\":\"" + lastName
                + "\",\"email\":\"" + firstName.toLowerCase() + "." + lastName.toLowerCase() + "@test.it\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/members",
                new HttpEntity<>(body, headers), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return json(response.getBody()).path("id").asLong();
    }

    private static HttpHeaders jsonHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(token);
        return headers;
    }
}
