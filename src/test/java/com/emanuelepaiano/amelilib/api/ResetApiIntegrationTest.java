package com.emanuelepaiano.amelielib.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * AM11 (TAM11.3): test di {@code POST /api/admin/reset}. Come in
 * {@link AdminApiIntegrationTest} il filtro di autenticazione è ABILITATO:
 * ogni richiesta a /api/** richiede un token valido, /api/admin/** richiede
 * il ruolo ADMIN. Il DB in-memory è condiviso nella stessa context: gli
 * utenti creati usano username univoci; i dati creati dal test principale
 * vengono azzerati dal reset stesso (nessun cleanup necessario).
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.auth.enabled=true")
class ResetApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final java.util.concurrent.atomic.AtomicLong UNIQUE = new java.util.concurrent.atomic.AtomicLong();

    private String unique(String prefix) {
        return prefix + UNIQUE.incrementAndGet();
    }

    private String login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode node = MAPPER.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        return node.get("token").asText();
    }

    private long createBook(String adminToken, String title) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/books")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + title + "\",\"author\":\"Autore Reset\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode node = MAPPER.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        return node.get("id").asLong();
    }

    private long createMember(String adminToken, String firstName, String lastName) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/members")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"" + firstName + "\",\"lastName\":\"" + lastName
                                + "\",\"email\":\"" + firstName.toLowerCase() + "@reset.example\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode node = MAPPER.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        return node.get("id").asLong();
    }

    private long createTag(String adminToken, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/tags")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode node = MAPPER.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        return node.get("id").asLong();
    }

    private long createBookWithTag(String adminToken, String title, String tagName) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/books")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + title + "\",\"author\":\"Autore Reset\",\"tags\":[\"" + tagName + "\"]}"))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode node = MAPPER.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        return node.get("id").asLong();
    }

    private long createOperator(String username) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/admin/users")
                        .header("Authorization", "Bearer " + login("admin", "admin"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"pw1\",\"role\":\"OPERATOR\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode node = MAPPER.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        return node.get("id").asLong();
    }

    private void createLoan(String adminToken, long bookId, long memberId) throws Exception {
        mockMvc.perform(post("/api/loans")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":" + bookId + ",\"memberId\":" + memberId + "}"))
                .andExpect(status().isCreated());
    }

    // TAM11.3: admin → 200 con i conteggi; dopo il reset le tabelle di
    // business sono vuote, l'unico utente è admin (subito loggabile con
    // admin/admin) e i token precedenti sono invalidati
    @Test
    void resetDaAdmin_200ETableBusinessVuoteEAdminSubitoLoggabile() throws Exception {
        String adminToken = login("admin", "admin");

        long bookId = createBook(adminToken, "Il Libro del Reset");
        long memberId = createMember(adminToken, "Mario", "Reset");
        createOperator("resetop");
        createLoan(adminToken, bookId, memberId);

        MvcResult result = mockMvc.perform(post("/api/admin/reset")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loans").isNumber())
                .andExpect(jsonPath("$.books").isNumber())
                .andExpect(jsonPath("$.members").isNumber())
                .andExpect(jsonPath("$.users").isNumber())
                .andReturn();
        JsonNode counts = MAPPER.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        // I conteggi includono i dati creati dal test (e eventuali residui
        // di altri test della suite): si verifica che siano ≥ a quanto creato
        assertThat(counts.get("loans").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(counts.get("books").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(counts.get("members").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(counts.get("users").asLong()).isGreaterThanOrEqualTo(2);

        // tutti i token in memoria sono invalidati (il token pre-reset non funziona)
        mockMvc.perform(get("/api/books").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isUnauthorized());

        // login admin/admin funzionante subito
        String freshToken = login("admin", "admin");

        // tabelle di business vuote
        mockMvc.perform(get("/api/books").header("Authorization", "Bearer " + freshToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/members").header("Authorization", "Bearer " + freshToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/loans").header("Authorization", "Bearer " + freshToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        // l'unico utente residuo è admin (Administrator, attivo)
        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + freshToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].username").value("admin"))
                .andExpect(jsonPath("$.content[0].role").value("ADMIN"))
                .andExpect(jsonPath("$.content[0].active").value(true));

        // gli utenti eliminati non possono più autenticarsi
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"resetop\",\"password\":\"pw1\"}"))
                .andExpect(status().isUnauthorized());
    }

    // AM15: il reset elimina i tag (e le righe di join) e li conta nella risposta
    @Test
    void resetEliminaITag_eContaINellaRisposta() throws Exception {
        String adminToken = login("admin", "admin");

        String tagName = unique("resettag");
        createTag(adminToken, tagName);
        createBookWithTag(adminToken, "Libro Tag Reset", tagName);

        MvcResult result = mockMvc.perform(post("/api/admin/reset")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tags").isNumber())
                .andReturn();
        JsonNode counts = MAPPER.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertThat(counts.get("tags").asLong()).isGreaterThanOrEqualTo(1);

        // dopo il reset nessun tag residuo
        String freshToken = login("admin", "admin");
        mockMvc.perform(get("/api/tags").header("Authorization", "Bearer " + freshToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    // TAM11.3: l'Operator non può azzerare il database → 403
    @Test
    void resetDaOperator_403() throws Exception {
        String adminToken = login("admin", "admin");
        long operatorId = createOperator("resetop403");
        try {
            String operatorToken = login("resetop403", "pw1");

            mockMvc.perform(post("/api/admin/reset")
                            .header("Authorization", "Bearer " + operatorToken))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("Ruolo insufficiente: richiede Administrator"));
        } finally {
            // cleanup con l'admin (il reset non è mai partito)
            mockMvc.perform(delete("/api/admin/users/" + operatorId)
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isNoContent());
        }
    }

    // TAM11.3: senza token valido → 401 JSON standard
    @Test
    void resetSenzaToken_401() throws Exception {
        mockMvc.perform(post("/api/admin/reset"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Non autenticato: token assente o non valido"));
    }
}
