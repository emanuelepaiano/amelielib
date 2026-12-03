package com.emanuelepaiano.amelielib.cli;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

/**
 * AG4: minimal HTTP client for the Amelielib REST API.
 * Sends the Bearer token (when present), JSON in/out, and maps non-2xx
 * responses to {@link CliException} carrying the server's {@code message}.
 */
public class ApiClient {

    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    private final String baseUrl;
    private final String token;
    private final HttpClient http;
    private final ObjectMapper mapper;

    public ApiClient(String baseUrl, String token) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.token = token;
        this.http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
        this.mapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    public JsonNode get(String path, Map<String, String> query) {
        return send("GET", path, query, null);
    }

    public JsonNode post(String path, Object body) {
        return send("POST", path, null, body);
    }

    public JsonNode put(String path, Object body) {
        return send("PUT", path, null, body);
    }

    public void delete(String path) {
        send("DELETE", path, null, null);
    }

    private JsonNode send(String method, String path, Map<String, String> query, Object body) {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + path + toQuery(query)))
                    .timeout(TIMEOUT);
            if (token != null && !token.isBlank()) {
                builder.header("Authorization", "Bearer " + token);
            }
            if (body != null) {
                builder.header("Content-Type", "application/json")
                        .method(method, HttpRequest.BodyPublishers.ofString(
                                mapper.writeValueAsString(body), StandardCharsets.UTF_8));
            } else {
                builder.method(method, HttpRequest.BodyPublishers.noBody());
            }
            HttpResponse<String> response = http.send(builder.build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int status = response.statusCode();
            if (status >= 400) {
                throw new CliException("HTTP " + status + ": " + errorMessage(response.body()));
            }
            String responseBody = response.body();
            return responseBody == null || responseBody.isBlank()
                    ? mapper.createObjectNode()
                    : mapper.readTree(responseBody);
        } catch (CliException e) {
            throw e;
        } catch (Exception e) {
            throw new CliException("Request failed: " + e.getMessage());
        }
    }

    /** Extracts the {@code message} field from the standard error body, if present. */
    private static String errorMessage(String body) {
        try {
            JsonNode node = new ObjectMapper().readTree(body);
            String message = node.path("message").asText(null);
            return message != null ? message : "no message";
        } catch (Exception e) {
            return "no message";
        }
    }

    private static String toQuery(Map<String, String> query) {
        if (query == null || query.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : query.entrySet()) {
            String value = entry.getValue();
            if (value == null || value.isBlank()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append('&');
            }
            sb.append(URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8))
                    .append('=')
                    .append(URLEncoder.encode(value, StandardCharsets.UTF_8));
        }
        return sb.length() == 0 ? "" : "?" + sb;
    }
}
