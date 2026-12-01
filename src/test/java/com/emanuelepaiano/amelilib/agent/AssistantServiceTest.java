package com.emanuelepaiano.amelielib.agent;

import com.emanuelepaiano.amelielib.dto.AdvancedSettingsRequest;
import com.emanuelepaiano.amelielib.dto.AssistantRequest;
import com.emanuelepaiano.amelielib.dto.AssistantResponse;
import com.emanuelepaiano.amelielib.exception.AssistantNotConfiguredException;
import com.emanuelepaiano.amelielib.exception.AssistantTimeoutException;
import com.emanuelepaiano.amelielib.exception.LlmProviderException;
import com.emanuelepaiano.amelielib.service.AdvancedSettingsService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.env.StandardEnvironment;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * AG3 (TAG3.3): unit test di {@link AssistantService} con fakes a mano
 * (nessuna libreria di mock): 503 senza provider configurato, round-trip
 * tool call, limite di 5 iterazioni, propagazione degli errori del provider
 * (502/504), storico multi-turno, argomenti tool non JSON → argomenti vuoti.
 */
class AssistantServiceTest {

    @TempDir
    Path tempDir;

    private AdvancedSettingsService settings;
    private AssistantService service;
    private ScriptedProvider provider;
    private FakeToolRegistry toolRegistry;

    @BeforeEach
    void setUp() {
        settings = new AdvancedSettingsService(new ObjectMapper(),
                tempDir.resolve("amelilib-advanced.json").toString(), new StandardEnvironment());
        provider = new ScriptedProvider();
        toolRegistry = new FakeToolRegistry();
        service = new AssistantService(provider, toolRegistry, settings, new ObjectMapper());
    }

    private void configureProvider() {
        settings.save(new AdvancedSettingsRequest(14, null, null, null, null, null,
                "http://localhost:11434/v1", "sk-test", "test-model", null, null, null, null, null, null, null));
    }

    // TAG3.3: nessun provider configurato → 503
    @Test
    void chatSenzaProvider_lanciaAssistantNotConfiguredException() {
        assertThatThrownBy(() -> service.chat(new AssistantRequest("Ciao", null)))
                .isInstanceOf(AssistantNotConfiguredException.class)
                .hasMessageContaining("Nessun provider LLM configurato");
    }

    // TAG3.3: risposta diretta senza tool → reply + conversationId generato
    @Test
    void chatRispostaDiretta_restituisceReplyEConversationId() {
        configureProvider();
        provider.enqueue(new LlmResponse("Ci sono 3 libri.", null));

        AssistantResponse response = service.chat(new AssistantRequest("Quanti libri?", null));

        assertThat(response.reply()).isEqualTo("Ci sono 3 libri.");
        assertThat(response.actions()).isEmpty();
        assertThat(response.conversationId()).isNotBlank();
    }

    // TAG3.3: round-trip tool call — il tool viene eseguito e riportato in actions
    @Test
    void chatConToolCall_esegueIlToolERitornaLeAzioni() {
        configureProvider();
        provider.enqueue(new LlmResponse(null,
                List.of(new ChatMessage.ToolCall("call_1", "list_books", "{}"))),
                new LlmResponse("Fatto: 0 libri.", null));
        toolRegistry.result = "{\"totalElements\":0}";

        AssistantResponse response = service.chat(new AssistantRequest("Quanti libri?", null));

        assertThat(response.reply()).isEqualTo("Fatto: 0 libri.");
        assertThat(response.actions()).containsExactly("list_books");
        assertThat(toolRegistry.executed).containsExactly("list_books={}");
    }

    // TAG3.3: max 5 iterazioni → messaggio di limite, 5 azioni registrate
    @Test
    void chatMaxIterazioni_rispondeConMessaggioDiLimite() {
        configureProvider();
        for (int i = 0; i < 5; i++) {
            provider.enqueue(new LlmResponse(null,
                    List.of(new ChatMessage.ToolCall("call_" + i, "list_books", "{}"))));
        }
        toolRegistry.result = "ok";

        AssistantResponse response = service.chat(new AssistantRequest("Loop infinito", null));

        assertThat(response.reply()).contains("limite di operazioni");
        assertThat(response.actions()).hasSize(5);
        assertThat(provider.calls).hasSize(5);
    }

    // TAG3.3: errore del provider → LlmProviderException (502)
    @Test
    void chatProviderErrore_propagaLlmProviderException() {
        configureProvider();
        provider.enqueueError(new LlmProviderException("Errore del provider LLM (HTTP 500)."));

        assertThatThrownBy(() -> service.chat(new AssistantRequest("Ciao", null)))
                .isInstanceOf(LlmProviderException.class)
                .hasMessageContaining("500");
    }

    // TAG3.3: timeout del provider → AssistantTimeoutException (504)
    @Test
    void chatProviderTimeout_propagaAssistantTimeoutException() {
        configureProvider();
        provider.enqueueError(new AssistantTimeoutException("Timeout della chiamata al provider LLM."));

        assertThatThrownBy(() -> service.chat(new AssistantRequest("Ciao", null)))
                .isInstanceOf(AssistantTimeoutException.class);
    }

    // TAG3.3: multi-turno — la storia della conversazione è passata al provider
    @Test
    void chatMultiTurno_mantieneLoStorico() {
        configureProvider();
        provider.enqueue(new LlmResponse("Prima risposta", null),
                new LlmResponse("Seconda risposta", null));

        AssistantResponse first = service.chat(new AssistantRequest("Prima domanda", "conv-1"));
        AssistantResponse second = service.chat(new AssistantRequest("Seconda domanda", "conv-1"));

        assertThat(first.conversationId()).isEqualTo("conv-1");
        assertThat(second.conversationId()).isEqualTo("conv-1");

        // seconda chiamata al provider: system + user(1) + assistant(1) + user(2)
        List<ChatMessage> secondCall = provider.calls.get(1);
        assertThat(secondCall).hasSize(4);
        assertThat(secondCall.get(0).role()).isEqualTo("system");
        assertThat(secondCall.get(1).content()).isEqualTo("Prima domanda");
        assertThat(secondCall.get(2).content()).isEqualTo("Prima risposta");
        assertThat(secondCall.get(3).content()).isEqualTo("Seconda domanda");
    }

    // TAG3.3: argomenti tool non JSON → il tool riceve argomenti vuoti
    @Test
    void chatArgomentiNonJson_ilToolRiceveArgomentiVuoti() {
        configureProvider();
        provider.enqueue(new LlmResponse(null,
                List.of(new ChatMessage.ToolCall("call_1", "list_books", "not-json"))),
                new LlmResponse("Ok", null));
        toolRegistry.result = "ok";

        AssistantResponse response = service.chat(new AssistantRequest("Cerca", null));

        assertThat(response.reply()).isEqualTo("Ok");
        assertThat(toolRegistry.executed).containsExactly("list_books={}");
    }

    /** Fake del provider LLM: risposte scriptate in ordine, chiamate registrate. */
    private static class ScriptedProvider implements LlmProvider {
        final Deque<Object> script = new ArrayDeque<>();
        final List<List<ChatMessage>> calls = new ArrayList<>();

        void enqueue(LlmResponse... responses) {
            for (LlmResponse r : responses) {
                script.addLast(r);
            }
        }

        void enqueueError(RuntimeException error) {
            script.addLast(error);
        }

        @Override
        public LlmResponse chat(LlmConfig config, List<ChatMessage> messages, List<ToolSpec> tools) {
            calls.add(List.copyOf(messages));
            Object next = script.pollFirst();
            if (next instanceof RuntimeException e) {
                throw e;
            }
            return (LlmResponse) next;
        }

        // ST1: streaming scriptato — la risposta è emessa come un singolo token
        // (o come tool call), stessa semantica di chat()
        @Override
        public void stream(LlmConfig config, List<ChatMessage> messages, List<ToolSpec> tools, LlmStreamHandler handler) {
            calls.add(List.copyOf(messages));
            Object next = script.pollFirst();
            if (next instanceof RuntimeException e) {
                throw e;
            }
            LlmResponse response = (LlmResponse) next;
            if (response.toolCalls() != null && !response.toolCalls().isEmpty()) {
                handler.onToolCalls(response.toolCalls());
            } else if (response.content() != null && !response.content().isEmpty()) {
                handler.onToken(response.content());
            }
        }
    }

    /** Fake del registro tool: una sola definizione, risultato configurabile. */
    private static class FakeToolRegistry extends LibraryToolRegistry {
        final List<String> executed = new ArrayList<>();
        String result = "ok";

        FakeToolRegistry() {
            super(null);
        }

        @Override
        public List<ToolSpec> specs() {
            return List.of(new ToolSpec("list_books", "Elenco libri", Map.of()));
        }

        @Override
        public String execute(String name, Map<String, Object> args) {
            executed.add(name + "=" + args);
            return result;
        }
    }
}
