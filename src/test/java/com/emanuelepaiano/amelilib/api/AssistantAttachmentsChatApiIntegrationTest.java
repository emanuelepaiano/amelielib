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
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * AG8 (TAG8.2): integration test del chat dell'assistente con allegati
 * contro un mock OpenAI-compatibile (JDK {@link HttpServer}): l'allegato
 * immagine arriva al provider come parte {@code image_url} (data URL),
 * l'allegato documento come testo estratto, l'allegato altrui → 404 e
 * {@code attachmentIds} senza {@code conversationId} → 400.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {"app.auth.enabled=true"})
class AssistantAttachmentsChatApiIntegrationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Path ATTACHMENTS_DIR = Path.of("target/test/attachments");

    private static HttpServer llmServer;
    private static String llmBaseUrl;
    private static volatile String lastLlmRequestBody;

    @Autowired
    private TestRestTemplate restTemplate;

    @BeforeAll
    static void startLlmServer() throws IOException {
        llmServer = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        llmServer.createContext("/v1/chat/completions", exchange -> {
            lastLlmRequestBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] out = "{\"choices\":[{\"message\":{\"content\":\"Ho analizzato l'allegato.\"}}]}"
                    .getBytes(StandardCharsets.UTF_8);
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
    static void stopLlmServer() throws IOException {
        llmServer.stop(0);
        deleteRecursively(ATTACHMENTS_DIR);
    }

    @BeforeEach
    void resetState() throws IOException {
        deleteRecursively(ATTACHMENTS_DIR);
        lastLlmRequestBody = null;
    }

    // TAG8.2: chat con allegato immagine → il provider riceve una parte image_url (data URL)
    @Test
    void chatConAllegatoImmagine_ilProviderRiceveLaDataUrl() throws Exception {
        String token = login("admin", "admin");
        configureLlm(token);
        String conversationId = createConversation(token);
        String attachmentId = uploadAttachment(token, conversationId, "foto.png",
                new byte[]{1, 2, 3}, "image/png");

        ResponseEntity<String> response = postChat(token, "Che c'è nell'immagine?",
                conversationId, attachmentId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode json = parse(response.getBody());
        assertThat(json.path("reply").asText()).isEqualTo("Ho analizzato l'allegato.");
        assertThat(json.path("conversationId").asText()).isEqualTo(conversationId);
        assertThat(lastLlmRequestBody).contains("\"image_url\"");
        assertThat(lastLlmRequestBody).contains("data:image/png;base64,");
    }

    // TAG8.2: chat con allegato documento → il provider riceve il testo estratto
    @Test
    void chatConAllegatoDocumento_ilProviderRiceveIlTestoEstratto() throws Exception {
        String token = login("admin", "admin");
        configureLlm(token);
        String conversationId = createConversation(token);
        String attachmentId = uploadAttachment(token, conversationId, "note.txt",
                "ciao mondo".getBytes(StandardCharsets.UTF_8), "text/plain");

        ResponseEntity<String> response = postChat(token, "Leggi il file",
                conversationId, attachmentId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(lastLlmRequestBody).contains("Allegato: note.txt");
        assertThat(lastLlmRequestBody).contains("ciao mondo");
    }

    // TAG8.2: allegato di un'altra conversazione → 404
    @Test
    void chatConAllegatoAltrui_restituisce404() throws Exception {
        String adminToken = login("admin", "admin");
        configureLlm(adminToken);
        String operatorToken = createAndLoginOperator(adminToken);
        String operatorConversationId = createConversation(operatorToken);
        String foreignAttachmentId = uploadAttachment(operatorToken, operatorConversationId, "segreto.txt",
                "segreto".getBytes(StandardCharsets.UTF_8), "text/plain");
        String adminConversationId = createConversation(adminToken);

        ResponseEntity<String> response = postChat(adminToken, "Leggi",
                adminConversationId, foreignAttachmentId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    // TAG8.2: attachmentIds senza conversationId → 400
    @Test
    void chatConAllegatiSenzaConversazione_restituisce400() {
        String token = login("admin", "admin");
        configureLlm(token);

        ResponseEntity<String> response = restTemplate.exchange("/api/assistant/chat",
                HttpMethod.POST,
                new HttpEntity<>("{\"message\":\"Ciao\",\"attachmentIds\":[\"att-1\"]}", jsonHeaders(token)),
                String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    // ---- helpers -------------------------------------------------------------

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

    private String createAndLoginOperator(String adminToken) {
        String username = "att-chat-user-" + System.nanoTime();
        String body = "{\"username\":\"" + username + "\",\"password\":\"password123\",\"role\":\"OPERATOR\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/admin/users",
                new HttpEntity<>(body, jsonHeaders(adminToken)), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return login(username, "password123");
    }

    private void configureLlm(String token) {
        String body = "{\"loanDays\":14,\"llmBaseUrl\":\"" + llmBaseUrl + "\",\"llmApiKey\":\"sk-test\","
                + "\"llmModel\":\"test-model\"}";
        ResponseEntity<String> response = restTemplate.exchange("/api/admin/advanced",
                HttpMethod.PUT, new HttpEntity<>(body, jsonHeaders(token)), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private String createConversation(String token) {
        ResponseEntity<String> response = restTemplate.postForEntity("/api/assistant/conversations",
                new HttpEntity<>("{}", jsonHeaders(token)), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        try {
            return MAPPER.readTree(response.getBody()).path("id").asText();
        } catch (IOException e) {
            throw new IllegalStateException("Conversation response non valida", e);
        }
    }

    private String uploadAttachment(String token, String conversationId, String filename,
                                   byte[] content, String contentType) {
        MultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
        parts.add("file", new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return filename;
            }
        });
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        headers.setBearerAuth(token);
        ResponseEntity<String> response = restTemplate.exchange(
                "/api/assistant/conversations/" + conversationId + "/attachments",
                HttpMethod.POST, new HttpEntity<>(parts, headers), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        try {
            return MAPPER.readTree(response.getBody()).path("id").asText();
        } catch (IOException e) {
            throw new IllegalStateException("Attachment response non valida", e);
        }
    }

    private ResponseEntity<String> postChat(String token, String message,
                                            String conversationId, String attachmentId) {
        String body = "{\"message\":\"" + message + "\",\"conversationId\":\"" + conversationId
                + "\",\"attachmentIds\":[\"" + attachmentId + "\"]}";
        return restTemplate.exchange("/api/assistant/chat",
                HttpMethod.POST, new HttpEntity<>(body, jsonHeaders(token)), String.class);
    }

    private HttpHeaders jsonHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return headers;
    }

    private JsonNode parse(String body) {
        try {
            return MAPPER.readTree(body);
        } catch (IOException e) {
            throw new IllegalStateException("Response non valida", e);
        }
    }

    private static void deleteRecursively(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(dir)) {
            paths.sorted((a, b) -> b.compareTo(a)).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                }
            });
        }
    }
}
