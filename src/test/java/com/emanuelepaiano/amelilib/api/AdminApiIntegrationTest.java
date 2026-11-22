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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * AM2 (TAM2.3/TAM2.4): cambio password propria e gestione utenti
 * (`/api/admin/users`, solo Administrator). Come in
 * {@link AuthApiIntegrationTest} il filtro di autenticazione è ABILITATO:
 * ogni richiesta a /api/** richiede un token valido, /api/admin/** richiede
 * il ruolo ADMIN. I test usano username univoci (il DB in-memory è
 * condiviso nella stessa context).
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.auth.enabled=true")
class AdminApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private String login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode node = MAPPER.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        return node.get("token").asText();
    }

    private long createUser(String adminToken, String username, String password, String role)
            throws Exception {
        MvcResult result = mockMvc.perform(post("/api/admin/users")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password
                                + "\",\"role\":\"" + role + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value(username))
                .andExpect(jsonPath("$.role").value(role))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn();
        JsonNode node = MAPPER.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        return node.get("id").asLong();
    }

    private void updateUser(String adminToken, long id, String body) throws Exception {
        mockMvc.perform(put("/api/admin/users/" + id)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());
    }

    private void deleteUser(String adminToken, long id) throws Exception {
        mockMvc.perform(delete("/api/admin/users/" + id)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());
    }

    // TAM2.3: vecchia password corretta → 200; il token corrente resta valido,
    // gli altri token dell'utente sono invalidati; la vecchia password non
    // autentica più e la nuova sì
    @Test
    void changePassword_conVecchiaPasswordCorretta_200ETokenCorrenteRestaValido() throws Exception {
        String adminToken = login("admin", "admin");
        long id = createUser(adminToken, "chgpass", "pw1", "OPERATOR");
        try {
            String token = login("chgpass", "pw1");
            String otherToken = login("chgpass", "pw1");

            mockMvc.perform(post("/api/auth/password")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"oldPassword\":\"pw1\",\"newPassword\":\"pw2\"}"))
                    .andExpect(status().isOk());

            // token corrente ancora valido, l'altro invalidato
            mockMvc.perform(get("/api/books").header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk());
            mockMvc.perform(get("/api/books").header("Authorization", "Bearer " + otherToken))
                    .andExpect(status().isUnauthorized());

            // vecchia password rifiutata, nuova accettata
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"username\":\"chgpass\",\"password\":\"pw1\"}"))
                    .andExpect(status().isUnauthorized());
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"username\":\"chgpass\",\"password\":\"pw2\"}"))
                    .andExpect(status().isOk());
        } finally {
            deleteUser(adminToken, id);
        }
    }

    // TAM2.3: vecchia password errata → 401; la password non cambia
    @Test
    void changePassword_conVecchiaPasswordErrata_401() throws Exception {
        String adminToken = login("admin", "admin");
        long id = createUser(adminToken, "chgpass2", "pw1", "OPERATOR");
        try {
            String token = login("chgpass2", "pw1");

            mockMvc.perform(post("/api/auth/password")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"oldPassword\":\"sbagliata\",\"newPassword\":\"pw2\"}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("Password attuale non corretta"));

            login("chgpass2", "pw1");
        } finally {
            deleteUser(adminToken, id);
        }
    }

    // TAM2.3: senza token valido → 401 JSON standard
    @Test
    void changePasswordSenzaToken_401() throws Exception {
        mockMvc.perform(post("/api/auth/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"oldPassword\":\"a\",\"newPassword\":\"b\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Non autenticato: token assente o non valido"));
    }

    // TAM2.4: flusso completo — crea, filtra con q, cambia ruolo, disattiva
    // (login rifiutato), riattiva + reset password, elimina
    @Test
    void adminUsersCrudFlow_creaFiltraAggiornaEdElimina() throws Exception {
        String adminToken = login("admin", "admin");
        long id = createUser(adminToken, "op1", "pw1", "OPERATOR");
        try {
            mockMvc.perform(get("/api/admin/users").param("q", "op1")
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(1))
                    .andExpect(jsonPath("$.content[0].username").value("op1"));

            // nessun campo da aggiornare → 400
            mockMvc.perform(put("/api/admin/users/" + id)
                            .header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Nessun campo da aggiornare"));

            // cambio ruolo
            mockMvc.perform(put("/api/admin/users/" + id)
                            .header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"role\":\"ADMIN\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.role").value("ADMIN"));

            // disattivazione → login rifiutato
            updateUser(adminToken, id, "{\"active\":false}");
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"username\":\"op1\",\"password\":\"pw1\"}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("Utente disattivato"));

            // riattivazione + reset password
            updateUser(adminToken, id, "{\"active\":true,\"password\":\"nuova\"}");
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"username\":\"op1\",\"password\":\"pw1\"}"))
                    .andExpect(status().isUnauthorized());
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"username\":\"op1\",\"password\":\"nuova\"}"))
                    .andExpect(status().isOk());
        } finally {
            deleteUser(adminToken, id);
        }
    }

    // TAM2.4: l'Operator non può accedere a /api/admin/** → 403
    @Test
    void operatorSuAdminUsers_403() throws Exception {
        String adminToken = login("admin", "admin");
        long id = createUser(adminToken, "op403", "pw1", "OPERATOR");
        try {
            String operatorToken = login("op403", "pw1");

            mockMvc.perform(get("/api/admin/users")
                            .header("Authorization", "Bearer " + operatorToken))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("Ruolo insufficiente: richiede Administrator"));
        } finally {
            deleteUser(adminToken, id);
        }
    }

    // TAM2.4: reset password e delezione invalidano i token dell'utente
    @Test
    void resetPasswordEDeleteInvalidanoITokenDellUtente() throws Exception {
        String adminToken = login("admin", "admin");
        long id = createUser(adminToken, "opinv", "pw1", "OPERATOR");
        String token = login("opinv", "pw1");

        // reset password da admin → token invalidato
        updateUser(adminToken, id, "{\"password\":\"pw2\"}");
        mockMvc.perform(get("/api/books").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());

        String newToken = login("opinv", "pw2");

        // delezione → token invalidato
        deleteUser(adminToken, id);
        mockMvc.perform(get("/api/books").header("Authorization", "Bearer " + newToken))
                .andExpect(status().isUnauthorized());
    }

    // TAM2.4: username già in uso → 400
    @Test
    void createUserConUsernameGiàInUso_400() throws Exception {
        String adminToken = login("admin", "admin");
        mockMvc.perform(post("/api/admin/users")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"pw\",\"role\":\"OPERATOR\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("L'username \"admin\" è già in uso"));
    }

    // TAM2.4: PUT/DELETE su utente inesistente → 404
    @Test
    void updateUserEDeleteSuUtenteInesistente_404() throws Exception {
        String adminToken = login("admin", "admin");

        mockMvc.perform(put("/api/admin/users/999999")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Utente non trovato"));

        mockMvc.perform(delete("/api/admin/users/999999")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());
    }

    // TAM2.5: auto-retrogradazione — un amminstratore non può retrogradare sé
    // stesso → 400; il ruolo resta ADMIN
    @Test
    void demoteLastAdminSuStesso_400() throws Exception {
        String adminToken = login("admin", "admin");
        long adminId = userIdByUsername(adminToken, "admin");

        mockMvc.perform(put("/api/admin/users/" + adminId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"OPERATOR\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Non puoi retrogradare il tuo ruolo"));

        // il ruolo non cambia: l'utente resta Administrator
        mockMvc.perform(get("/api/admin/users").param("q", "admin")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].role").value("ADMIN"));
    }

    // TAM2.5: la retrogradazione del secondo admin è consentita (resta almeno
    // un ADMIN); l'utente non può più accedere a /api/admin/**
    @Test
    void demoteSecondAdminDaUnAltroAdmin_200() throws Exception {
        String adminToken = login("admin", "admin");
        long id = createUser(adminToken, "op2admin", "pw1", "ADMIN");
        try {
            updateUser(adminToken, id, "{\"role\":\"OPERATOR\"}");

            String opToken = login("op2admin", "pw1");
            mockMvc.perform(get("/api/admin/users")
                            .header("Authorization", "Bearer " + opToken))
                    .andExpect(status().isForbidden());
        } finally {
            deleteUser(adminToken, id);
        }
    }

    // TAM2.5: l'ultimo Administrator non può essere eliminato → 400; il token
    // dell'admin resta valido
    @Test
    void deleteLastAdmin_400ETokenRestaValido() throws Exception {
        String adminToken = login("admin", "admin");
        long adminId = userIdByUsername(adminToken, "admin");

        mockMvc.perform(delete("/api/admin/users/" + adminId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("L'ultimo Administrator non può essere eliminato"));

        // l'admin è ancora operativo: il token resta valido
        mockMvc.perform(get("/api/books").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    // TAM2.6: cambio password con un campo obbligatorio vuoto → 400
    // (Bean Validation)
    @Test
    void changePasswordConCampoMancante_400() throws Exception {
        String adminToken = login("admin", "admin");
        long id = createUser(adminToken, "chgpass3", "pw1", "OPERATOR");
        try {
            String token = login("chgpass3", "pw1");

            mockMvc.perform(post("/api/auth/password")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"oldPassword\":\"\",\"newPassword\":\"pw2\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message")
                            .value("Dati di richiesta non validi: oldPassword (oldPassword è obbligatoria)"));
        } finally {
            deleteUser(adminToken, id);
        }
    }

    private long userIdByUsername(String adminToken, String username) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/admin/users").param("q", username)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode node = MAPPER.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        return node.get("content").get(0).get("id").asLong();
    }
}
