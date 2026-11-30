package com.emanuelepaiano.amelielib.cli;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * AG4 TAG4.1: HTTP client against a mocked REST API (JDK {@link HttpServer}).
 */
class ApiClientTest {

    private HttpServer server;
    private int port;

    private volatile String lastAuth;
    private volatile String lastPath;
    private volatile String lastBody;
    private volatile int status = 200;
    private volatile String responseBody = "{\"id\":1}";

    @BeforeEach
    void start() throws java.io.IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        port = server.getAddress().getPort();
        server.createContext("/", exchange -> {
            lastAuth = exchange.getRequestHeaders().getFirst("Authorization");
            lastPath = exchange.getRequestURI().toString();
            lastBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void getSendsBearerTokenAndQuery() {
        var client = new ApiClient("http://127.0.0.1:" + port, "tok-123");
        var node = client.get("/api/books", Map.of("title", "Dune", "page", "0"));
        assertThat(lastAuth).isEqualTo("Bearer tok-123");
        assertThat(lastPath).startsWith("/api/books?");
        assertThat(lastPath).contains("title=Dune");
        assertThat(lastPath).contains("page=0");
        assertThat(node.get("id").asInt()).isEqualTo(1);
    }

    @Test
    void postSendsJsonBodyWithoutTokenWhenAbsent() {
        var client = new ApiClient("http://127.0.0.1:" + port, null);
        client.post("/api/books", Map.of("title", "Dune", "author", "Herbert"));
        assertThat(lastBody).contains("\"title\":\"Dune\"");
        assertThat(lastBody).contains("\"author\":\"Herbert\"");
        assertThat(lastAuth).isNull();
    }

    @Test
    void putSendsJsonBody() {
        var client = new ApiClient("http://127.0.0.1:" + port, "tok");
        client.put("/api/books/1", Map.of("genre", "Fantasy"));
        assertThat(lastPath).isEqualTo("/api/books/1");
        assertThat(lastBody).contains("\"genre\":\"Fantasy\"");
    }

    @Test
    void deleteSendsNoBody() {
        var client = new ApiClient("http://127.0.0.1:" + port, "tok");
        client.delete("/api/books/1");
        assertThat(lastPath).isEqualTo("/api/books/1");
        assertThat(lastBody).isEmpty();
    }

    @Test
    void errorResponseSurfacesServerMessage() {
        status = 400;
        responseBody = "{\"timestamp\":\"2026-11-29T22:00:00\",\"status\":400,"
                + "\"error\":\"Bad Request\",\"message\":\"Il libro ha prestiti associati\"}";
        var client = new ApiClient("http://127.0.0.1:" + port, "tok");
        assertThatThrownBy(() -> client.delete("/api/books/1"))
                .isInstanceOf(CliException.class)
                .hasMessageContaining("HTTP 400")
                .hasMessageContaining("Il libro ha prestiti associati");
    }

    @Test
    void errorWithoutMessageFieldFallsBack() {
        status = 404;
        responseBody = "not json";
        var client = new ApiClient("http://127.0.0.1:" + port, "tok");
        assertThatThrownBy(() -> client.get("/api/books/999", null))
                .isInstanceOf(CliException.class)
                .hasMessageContaining("HTTP 404");
    }

    @Test
    void trailingSlashIsNormalized() {
        var client = new ApiClient("http://127.0.0.1:" + port + "/", "tok");
        client.get("/api/books", null);
        assertThat(lastPath).isEqualTo("/api/books");
    }

    @Test
    void emptyResponseYieldsEmptyObject() {
        status = 204;
        responseBody = "";
        var client = new ApiClient("http://127.0.0.1:" + port, "tok");
        client.delete("/api/books/1");
        var node = client.get("/api/books", null);
        assertThat(node.isObject()).isTrue();
    }
}
