package com.emanuelepaiano.amelielib.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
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
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * AG8 (TAG8.1): integration test degli endpoint degli allegati delle
 * conversazioni dell'assistente ({@code /api/assistant/conversations/{id}/attachments}):
 * 401 senza token, upload (201 con metadati), validazione tipo/dimensione (400),
 * elenco, delete (204, riga + file), 404 per conversazione/allegato sconosciuti
 * o altrui, cascata alla {@code DELETE /api/assistant/conversations/{id}}.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {"app.auth.enabled=true"})
class AssistantAttachmentsApiIntegrationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Path ATTACHMENTS_DIR = Path.of("target/test/attachments");

    @Autowired
    private TestRestTemplate restTemplate;

    @LocalServerPort
    private int port;

    @BeforeEach
    void resetState() throws IOException {
        // Stato ermetico: il directory degli allegati di test è pulito prima di ogni test.
        deleteRecursively(ATTACHMENTS_DIR);
    }

    @AfterAll
    static void cleanup() throws IOException {
        deleteRecursively(ATTACHMENTS_DIR);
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
        String username = "att-user-" + System.nanoTime();
        String body = "{\"username\":\"" + username + "\",\"password\":\"password123\",\"role\":\"OPERATOR\"}";
        ResponseEntity<String> response = restTemplate.postForEntity("/api/admin/users",
                new HttpEntity<>(body, jsonHeaders(adminToken())), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return login(username, "password123");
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

    /** Upload multipart di un allegato; restituisce la response (2xx/4xx/404). */
    private ResponseEntity<String> upload(String token, String conversationId,
                                         String filename, byte[] content) {
        MultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
        parts.add("file", new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return filename;
            }
        });
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return restTemplate.postForEntity(
                "/api/assistant/conversations/" + conversationId + "/attachments",
                new HttpEntity<>(parts, headers), String.class);
    }

    private JsonNode parse(String body) {
        try {
            return MAPPER.readTree(body);
        } catch (IOException e) {
            throw new IllegalStateException("Response non valida", e);
        }
    }

    private JsonNode listAttachments(String token, String conversationId) {
        ResponseEntity<String> response = restTemplate.exchange(
                "/api/assistant/conversations/" + conversationId + "/attachments",
                HttpMethod.GET, new HttpEntity<>(jsonHeaders(token)), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return parse(response.getBody());
    }

    // TAG8.1: senza token → 401
    @Test
    void attachmentsSenzaToken_401() throws Exception {
        // java.net.http.HttpClient: the JDK HttpURLConnection (used by
        // TestRestTemplate) throws HttpRetryException on a 401, so the 401
        // case uses the modern client
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port
                        + "/api/assistant/conversations/conv-x/attachments"))
                .GET()
                .build();
        HttpResponse<String> response = HttpClient.newHttpClient().send(request,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        assertThat(response.statusCode()).isEqualTo(401);
        JsonNode json = MAPPER.readTree(response.body());
        assertThat(json.path("status").asInt()).isEqualTo(401);
    }

    // TAG8.1: upload di un'immagine valida → 201 con i metadati
    @Test
    void uploadImmagine_201() {
        String token = adminToken();
        String conversationId = createConversation(token, "Con chat");

        ResponseEntity<String> response = upload(token, conversationId,
                "foto.png", "png-bytes".getBytes(StandardCharsets.UTF_8));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode json = parse(response.getBody());
        assertThat(json.path("id").asText()).isNotBlank();
        assertThat(json.path("conversationId").asText()).isEqualTo(conversationId);
        assertThat(json.path("filename").asText()).isEqualTo("foto.png");
        assertThat(json.path("contentType").asText()).isEqualTo("image/png");
        assertThat(json.path("size").asLong()).isEqualTo("png-bytes".length());
        assertThat(json.path("createdAt").asText()).isNotBlank();
    }

    // TAG8.1: upload di un documento valido (txt) → 201 con contentType derivato
    @Test
    void uploadDocumentoTxt_201() {
        String token = adminToken();
        String conversationId = createConversation(token, "Con doc");

        ResponseEntity<String> response = upload(token, conversationId,
                "note.txt", "ciao".getBytes(StandardCharsets.UTF_8));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode json = parse(response.getBody());
        assertThat(json.path("contentType").asText()).isEqualTo("text/plain");
    }

    // TAG8.1: tipo non supportato (.exe) → 400
    @Test
    void uploadTipoNonSupportato_400() {
        String token = adminToken();
        String conversationId = createConversation(token, "Con exe");

        ResponseEntity<String> response = upload(token, conversationId,
                "virus.exe", "x".getBytes(StandardCharsets.UTF_8));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(parse(response.getBody()).path("message").asText()).contains("non supportato");
    }

    // TAG8.1: file oversize (> 5 MB) → 400
    @Test
    void uploadOversize_400() {
        String token = adminToken();
        String conversationId = createConversation(token, "Con grande");
        byte[] content = new byte[5 * 1024 * 1024 + 1];

        ResponseEntity<String> response = upload(token, conversationId, "grande.png", content);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(parse(response.getBody()).path("message").asText()).contains("troppo grande");
    }

    // TAG8.1: parte `file` mancante → 400
    @Test
    void uploadParteFileMancante_400() {
        String token = adminToken();
        String conversationId = createConversation(token, "Con vuoto");

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        headers.setBearerAuth(token);
        ResponseEntity<String> response = restTemplate.postForEntity(
                "/api/assistant/conversations/" + conversationId + "/attachments",
                new HttpEntity<>(new LinkedMultiValueMap<String, Object>(), headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    // TAG8.1: conversazione sconosciuta → 404
    @Test
    void uploadConversazioneSconosciuta_404() {
        String token = adminToken();

        ResponseEntity<String> response = upload(token, "conv-ignota",
                "a.png", "x".getBytes(StandardCharsets.UTF_8));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    // TAG8.1: conversazione altrui → 404 (upload, elenco, delete)
    @Test
    void conversazioneAltrui_404() {
        String admin = adminToken();
        String other = secondUserToken();
        String foreign = createConversation(other, "Altrui");

        ResponseEntity<String> uploadResponse = upload(admin, foreign,
                "a.png", "x".getBytes(StandardCharsets.UTF_8));
        assertThat(uploadResponse.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        ResponseEntity<String> listResponse = restTemplate.exchange(
                "/api/assistant/conversations/" + foreign + "/attachments",
                HttpMethod.GET, new HttpEntity<>(jsonHeaders(admin)), String.class);
        assertThat(listResponse.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        ResponseEntity<Void> deleteResponse = restTemplate.exchange(
                "/api/assistant/conversations/" + foreign + "/attachments/att-x",
                HttpMethod.DELETE, new HttpEntity<>(jsonHeaders(admin)), Void.class);
        assertThat(deleteResponse.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    // TAG8.1: elenco — gli allegati caricati, in ordine cronologico
    @Test
    void elencoAllegati_conIMetadati() {
        String token = adminToken();
        String conversationId = createConversation(token, "Con elenco");
        upload(token, conversationId, "a.png", "uno".getBytes(StandardCharsets.UTF_8));
        upload(token, conversationId, "b.txt", "due".getBytes(StandardCharsets.UTF_8));

        JsonNode json = listAttachments(token, conversationId);

        assertThat(json.size()).isEqualTo(2);
        assertThat(json.get(0).path("filename").asText()).isEqualTo("a.png");
        assertThat(json.get(1).path("filename").asText()).isEqualTo("b.txt");
        assertThat(json.get(0).path("contentType").asText()).isEqualTo("image/png");
        assertThat(json.get(1).path("contentType").asText()).isEqualTo("text/plain");
    }

    // TAG8.1: delete → 204, scompare dall'elenco e il file è rimosso da disco
    @Test
    void eliminaAllegato_204() {
        String token = adminToken();
        String conversationId = createConversation(token, "Con delete");
        JsonNode uploaded = parse(upload(token, conversationId,
                "a.png", "x".getBytes(StandardCharsets.UTF_8)).getBody());
        String attachmentId = uploaded.path("id").asText();

        ResponseEntity<Void> response = restTemplate.exchange(
                "/api/assistant/conversations/" + conversationId + "/attachments/" + attachmentId,
                HttpMethod.DELETE, new HttpEntity<>(jsonHeaders(token)), Void.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(listAttachments(token, conversationId).size()).isEqualTo(0);
        assertThat(Files.exists(ATTACHMENTS_DIR.resolve(conversationId).resolve(attachmentId)))
                .isFalse();
    }

    // TAG8.1: delete di allegato sconosciuto → 404
    @Test
    void eliminaAllegatoSconosciuto_404() {
        String token = adminToken();
        String conversationId = createConversation(token, "Con ignoto");

        ResponseEntity<Void> response = restTemplate.exchange(
                "/api/assistant/conversations/" + conversationId + "/attachments/att-ignoto",
                HttpMethod.DELETE, new HttpEntity<>(jsonHeaders(token)), Void.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    // TAG8.1: delete della conversazione → cascata (file + riga degli allegati)
    @Test
    void deleteConversazione_cascataAllegati() {
        String token = adminToken();
        String conversationId = createConversation(token, "Con cascata");
        JsonNode uploaded = parse(upload(token, conversationId,
                "a.png", "x".getBytes(StandardCharsets.UTF_8)).getBody());
        String attachmentId = uploaded.path("id").asText();
        Path file = ATTACHMENTS_DIR.resolve(conversationId).resolve(attachmentId);
        assertThat(Files.exists(file)).isTrue();

        ResponseEntity<Void> response = restTemplate.exchange(
                "/api/assistant/conversations/" + conversationId, HttpMethod.DELETE,
                new HttpEntity<>(jsonHeaders(token)), Void.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(Files.exists(file)).isFalse();
    }
}
