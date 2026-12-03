package com.emanuelepaiano.amelielib.agent;

import com.emanuelepaiano.amelielib.exception.AssistantTimeoutException;
import com.emanuelepaiano.amelielib.exception.LlmProviderException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * AG3 (TAG3.3): unit test di {@link OpenAiCompatibleProvider} contro un
 * server HTTP mock OpenAI-compatibile (JDK {@code HttpServer}, nessuna
 * dipendenza aggiuntiva): round-trip chat-completions, parsing dei
 * {@code tool_calls}, formato del payload (model/messages/tools/tool_choice
 * + Bearer), mappatura degli errori (HTTP non 2xx → 502, risposta non
 * valida → 502, connessione rifiutata → 504).
 */
class OpenAiCompatibleProviderTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    private HttpServer server;
    private String baseUrl;
    private OpenAiCompatibleProvider provider;

    // Stato del mock: risposta fissa + ultima richiesta catturata
    private volatile int cannedStatus = 200;
    private volatile String cannedBody = "{\"choices\":[{\"message\":{\"content\":\"Ciao\"}}]}";
    private volatile String lastBody;
    private volatile String lastAuth;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            lastBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            lastAuth = exchange.getRequestHeaders().getFirst("Authorization");
            byte[] out = cannedBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(cannedStatus, out.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(out);
            }
        });
        server.start();
        // slash finale: il provider deve normalizzare la baseUrl
        baseUrl = "http://localhost:" + server.getAddress().getPort() + "/v1/";
        provider = new OpenAiCompatibleProvider(objectMapper);
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private LlmConfig config() {
        return new LlmConfig(baseUrl, "sk-test", "test-model");
    }

    // TAG3.3: risposta testuale semplice → content, nessun tool call
    @Test
    void chatRispostaTestuale_restituisceIlContenuto() {
        LlmResponse response = provider.chat(config(),
                List.of(ChatMessage.system("Sei l'assistente."), ChatMessage.user("Ciao?")), List.of());

        assertThat(response.content()).isEqualTo("Ciao");
        assertThat(response.toolCalls()).isEmpty();
    }

    // TAG3.3: payload OpenAI — model, messages, tools, tool_choice, Bearer
    @Test
    void chatConTool_inviaIlPayloadOpenAi() throws IOException {
        ToolSpec spec = new ToolSpec("list_books", "Elenco libri",
                Map.of("type", "object", "properties", Map.of()));
        provider.chat(config(), List.of(ChatMessage.user("Elenco?")), List.of(spec));

        JsonNode body = objectMapper.readTree(lastBody);
        assertThat(body.path("model").asText()).isEqualTo("test-model");
        assertThat(body.path("messages").get(0).path("role").asText()).isEqualTo("user");
        assertThat(body.path("messages").get(0).path("content").asText()).isEqualTo("Elenco?");
        assertThat(body.path("tool_choice").asText()).isEqualTo("auto");
        JsonNode tool = body.path("tools").get(0);
        assertThat(tool.path("type").asText()).isEqualTo("function");
        assertThat(tool.path("function").path("name").asText()).isEqualTo("list_books");
        assertThat(tool.path("function").path("description").asText()).isEqualTo("Elenco libri");
        assertThat(lastAuth).isEqualTo("Bearer sk-test");
    }

    // AG8 (TAG8.2): messaggio con parti di contenuto → content come array multimodale
    @Test
    void chatConAllegati_serializzaLePartiComeArrayOpenAi() throws JsonProcessingException {
        ChatMessage userMessage = ChatMessage.userWithParts(List.of(
                ChatMessage.ContentPart.text("Che c'è?"),
                ChatMessage.ContentPart.image("data:image/png;base64,abc"),
                ChatMessage.ContentPart.text("Allegato: note.txt\nciao")));
        provider.chat(config(), List.of(userMessage), List.of());

        JsonNode body = objectMapper.readTree(lastBody);
        JsonNode content = body.path("messages").get(0).path("content");
        assertThat(content.isArray()).isTrue();
        assertThat(content.size()).isEqualTo(3);
        assertThat(content.get(0).path("type").asText()).isEqualTo("text");
        assertThat(content.get(0).path("text").asText()).isEqualTo("Che c'è?");
        assertThat(content.get(1).path("type").asText()).isEqualTo("image_url");
        assertThat(content.get(1).path("image_url").path("url").asText()).isEqualTo("data:image/png;base64,abc");
        assertThat(content.get(2).path("type").asText()).isEqualTo("text");
        assertThat(content.get(2).path("text").asText()).isEqualTo("Allegato: note.txt\nciao");
    }

    // AG8 (TAG8.2): messaggio senza parti → content resta una stringa (comportamento invariato)
    @Test
    void chatSenzaAllegati_ilContentRestaStringa() throws JsonProcessingException {
        provider.chat(config(), List.of(ChatMessage.user("Ciao?")), List.of());

        JsonNode body = objectMapper.readTree(lastBody);
        assertThat(body.path("messages").get(0).path("content").isTextual()).isTrue();
    }

    // TAG3.3: round-trip tool call — il provider parsia id/name/arguments
    @Test
    void chatConToolCalls_parsaLeChiamate() {
        cannedBody = "{\"choices\":[{\"message\":{\"content\":null,"
                + "\"tool_calls\":[{\"id\":\"call_1\",\"type\":\"function\","
                + "\"function\":{\"name\":\"list_books\",\"arguments\":\"{\\\"q\\\":\\\"rosa\\\"}\"}}]}}]}";

        LlmResponse response = provider.chat(config(), List.of(ChatMessage.user("Cerca rosa")), List.of());

        assertThat(response.content()).isNull();
        assertThat(response.toolCalls()).hasSize(1);
        ChatMessage.ToolCall call = response.toolCalls().get(0);
        assertThat(call.id()).isEqualTo("call_1");
        assertThat(call.name()).isEqualTo("list_books");
        assertThat(call.arguments()).isEqualTo("{\"q\":\"rosa\"}");
    }

    // TAG3.3: HTTP non 2xx dal provider → LlmProviderException (502)
    @Test
    void chatErroreHttp_lanciaLlmProviderException() {
        cannedStatus = 500;
        cannedBody = "{\"error\":\"mock provider failure\"}";

        assertThatThrownBy(() -> provider.chat(config(), List.of(ChatMessage.user("x")), List.of()))
                .isInstanceOf(LlmProviderException.class)
                .hasMessageContaining("500");
    }

    // TAG3.3: risposta non JSON → LlmProviderException (502)
    @Test
    void chatRispostaNonJson_lanciaLlmProviderException() {
        cannedBody = "not json";

        assertThatThrownBy(() -> provider.chat(config(), List.of(ChatMessage.user("x")), List.of()))
                .isInstanceOf(LlmProviderException.class)
                .hasMessageContaining("non valida");
    }

    // TAG3.3: connessione rifiutata → AssistantTimeoutException (504)
    @Test
    void chatConnessioneRifiutata_lanciaAssistantTimeoutException() {
        LlmConfig unreachable = new LlmConfig("http://localhost:1/v1", "sk-test", "test-model");

        assertThatThrownBy(() -> provider.chat(unreachable, List.of(ChatMessage.user("x")), List.of()))
                .isInstanceOf(AssistantTimeoutException.class);
    }

    // ST1 (TST1.3): flusso SSE con chunk di testo → onToken per chunk, in ordine;
    // il payload include stream: true
    @Test
    void streamRispostaTestuale_emetteIChunkInOrdine() throws IOException {
        cannedBody = "data: {\"choices\":[{\"delta\":{\"content\":\"Ciao\"}}]}\n\n"
                + "data: {\"choices\":[{\"delta\":{\"content\":\" mondo\"}}]}\n\n"
                + "data: [DONE]\n\n";
        List<String> tokens = new ArrayList<>();
        provider.stream(config(), List.of(ChatMessage.user("Ciao?")), List.of(),
                new LlmStreamHandler() {
                    @Override
                    public void onToken(String text) {
                        tokens.add(text);
                    }

                    @Override
                    public void onToolCalls(List<ChatMessage.ToolCall> toolCalls) {
                    }
                });

        assertThat(tokens).containsExactly("Ciao", " mondo");
        JsonNode body = objectMapper.readTree(lastBody);
        assertThat(body.path("stream").asBoolean()).isTrue();
    }

    // ST1 (TST1.3): tool call frammentata su più chunk → argomenti accumulati
    @Test
    void streamConToolCallsAccumulaGliArgomenti() {
        cannedBody = "data: {\"choices\":[{\"delta\":{\"tool_calls\":[{\"index\":0,\"id\":\"call_1\","
                + "\"type\":\"function\",\"function\":{\"name\":\"list_books\",\"arguments\":\"{\\\"q\\\":\"}}]}}]}\n\n"
                + "data: {\"choices\":[{\"delta\":{\"tool_calls\":[{\"index\":0,"
                + "\"function\":{\"arguments\":\"\\\"rosa\\\"}\"}}]}}]}\n\n"
                + "data: [DONE]\n\n";
        List<ChatMessage.ToolCall> calls = new ArrayList<>();
        provider.stream(config(), List.of(ChatMessage.user("Cerca rosa")), List.of(),
                new LlmStreamHandler() {
                    @Override
                    public void onToken(String text) {
                    }

                    @Override
                    public void onToolCalls(List<ChatMessage.ToolCall> toolCalls) {
                        calls.addAll(toolCalls);
                    }
                });

        assertThat(calls).hasSize(1);
        ChatMessage.ToolCall call = calls.get(0);
        assertThat(call.id()).isEqualTo("call_1");
        assertThat(call.name()).isEqualTo("list_books");
        assertThat(call.arguments()).isEqualTo("{\"q\":\"rosa\"}");
    }

    // ST1 (TST1.3): HTTP non 2xx dal provider → LlmProviderException (502)
    @Test
    void streamErroreHttp_lanciaLlmProviderException() {
        cannedStatus = 500;
        cannedBody = "{\"error\":\"mock provider failure\"}";

        assertThatThrownBy(() -> provider.stream(config(), List.of(ChatMessage.user("x")), List.of(), noOpHandler()))
                .isInstanceOf(LlmProviderException.class)
                .hasMessageContaining("500");
    }

    // ST1 (TST1.3): chunk non JSON → LlmProviderException (502)
    @Test
    void streamChunkNonJson_lanciaLlmProviderException() {
        cannedBody = "data: not json\n\n";

        assertThatThrownBy(() -> provider.stream(config(), List.of(ChatMessage.user("x")), List.of(), noOpHandler()))
                .isInstanceOf(LlmProviderException.class)
                .hasMessageContaining("non valida");
    }

    // ST1 (TST1.3): connessione rifiutata → AssistantTimeoutException (504)
    @Test
    void streamConnessioneRifiutata_lanciaAssistantTimeoutException() {
        LlmConfig unreachable = new LlmConfig("http://localhost:1/v1", "sk-test", "test-model");

        assertThatThrownBy(() -> provider.stream(unreachable, List.of(ChatMessage.user("x")), List.of(), noOpHandler()))
                .isInstanceOf(AssistantTimeoutException.class);
    }

    private LlmStreamHandler noOpHandler() {
        return new LlmStreamHandler() {
            @Override
            public void onToken(String text) {
            }

            @Override
            public void onToolCalls(List<ChatMessage.ToolCall> toolCalls) {
            }
        };
    }
}
