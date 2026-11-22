package com.emanuelepaiano.amelielib.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * AM13/AM14: endpoint identità dell'app ({@code GET /api/brand}, pubblico
 * dalla AM14 — usato anche dalla schermata di login) + rimozione del logo
 * ({@code DELETE /api/admin/advanced/logo}, solo Administrator). Il filtro
 * di autenticazione è ABILITATO; il file
 * avanzate resta isolato in {@code target/test/} (proprietà
 * {@code amelilib.advanced-file} della suite).
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.auth.enabled=true")
class BrandApiIntegrationTest {

    /** 1x1 PNG valido in data URL (come nei test unit). */
    static final String VALID_LOGO = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAIAAAALmlHAAAAASUVORK5CYII=";

    @Autowired
    private MockMvc mockMvc;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @BeforeAll
    static void cleanAdvancedFile() throws Exception {
        Files.deleteIfExists(Path.of("target/test/amelilib-advanced.json"));
    }

    @AfterAll
    static void cleanAdvancedFileAfter() throws Exception {
        Files.deleteIfExists(Path.of("target/test/amelilib-advanced.json"));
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

    // AM14: /api/brand è pubblico → 200 anche senza token (default)
    @Test
    void brandSenzaToken_200Pubblico() throws Exception {
        Files.deleteIfExists(Path.of("target/test/amelilib-advanced.json"));

        mockMvc.perform(get("/api/brand"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Amelielib"))
                .andExpect(jsonPath("$.tagline").value("la libreria di amelie"))
                .andExpect(jsonPath("$.logo").doesNotExist());
    }

    // AM13: file assente → default "Amelielib" / "la libreria di amelie", logo null
    @Test
    void brandConFileAssente_200Default() throws Exception {
        Files.deleteIfExists(Path.of("target/test/amelilib-advanced.json"));
        String token = login("admin", "admin");

        mockMvc.perform(get("/api/brand")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Amelielib"))
                .andExpect(jsonPath("$.tagline").value("la libreria di amelie"))
                .andExpect(jsonPath("$.logo").doesNotExist());
    }

    // AM13: brand configurato → visibile anche all'Operator; DELETE logo lo rimuove
    // (torna al default, gli altri campi restano) e poi si ripristinano i default
    @Test
    void brandConfigurato_200PerTuttiIRuoliELogoRimovibile() throws Exception {
        Files.deleteIfExists(Path.of("target/test/amelilib-advanced.json"));
        String adminToken = login("admin", "admin");

        // L'admin configura nome, slogan e logo
        mockMvc.perform(put("/api/admin/advanced")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loanDays\":21,\"appName\":\"Biblioteca\",\"appTagline\":\"la mia\",\"logo\":\"" + VALID_LOGO + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.appName").value("Biblioteca"))
                .andExpect(jsonPath("$.logo").value(VALID_LOGO));

        // L'operatore lo legge (tutti i ruoli autenticati)
        long id = createOperator();
        try {
            String operatorToken = login("op-brand", "pw1");
            mockMvc.perform(get("/api/brand")
                            .header("Authorization", "Bearer " + operatorToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value("Biblioteca"))
                    .andExpect(jsonPath("$.tagline").value("la mia"))
                    .andExpect(jsonPath("$.logo").value(VALID_LOGO));

            // L'operatore non può rimuovere il logo (solo /api/admin/**)
            mockMvc.perform(delete("/api/admin/advanced/logo")
                            .header("Authorization", "Bearer " + operatorToken))
                    .andExpect(status().isForbidden());
        } finally {
            deleteOperator(adminToken, id);
        }

        // L'admin rimuove il logo: 204, i resto del brand resta
        mockMvc.perform(delete("/api/admin/advanced/logo")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/brand")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Biblioteca"))
                .andExpect(jsonPath("$.tagline").value("la mia"))
                .andExpect(jsonPath("$.logo").doesNotExist());

        // L'endpoint restituisce di nuovo i default
        restoreDefaults(adminToken);
    }

    // AM13: DELETE /api/admin/advanced/logo è idempotente (204 anche se già assente)
    @Test
    void removeLogoDueVolte_sempre204() throws Exception {
        Files.deleteIfExists(Path.of("target/test/amelilib-advanced.json"));
        String token = login("admin", "admin");

        mockMvc.perform(delete("/api/admin/advanced/logo")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/admin/advanced/logo")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        restoreDefaults(token);
    }

    private void restoreDefaults(String adminToken) throws Exception {
        mockMvc.perform(put("/api/admin/advanced")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loanDays\":14,\"csvDelimiter\":\",\",\"appName\":\"Amelielib\",\"appTagline\":\"la libreria di amelie\"}"))
                .andExpect(status().isOk());
    }

    private long createOperator() throws Exception {
        String adminToken = login("admin", "admin");
        MvcResult result = mockMvc.perform(post("/api/admin/users")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"op-brand\",\"password\":\"pw1\",\"role\":\"OPERATOR\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return MAPPER.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8)).get("id").asLong();
    }

    private void deleteOperator(String adminToken, long id) throws Exception {
        mockMvc.perform(delete("/api/admin/users/" + id)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());
    }
}
