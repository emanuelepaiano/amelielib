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
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * AG2 (TAG2.1): runtime toggle of the agent module via
 * {@code PUT /api/admin/advanced} ({@code agentEnabled}) — no restart.
 * Default off (property {@code amelilib.agent.enabled=false}, no file):
 * {@code POST /mcp} → 404. Toggle on → MCP handshake 200. Toggle off → 404.
 * Real server (RANDOM_PORT) because the MCP endpoint is a servlet outside
 * the DispatcherServlet (MockMvc cannot reach it).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = "app.auth.enabled=true")
class McpToggleApiIntegrationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private TestRestTemplate restTemplate;

    @BeforeAll
    static void cleanAdvancedFile() throws Exception {
        Files.deleteIfExists(Path.of("target/test/amelilib-advanced.json"));
    }

    @AfterAll
    static void cleanAdvancedFileAfter() throws Exception {
        Files.deleteIfExists(Path.of("target/test/amelilib-advanced.json"));
    }

    @Test
    void toggleAgent_abilitaEDisabilitaMcpARuntime() throws Exception {
        String token = login();

        // Default: agent off (no file, property false) → 404
        assertThat(mcpPost(token, 1)).isEqualTo(404);

        // Toggle on → 200 (MCP handshake)
        JsonNode saved = putAdvanced(token, "{\"loanDays\":14,\"agentEnabled\":true}");
        assertThat(saved.get("agentEnabled").asBoolean()).isTrue();
        assertThat(mcpPost(token, 2)).isEqualTo(200);

        // Toggle off → 404 again (no restart)
        saved = putAdvanced(token, "{\"loanDays\":14,\"agentEnabled\":false}");
        assertThat(saved.get("agentEnabled").asBoolean()).isFalse();
        assertThat(mcpPost(token, 3)).isEqualTo(404);
    }

    private int mcpPost(String token, int id) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setAccept(List.of(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM));
        headers.setBearerAuth(token);
        String body = "{\"jsonrpc\":\"2.0\",\"id\":" + id + ",\"method\":\"initialize\",\"params\":{"
                + "\"protocolVersion\":\"2025-06-18\",\"capabilities\":{},"
                + "\"clientInfo\":{\"name\":\"amelilib-test\",\"version\":\"1.0.0\"}}}";
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        headers.setContentLength(bytes.length);
        ResponseEntity<String> response = restTemplate.postForEntity("/mcp",
                new HttpEntity<>(bytes, headers), String.class);
        return response.getStatusCode().value();
    }

    private JsonNode putAdvanced(String token, String body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(token);
        ResponseEntity<String> response = restTemplate.exchange("/api/admin/advanced",
                HttpMethod.PUT, new HttpEntity<>(body, headers), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        try {
            return MAPPER.readTree(response.getBody());
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("JSON non valido: " + response.getBody(), e);
        }
    }

    private String login() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<String> response = restTemplate.postForEntity("/api/auth/login",
                new HttpEntity<>("{\"username\":\"admin\",\"password\":\"admin\"}", headers), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        try {
            return MAPPER.readTree(response.getBody()).path("token").asText();
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("JSON non valido: " + response.getBody(), e);
        }
    }
}
