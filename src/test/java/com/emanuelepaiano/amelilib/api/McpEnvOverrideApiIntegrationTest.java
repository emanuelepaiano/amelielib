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
 * AG2 (TAG2.1): the env variable {@code AMELIB_AGENT_ENABLED} has priority
 * over the file toggle — with {@code AMELIB_AGENT_ENABLED=false} the MCP
 * endpoint stays 404 even when {@code agentEnabled=true} is saved in
 * {@code data/amelilib-advanced.json} (the file value is still returned by
 * {@code GET /api/admin/advanced}).
 * Real server (RANDOM_PORT) because the MCP endpoint is a servlet outside
 * the DispatcherServlet (MockMvc cannot reach it).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {"app.auth.enabled=true", "AMELIB_AGENT_ENABLED=false"})
class McpEnvOverrideApiIntegrationTest {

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
    void envFalse_sovrascriveIlFileTrue() throws Exception {
        String token = login();

        // Toggle on → saved in the file (agentEnabled=true)
        putAdvanced(token, "{\"loanDays\":14,\"agentEnabled\":true}");
        JsonNode file = MAPPER.readTree(Files.readString(Path.of("target/test/amelilib-advanced.json")));
        assertThat(file.get("agentEnabled").asBoolean()).isTrue();

        // But the env variable wins: the effective state is off, so the
        // response shows false and the MCP endpoint stays 404
        JsonNode effective = getAdvanced(token);
        assertThat(effective.get("agentEnabled").asBoolean()).isFalse();
        assertThat(mcpPost(token)).isEqualTo(404);
    }

    private JsonNode getAdvanced(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        ResponseEntity<String> response = restTemplate.exchange("/api/admin/advanced",
                HttpMethod.GET, new HttpEntity<>(headers), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        try {
            return MAPPER.readTree(response.getBody());
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("JSON non valido: " + response.getBody(), e);
        }
    }

    private int mcpPost(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setAccept(List.of(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM));
        headers.setBearerAuth(token);
        String body = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{"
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
