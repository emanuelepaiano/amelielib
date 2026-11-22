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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * AM3 (TAM3.3): endpoint impostazioni database ({@code /api/admin/settings},
 * solo Administrator). Come in {@link AdminApiIntegrationTest} il filtro di
 * autenticazione è ABILITATO. Il file di impostazioni resta isolato in
 * {@code target/test/} (proprietà {@code amelilib.settings-file} della suite)
 * e l'override all'avvio è disabilitato ({@code amelilib.dbsettings.enabled=false}).
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.auth.enabled=true")
class SettingsApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Value("${amelilib.settings-file}")
    private String settingsFile;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @BeforeAll
    static void cleanSettingsFile() throws Exception {
        // Il file può residuare da un'esecuzione precedente: lo rimuoviamo
        // prima che la context venga creata (il post-processor è comunque
        // disabilitato nella suite).
        Files.deleteIfExists(Path.of("target/test/amelilib-settings.json"));
    }

    @AfterAll
    static void cleanSettingsFileAfter() throws Exception {
        Files.deleteIfExists(Path.of("target/test/amelilib-settings.json"));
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

    // TAM3.3: senza file salvato, l'admin vede la configurazione derivata
    // dal profilo/env attivo (h2 di default nella suite); password assente
    @Test
    void adminOttieneImpostazioniCorrenti_200DaAmbiente() throws Exception {
        Files.deleteIfExists(Path.of(settingsFile));
        String token = login("admin", "admin");

        mockMvc.perform(get("/api/admin/settings")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dbType").value("h2"))
                .andExpect(jsonPath("$.jdbcUrl").value("jdbc:h2:mem:librarydb;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    // TAM3.3: l'admin salva una configurazione postgres completa → 200 con
    // jdbcUrl derivata e password mascherata; il GET successivo la ritorna
    @Test
    void adminSalvaImpostazioniPostgres_200EGetLeRestituisce() throws Exception {
        Files.deleteIfExists(Path.of(settingsFile));
        String token = login("admin", "admin");

        mockMvc.perform(put("/api/admin/settings")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dbType\":\"postgres\",\"host\":\"db.lab\",\"port\":5433,"
                                + "\"name\":\"lib\",\"username\":\"u1\",\"password\":\"pw1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dbType").value("postgres"))
                .andExpect(jsonPath("$.jdbcUrl").value("jdbc:postgresql://db.lab:5433/lib"))
                .andExpect(jsonPath("$.password").value("••••••"));

        // il file è effettivamente scritto a terra
        JsonNode saved = MAPPER.readTree(Files.readString(Path.of(settingsFile)));
        assertThat(saved.get("password").asText()).isEqualTo("pw1");

        // GET: la configurazione salvata prevale sull'ambiente
        mockMvc.perform(get("/api/admin/settings")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dbType").value("postgres"))
                .andExpect(jsonPath("$.host").value("db.lab"))
                .andExpect(jsonPath("$.port").value(5433))
                .andExpect(jsonPath("$.name").value("lib"))
                .andExpect(jsonPath("$.username").value("u1"))
                .andExpect(jsonPath("$.password").value("••••••"))
                .andExpect(jsonPath("$.jdbcUrl").value("jdbc:postgresql://db.lab:5433/lib"));
    }

    // TAM3.3: h2 senza campi → URL di default; i campi server sono scartati
    @Test
    void adminSalvaImpostazioniH2_200ConUrlDiDefault() throws Exception {
        Files.deleteIfExists(Path.of(settingsFile));
        String token = login("admin", "admin");

        mockMvc.perform(put("/api/admin/settings")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dbType\":\"h2\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dbType").value("h2"))
                .andExpect(jsonPath("$.jdbcUrl").value("jdbc:h2:file:./data/librarydb"))
                .andExpect(jsonPath("$.username").doesNotExist());
    }

    // TAM3.3: jdbcUrl esplicito prevale sulla derivazione host/port/name
    @Test
    void adminSalvaImpostazioniConJdbcUrlEsplicito_UsaQuello() throws Exception {
        Files.deleteIfExists(Path.of(settingsFile));
        String token = login("admin", "admin");

        mockMvc.perform(put("/api/admin/settings")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dbType\":\"mysql\",\"host\":\"h\",\"port\":3307,\"name\":\"d\","
                                + "\"username\":\"u\",\"password\":\"p\",\"jdbcUrl\":\"jdbc:mysql://altro:3306/d\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jdbcUrl").value("jdbc:mysql://altro:3306/d"));
    }

    // TAM3.3: dbType non valido → 400
    @Test
    void adminSalvaDbTypeNonValido_400() throws Exception {
        Files.deleteIfExists(Path.of(settingsFile));
        String token = login("admin", "admin");

        mockMvc.perform(put("/api/admin/settings")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dbType\":\"oracle\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("dbType non valido (attesi: h2, sqlite, postgres, mysql)"));
    }

    // TAM3.3: postgres senza campi obbligatori → 400
    @Test
    void adminSalvaPostgresConCampiMancanti_400() throws Exception {
        Files.deleteIfExists(Path.of(settingsFile));
        String token = login("admin", "admin");

        mockMvc.perform(put("/api/admin/settings")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dbType\":\"postgres\",\"name\":\"db\",\"username\":\"u\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("password è obbligatoria per postgres/mysql"));
    }

    // TAM3.3: dbType assente → 400 (Bean Validation)
    @Test
    void adminSalvaSenzaDbType_400() throws Exception {
        Files.deleteIfExists(Path.of(settingsFile));
        String token = login("admin", "admin");

        mockMvc.perform(put("/api/admin/settings")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"host\":\"h\"}"))
                .andExpect(status().isBadRequest());
    }

    // TAM3.3: l'Operator non può leggere/salvare le impostazioni → 403
    @Test
    void operatorSulleImpostazioni_403() throws Exception {
        String adminToken = login("admin", "admin");
        long id = createUser(adminToken, "op-settings", "pw1", "OPERATOR");
        try {
            String operatorToken = login("op-settings", "pw1");

            mockMvc.perform(get("/api/admin/settings")
                            .header("Authorization", "Bearer " + operatorToken))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("Ruolo insufficiente: richiede Administrator"));

            mockMvc.perform(put("/api/admin/settings")
                            .header("Authorization", "Bearer " + operatorToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"dbType\":\"h2\"}"))
                    .andExpect(status().isForbidden());
        } finally {
            deleteUser(adminToken, id);
        }
    }

    // TAM3.3: senza token valido → 401
    @Test
    void impostazioniSenzaToken_401() throws Exception {
        mockMvc.perform(get("/api/admin/settings"))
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
