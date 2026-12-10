package com.emanuelepaiano.amelielib.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * AG1 (TAG1.1–TAG1.2): integration tests for the MCP endpoint
 * ({@code POST /mcp}).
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

    // AG2 (TAG2.1): the file toggle (data/amelilib-advanced.json) has priority
    // over the property — remove any leftover file so the property=true wins.
    @BeforeAll
    static void cleanAdvancedFile() throws Exception {
        Files.deleteIfExists(Path.of("target/test/amelilib-advanced.json"));
    }

    @AfterAll
    static void cleanAdvancedFileAfter() throws Exception {
        Files.deleteIfExists(Path.of("target/test/amelilib-advanced.json"));
    }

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
        // TAG1.2: server info from the brand settings (AM13) + app version
        assertThat(session.initializeResult().path("serverInfo").path("name").asText()).isEqualTo("Amelielib");
        assertThat(session.initializeResult().path("serverInfo").path("version").asText()).isEqualTo("2.1.0");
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
                "list_loans", "get_loan", "checkout_book", "return_loan", "extend_loan",
                "list_locations", "get_location", "create_location", "update_location", "delete_location",
                "list_tags", "get_tag", "create_tag", "update_tag", "delete_tag");
    }

    @Test
    void toolsCallListBooks_restituiscePaginaJson() {
        String token = login();
        McpSession session = initialize(token);
        // B-32: the in-memory H2 database is shared across test classes
        // (DB_CLOSE_DELAY=-1), so the assertion must not depend on a globally
        // empty books table: filter on a unique title created here.
        createBook(token, "Mcp Pagina Unica", "Autore Test");
        JsonNode body = read(post("/mcp", token, session.sessionId(),
                rpcBody(3, "tools/call",
                        "{\"name\":\"list_books\",\"arguments\":{\"title\":\"Mcp Pagina Unica\"}}")).getBody());
        JsonNode result = body.path("result");
        assertThat(result.path("isError").asBoolean(false)).isFalse();
        JsonNode page = json(result.path("content").get(0).path("text").asText());
        assertThat(page.path("totalElements").asInt()).isEqualTo(1);
        assertThat(page.path("content").get(0).path("title").asText()).isEqualTo("Mcp Pagina Unica");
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

    @Test
    void toolsCallLocations_crudCompleto() {
        String token = login();
        McpSession session = initialize(token);
        // create
        JsonNode created = toolCall(session, token, "create_location",
                "{\"name\":\"Scaffale 9\",\"corridor\":\"Corridoio Z\"}");
        assertThat(created.path("isError").asBoolean(false)).isFalse();
        JsonNode location = json(created.path("content").get(0).path("text").asText());
        long id = location.path("id").asLong();
        assertThat(id).isPositive();
        assertThat(location.path("name").asText()).isEqualTo("Scaffale 9");
        assertThat(location.path("corridor").asText()).isEqualTo("Corridoio Z");
        assertThat(location.path("display").asText()).isEqualTo("Corridoio Z · Scaffale 9");
        // get
        JsonNode fetched = json(toolCall(session, token, "get_location", "{\"id\":" + id + "}")
                .path("content").get(0).path("text").asText());
        assertThat(fetched.path("id").asLong()).isEqualTo(id);
        // update (absent corridor removes it)
        JsonNode updated = json(toolCall(session, token, "update_location",
                "{\"id\":" + id + ",\"name\":\"Scaffale 10\"}")
                .path("content").get(0).path("text").asText());
        assertThat(updated.path("name").asText()).isEqualTo("Scaffale 10");
        assertThat(updated.path("corridor").isNull()).isTrue();
        // list with filter
        JsonNode page = json(toolCall(session, token, "list_locations", "{\"q\":\"Scaffale 10\"}")
                .path("content").get(0).path("text").asText());
        assertThat(page.path("totalElements").asInt()).isEqualTo(1);
        assertThat(page.path("content").get(0).path("id").asLong()).isEqualTo(id);
        // delete
        JsonNode deleted = toolCall(session, token, "delete_location", "{\"id\":" + id + "}");
        assertThat(deleted.path("isError").asBoolean(false)).isFalse();
        assertThat(json(deleted.path("content").get(0).path("text").asText()).path("deleted").asBoolean()).isTrue();
        // delete guard: a book placed there blocks the deletion
        JsonNode guarded = toolCall(session, token, "create_location",
                "{\"name\":\"Scaffale 11\",\"corridor\":\"Corridoio W\"}");
        long guardedId = json(guarded.path("content").get(0).path("text").asText()).path("id").asLong();
        JsonNode book = toolCall(session, token, "create_book",
                "{\"title\":\"Libro posizionato\",\"author\":\"Autore Test\",\"locationId\":" + guardedId + "}");
        assertThat(book.path("isError").asBoolean(false)).isFalse();
        JsonNode blocked = toolCall(session, token, "delete_location", "{\"id\":" + guardedId + "}");
        assertThat(blocked.path("isError").asBoolean(false)).isTrue();
        assertThat(blocked.path("content").get(0).path("text").asText())
                .contains("ci sono libri posizionati");
    }

    @Test
    void toolsCallTags_crudCompleto() {
        String token = login();
        McpSession session = initialize(token);
        // create (name normalized to lowercase)
        JsonNode created = toolCall(session, token, "create_tag", "{\"name\":\"Fantascienza\"}");
        assertThat(created.path("isError").asBoolean(false)).isFalse();
        JsonNode tag = json(created.path("content").get(0).path("text").asText());
        long id = tag.path("id").asLong();
        assertThat(id).isPositive();
        assertThat(tag.path("name").asText()).isEqualTo("fantascienza");
        assertThat(tag.path("bookCount").asInt()).isZero();
        // duplicate name → error
        JsonNode duplicate = toolCall(session, token, "create_tag", "{\"name\":\"FANTASCIENZA\"}");
        assertThat(duplicate.path("isError").asBoolean(false)).isTrue();
        assertThat(duplicate.path("content").get(0).path("text").asText())
                .contains("esiste già");
        // get
        JsonNode fetched = json(toolCall(session, token, "get_tag", "{\"id\":" + id + "}")
                .path("content").get(0).path("text").asText());
        assertThat(fetched.path("id").asLong()).isEqualTo(id);
        // associate the tag to a book via create_book
        JsonNode book = toolCall(session, token, "create_book",
                "{\"title\":\"Libro con tag\",\"author\":\"Autore Test\",\"tags\":[\"fantascienza\"]}");
        assertThat(book.path("isError").asBoolean(false)).isFalse();
        JsonNode bookJson = json(book.path("content").get(0).path("text").asText());
        long bookId = bookJson.path("id").asLong();
        assertThat(bookJson.path("tags").get(0).asText()).isEqualTo("fantascienza");
        // bookCount is now 1
        JsonNode after = json(toolCall(session, token, "get_tag", "{\"id\":" + id + "}")
                .path("content").get(0).path("text").asText());
        assertThat(after.path("bookCount").asInt()).isEqualTo(1);
        // list with filter
        JsonNode page = json(toolCall(session, token, "list_tags", "{\"q\":\"fantasc\"}")
                .path("content").get(0).path("text").asText());
        assertThat(page.path("totalElements").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(page.path("content").get(0).path("id").asLong()).isEqualTo(id);
        // update (rename)
        JsonNode updated = json(toolCall(session, token, "update_tag",
                "{\"id\":" + id + ",\"name\":\"Fantascienza 2\"}")
                .path("content").get(0).path("text").asText());
        assertThat(updated.path("name").asText()).isEqualTo("fantascienza 2");
        // the book keeps the renamed tag
        JsonNode renamedBook = json(toolCall(session, token, "get_book", "{\"id\":" + bookId + "}")
                .path("content").get(0).path("text").asText());
        assertThat(renamedBook.path("tags").get(0).asText()).isEqualTo("fantascienza 2");
        // delete: the association is removed from the book
        JsonNode deleted = toolCall(session, token, "delete_tag", "{\"id\":" + id + "}");
        assertThat(deleted.path("isError").asBoolean(false)).isFalse();
        assertThat(json(deleted.path("content").get(0).path("text").asText()).path("deleted").asBoolean()).isTrue();
        JsonNode afterDelete = json(toolCall(session, token, "get_book", "{\"id\":" + bookId + "}")
                .path("content").get(0).path("text").asText());
        assertThat(afterDelete.path("tags").isArray()).isTrue();
        assertThat(afterDelete.path("tags").size()).isZero();
    }

    @Test
    void toolsCallCreateBookConTagInesistente_errore() {
        String token = login();
        McpSession session = initialize(token);
        JsonNode result = toolCall(session, token, "create_book",
                "{\"title\":\"Libro tag errato\",\"author\":\"Autore Test\",\"tags\":[\"tagassente\"]}");
        assertThat(result.path("isError").asBoolean(false)).isTrue();
        assertThat(result.path("content").get(0).path("text").asText())
                .contains("tagassente");
    }

    @Test
    void toolsCallListBooksConTag_filtra() {
        String token = login();
        McpSession session = initialize(token);
        JsonNode tag = toolCall(session, token, "create_tag", "{\"name\":\"tagfiltro\"}");
        long tagId = json(tag.path("content").get(0).path("text").asText()).path("id").asLong();
        JsonNode book = toolCall(session, token, "create_book",
                "{\"title\":\"Libro filtrato\",\"author\":\"Autore Test\",\"tags\":[\"tagfiltro\"]}");
        assertThat(book.path("isError").asBoolean(false)).isFalse();
        JsonNode page = json(toolCall(session, token, "list_books", "{\"tag\":\"tagfiltro\"}")
                .path("content").get(0).path("text").asText());
        assertThat(page.path("totalElements").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(page.path("content").get(0).path("title").asText()).isEqualTo("Libro filtrato");
        // cleanup: delete the tag (removes the association)
        JsonNode deleted = toolCall(session, token, "delete_tag", "{\"id\":" + tagId + "}");
        assertThat(deleted.path("isError").asBoolean(false)).isFalse();
    }

    @Test
    void toolsCallCheckoutReturn_cicloCompleto() {
        String token = login();
        McpSession session = initialize(token);
        Long bookId = createBook(token, "Ciclo completo", "Autore Ciclo");
        Long memberId = createMember(token, "Cicla", "Testa");
        // checkout
        JsonNode checkedOut = toolCall(session, token, "checkout_book",
                "{\"bookId\":" + bookId + ",\"memberId\":" + memberId + "}");
        assertThat(checkedOut.path("isError").asBoolean(false)).isFalse();
        JsonNode loan = json(checkedOut.path("content").get(0).path("text").asText());
        long loanId = loan.path("id").asLong();
        assertThat(loan.path("status").asText()).isEqualTo("PENDING");
        // return
        JsonNode returned = toolCall(session, token, "return_loan", "{\"loanId\":" + loanId + "}");
        assertThat(returned.path("isError").asBoolean(false)).isFalse();
        JsonNode returnedLoan = json(returned.path("content").get(0).path("text").asText());
        assertThat(returnedLoan.path("status").asText()).isEqualTo("RETURNED");
        assertThat(returnedLoan.path("returnDate").asText()).isNotBlank();
        // the book is available again
        JsonNode book = json(toolCall(session, token, "get_book", "{\"id\":" + bookId + "}")
                .path("content").get(0).path("text").asText());
        assertThat(book.path("status").asText()).isEqualTo("AVAILABLE");
    }

    @Test
    void resourcesList_eRead_restituisceSpecOpenApi() {
        String token = login();
        McpSession session = initialize(token);
        // resources/list
        JsonNode list = read(post("/mcp", token, session.sessionId(),
                rpcBody(2, "resources/list", "{}")).getBody());
        List<String> uris = new ArrayList<>();
        list.path("result").path("resources").forEach(r -> uris.add(r.path("uri").asText()));
        assertThat(uris).contains("openapi://amelilib/v3/api-docs");
        // resources/read
        JsonNode read = read(post("/mcp", token, session.sessionId(),
                rpcBody(3, "resources/read", "{\"uri\":\"openapi://amelilib/v3/api-docs\"}")).getBody());
        JsonNode contents = read.path("result").path("contents");
        assertThat(contents.size()).isEqualTo(1);
        assertThat(contents.get(0).path("mimeType").asText()).isEqualTo("application/json");
        JsonNode spec = json(contents.get(0).path("text").asText());
        assertThat(spec.path("openapi").asText()).startsWith("3.");
        assertThat(spec.path("paths").has("/api/books")).isTrue();
        assertThat(spec.path("paths").has("/api/locations")).isTrue();
    }

    /** Performs a tools/call and returns the JSON-RPC {@code result} node. */
    private JsonNode toolCall(McpSession session, String token, String name, String arguments) {
        JsonNode body = read(post("/mcp", token, session.sessionId(),
                rpcBody(3, "tools/call", "{\"name\":\"" + name + "\",\"arguments\":" + arguments + "}")).getBody());
        return body.path("result");
    }

    // ---- MCP helpers -----------------------------------------------------------

    private record McpSession(String sessionId, JsonNode initializeResult) {}

    private McpSession initialize(String token) {
        ResponseEntity<String> response = post("/mcp", token, null,
                rpcBody(1, "initialize", initializeParams()));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = read(response.getBody());
        JsonNode result = body.path("result");
        assertThat(result.path("serverInfo").path("name").asText()).isEqualTo("Amelielib");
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
