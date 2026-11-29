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
 * AG1 (TAG1.1): with the agent module disabled (default
 * {@code amelilib.agent.enabled=false}) the MCP endpoint answers 404 even
 * with a valid token — the MCP servlet is never reached.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = "app.auth.enabled=true")
class McpDisabledApiIntegrationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private TestRestTemplate restTemplate;

    // AG2 (TAG2.1): the file toggle has priority over the property — remove
    // any leftover file so the property=false (default) wins.
    @BeforeAll
    static void cleanAdvancedFile() throws Exception {
        Files.deleteIfExists(Path.of("target/test/amelilib-advanced.json"));
    }

    @AfterAll
    static void cleanAdvancedFileAfter() throws Exception {
        Files.deleteIfExists(Path.of("target/test/amelilib-advanced.json"));
    }

    @Test
    void mcpDisabilitato_404() {
        String token = login();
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
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        JsonNode error;
        try {
            error = MAPPER.readTree(response.getBody());
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("JSON non valido: " + response.getBody(), e);
        }
        assertThat(error.path("status").asInt()).isEqualTo(404);
        assertThat(error.path("error").asText()).isEqualTo("Not Found");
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
