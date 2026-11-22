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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * AV1 (AV1.1): test di integrazione avatar utente.
 * Come {@link AuthApiIntegrationTest}, il filtro è ABILITATO (app.auth.enabled=true):
 * le richieste a /api/** senza token valido → 401.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.auth.enabled=true")
class AvatarApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final String AVATAR_PNG = "data:image/png;base64,iVBORw0KGgo";

    private String login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode node = MAPPER.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        return node.get("token").asText();
    }

    private JsonNode me(String token) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return MAPPER.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    @Test
    void me_restituisceUsernameRuoloEAavatarAssente() throws Exception {
        String token = login("admin", "admin");
        // l'utente admin è condiviso tra i test della classe: parto da uno stato noto
        mockMvc.perform(delete("/api/auth/avatar")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        JsonNode node = me(token);

        assertThat(node.get("username").asText()).isEqualTo("admin");
        assertThat(node.get("role").asText()).isEqualTo("ADMIN");
        assertThat(node.get("avatar").isNull()).isTrue();
    }

    @Test
    void putAvatar_valido_204EVisibleInMe() throws Exception {
        String token = login("admin", "admin");

        mockMvc.perform(put("/api/auth/avatar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"avatar\":\"" + AVATAR_PNG + "\"}")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        assertThat(me(token).get("avatar").asText()).isEqualTo(AVATAR_PNG);
    }

    @Test
    void deleteAvatar_204EEavatarScompareDaMe() throws Exception {
        String token = login("admin", "admin");
        mockMvc.perform(put("/api/auth/avatar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"avatar\":\"" + AVATAR_PNG + "\"}")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(delete("/api/auth/avatar")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        assertThat(me(token).get("avatar").isNull()).isTrue();
    }

    @Test
    void putAvatar_tipoNonSupportato_400() throws Exception {
        String token = login("admin", "admin");

        mockMvc.perform(put("/api/auth/avatar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"avatar\":\"data:image/svg+xml;base64,PHN2Zz48L3N2Zz4=\"}")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(
                        "Avatar non valido: deve essere un'immagine PNG, JPEG, WebP o GIF"));
    }

    @Test
    void putAvatar_dimensioneOltre256KB_400() throws Exception {
        String token = login("admin", "admin");
        String payload = "{\"avatar\":\"data:image/png;base64," + "A".repeat(350_000) + "\"}";

        mockMvc.perform(put("/api/auth/avatar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Avatar non valido: dimensione massima 256 KB"));
    }

    @Test
    void putAvatar_bodyVuoto_400BeanValidation() throws Exception {
        String token = login("admin", "admin");

        mockMvc.perform(put("/api/auth/avatar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"avatar\":\"\"}")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void operatorPuoiImpostareIlProprioAvatar_204() throws Exception {
        String adminToken = login("admin", "admin");
        mockMvc.perform(post("/api/admin/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"op-av1\",\"password\":\"pw-av1\",\"role\":\"OPERATOR\"}")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isCreated());
        String operatorToken = login("op-av1", "pw-av1");

        mockMvc.perform(put("/api/auth/avatar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"avatar\":\"" + AVATAR_PNG + "\"}")
                        .header("Authorization", "Bearer " + operatorToken))
                .andExpect(status().isNoContent());

        assertThat(me(operatorToken).get("avatar").asText()).isEqualTo(AVATAR_PNG);
    }

    @Test
    void avatarSenzaToken_401() throws Exception {
        mockMvc.perform(put("/api/auth/avatar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"avatar\":\"" + AVATAR_PNG + "\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());
    }
}
