package com.emanuelepaiano.amelielib.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * AM4 (TAM4.3): endpoint impostazioni avanzate ({@code /api/admin/advanced},
 * solo Administrator). Come in {@link SettingsApiIntegrationTest} il filtro
 * di autenticazione è ABILITATO. Il file resta isolato in {@code target/test/}
 * (proprietà {@code amelilib.advanced-file} della suite).
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.auth.enabled=true")
class AdvancedApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Value("${amelilib.advanced-file}")
    private String advancedFile;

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

    // TAM4.3: file assente → durata predefinita 14 giorni
    // AM13: + nome/slogan di default e logo null
    // AG2 (TAG2.1): + agentEnabled di default false
    @Test
    void adminOttieneAvanzateConFileAssente_200Default() throws Exception {
        Files.deleteIfExists(Path.of(advancedFile));
        String token = login("admin", "admin");

        mockMvc.perform(get("/api/admin/advanced")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loanDays").value(14))
                .andExpect(jsonPath("$.csvDelimiter").value(","))
                .andExpect(jsonPath("$.appName").value("Amelielib"))
                .andExpect(jsonPath("$.appTagline").value("la libreria di amelie"))
                .andExpect(jsonPath("$.logo").doesNotExist())
                .andExpect(jsonPath("$.agentEnabled").value(false));
    }

    // AG2 (TAG2.1): agentEnabled salvato → 200, GET successivo lo restituisce,
    // assente nel PUT → mantiene il valore corrente (poi si ripristina il default)
    @Test
    void adminSalvaAgentEnabled_200EGetLoRestituisce() throws Exception {
        Files.deleteIfExists(Path.of(advancedFile));
        String token = login("admin", "admin");

        mockMvc.perform(put("/api/admin/advanced")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loanDays\":14,\"agentEnabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.agentEnabled").value(true));

        JsonNode saved = MAPPER.readTree(Files.readString(Path.of(advancedFile)));
        assertThat(saved.get("agentEnabled").asBoolean()).isTrue();

        // agentEnabled assente nel PUT → mantiene il valore corrente
        mockMvc.perform(put("/api/admin/advanced")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loanDays\":21}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loanDays").value(21))
                .andExpect(jsonPath("$.agentEnabled").value(true));

        // Disattiva e ripristina il default
        mockMvc.perform(put("/api/admin/advanced")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loanDays\":14,\"agentEnabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.agentEnabled").value(false));
    }

    // TAM12.1: separatore salvato → export e import lo usano (poi si ripristina il default)
    @Test
    void adminSalvaCsvDelimiter_200EExportImportLoUsano() throws Exception {
        Files.deleteIfExists(Path.of(advancedFile));
        String token = login("admin", "admin");

        mockMvc.perform(put("/api/admin/advanced")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loanDays\":21,\"csvDelimiter\":\";\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loanDays").value(21))
                .andExpect(jsonPath("$.csvDelimiter").value(";"));

        // L'export usa il separatore configurato (creo un libro: il DB può essere vuoto)
        String title = "AM12-" + System.nanoTime();
        mockMvc.perform(post("/api/books")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + title + "\",\"author\":\"Eco, U.\"}"))
                .andExpect(status().isCreated());

        MvcResult export = mockMvc.perform(get("/api/export/books")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        String csv = export.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(csv).startsWith("\uFEFF");
        assertThat(csv).contains("title;author;isbn;publishedDate;genre;language;copies;status;description;location;tags\n");
        assertThat(csv).contains(title + ";");

        // L'import di un file a punto e virgola funziona
        MvcResult importResult = mockMvc.perform(multipart("/api/import/books")
                        .file(new MockMultipartFile("file", "books.csv", "text/csv",
                                ("title;author;isbn;publishedDate;genre;language;copies;status;description;location;tags\n"
                                        + "Riga AM12;Autore AM12;;;;;;;;;").getBytes(StandardCharsets.UTF_8)))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode imported = MAPPER.readTree(importResult.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertThat(imported.get("imported").asInt()).isEqualTo(1);

        // Ripristina il default: gli altri test non sono influenzati
        mockMvc.perform(put("/api/admin/advanced")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loanDays\":14,\"csvDelimiter\":\",\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.csvDelimiter").value(","));
    }

    // TAM12.1: separatore non valido (virgoletta, >1 carattere, spazio) → 400
    @Test
    void adminSalvaCsvDelimiterNonValido_400() throws Exception {
        String token = login("admin", "admin");
        for (String invalid : new String[]{"\"", "xy", " "}) {
            mockMvc.perform(put("/api/admin/advanced")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"loanDays\":21,\"csvDelimiter\":\"" + invalid + "\"}"))
                    .andExpect(status().isBadRequest());
        }
    }

    // TAM12.1: csvDelimiter assente nel PUT → mantiene il valore corrente
    @Test
    void adminSalvaSenzaCsvDelimiter_mantieneIlPrecedente() throws Exception {
        Files.deleteIfExists(Path.of(advancedFile));
        String token = login("admin", "admin");

        mockMvc.perform(put("/api/admin/advanced")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loanDays\":21,\"csvDelimiter\":\";\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.csvDelimiter").value(";"));

        mockMvc.perform(put("/api/admin/advanced")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loanDays\":30}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loanDays").value(30))
                .andExpect(jsonPath("$.csvDelimiter").value(";"));

        // Ripristina il default
        mockMvc.perform(put("/api/admin/advanced")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loanDays\":14,\"csvDelimiter\":\",\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.csvDelimiter").value(","));
    }

    // TAM4.3: save → 200, GET successivo restituisce il nuovo valore,
    // il file è effettivamente scritto a terra
    @Test
    void adminSalvaAvanzate_200EGetLeRestituisce() throws Exception {
        Files.deleteIfExists(Path.of(advancedFile));
        String token = login("admin", "admin");

        mockMvc.perform(put("/api/admin/advanced")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loanDays\":21}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loanDays").value(21));

        JsonNode saved = MAPPER.readTree(Files.readString(Path.of(advancedFile)));
        assertThat(saved.get("loanDays").asInt()).isEqualTo(21);

        mockMvc.perform(get("/api/admin/advanced")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loanDays").value(21));
    }

    // TAM4.3: loanDays < 1 → 400 (Bean Validation)
    @Test
    void adminSalvaLoanDaysZero_400() throws Exception {
        String token = login("admin", "admin");

        mockMvc.perform(put("/api/admin/advanced")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loanDays\":0}"))
                .andExpect(status().isBadRequest());
    }

    // TAM4.3: loanDays assente → 400 (Bean Validation)
    @Test
    void adminSalvaSenzaLoanDays_400() throws Exception {
        String token = login("admin", "admin");

        mockMvc.perform(put("/api/admin/advanced")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    // AM13: logo non valido (tipo non PNG, oversize) → 400, nessun cambio
    @Test
    void adminSalvaLogoNonValido_400() throws Exception {
        Files.deleteIfExists(Path.of(advancedFile));
        String token = login("admin", "admin");

        String jpeg = "data:image/jpeg;base64," + "A".repeat(100);
        String oversize = "data:image/png;base64," + "A".repeat(349536); // > 256 KB decodificati
        for (String invalid : new String[]{jpeg, oversize}) {
            mockMvc.perform(put("/api/admin/advanced")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"loanDays\":21,\"logo\":\"" + invalid + "\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Logo non valido: immagine PNG richiesta (data URL), massimo 256 KB"));
        }
        // Il file non è stato scritto
        assertThat(Files.exists(Path.of(advancedFile))).isFalse();
    }

    // TAM4.3: l'Operator non può leggere/salvare le avanzate → 403
    @Test
    void operatorSulleAvanzate_403() throws Exception {
        String adminToken = login("admin", "admin");
        long id = createUser(adminToken, "op-advanced", "pw1", "OPERATOR");
        try {
            String operatorToken = login("op-advanced", "pw1");

            mockMvc.perform(get("/api/admin/advanced")
                            .header("Authorization", "Bearer " + operatorToken))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("Ruolo insufficiente: richiede Administrator"));

            mockMvc.perform(put("/api/admin/advanced")
                            .header("Authorization", "Bearer " + operatorToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"loanDays\":30}"))
                    .andExpect(status().isForbidden());
        } finally {
            deleteUser(adminToken, id);
        }
    }

    // TAM4.3: senza token valido → 401
    @Test
    void avanzateSenzaToken_401() throws Exception {
        mockMvc.perform(get("/api/admin/advanced"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Non autenticato: token assente o non valido"));
    }

    private long createUser(String adminToken, String username, String password, String role) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/admin/users")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password
                                + "\",\"role\":\"" + role + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode node = MAPPER.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        return node.get("id").asLong();
    }

    private void deleteUser(String adminToken, long id) throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/admin/users/" + id)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());
    }
}
