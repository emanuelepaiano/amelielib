package com.emanuelepaiano.amelielib.api;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * AM15 (TAG15.1): test di integrazione API per il CRUD dei tag (/api/tags) —
 * normalizzazione del nome in minuscolo, univocità case-insensitive (400),
 * arricchimento bookCount, delete 204/404.
 * Formato errori: {timestamp, status, error, message}.
 */
@SpringBootTest
@AutoConfigureMockMvc
class TagsApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    private static final AtomicLong UNIQUE = new AtomicLong();

    private String unique(String prefix) {
        return prefix + UNIQUE.incrementAndGet();
    }

    private long createTag(String name) throws Exception {
        String body = "{\"name\":\"" + name + "\"}";
        MvcResult result = mockMvc.perform(post("/api/tags").contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(result).get("id").asLong();
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    // ---- CRUD tag ----------------------------------------------------------

    @Test
    void tagsCrudFlow() throws Exception {
        String name = unique("fantasy");
        long id = createTag(name);

        // GET per ID: nome normalizzato in minuscolo, bookCount 0
        mockMvc.perform(get("/api/tags/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.name").value(name.toLowerCase()))
                .andExpect(jsonPath("$.bookCount").value(0));

        // update: rinomina (case-insensitive → minuscolo)
        String newName = unique("scienza");
        mockMvc.perform(put("/api/tags/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + newName + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value(newName.toLowerCase()));

        // delete: 204
        mockMvc.perform(delete("/api/tags/" + id))
                .andExpect(status().isNoContent());

        // dopo il delete: 404
        mockMvc.perform(get("/api/tags/" + id))
                .andExpect(status().isNotFound());
    }

    @Test
    void createTag_nomeDuplicato_lancia400() throws Exception {
        String name = unique("duplicato");
        createTag(name);

        // stesso nome con casing diverso → 400 (univocità case-insensitive)
        mockMvc.perform(post("/api/tags").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name.toUpperCase() + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("esiste già")));
    }

    @Test
    void createTag_nomeVuoto_lancia400() throws Exception {
        mockMvc.perform(post("/api/tags").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getTag_inesistente_lancia404() throws Exception {
        mockMvc.perform(get("/api/tags/999999"))
                .andExpect(status().isNotFound());
    }

    @Test
    void updateTag_inesistente_lancia404() throws Exception {
        mockMvc.perform(put("/api/tags/999999").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"x\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void updateTag_nomeGiàUsatoDaAltro_lancia400() throws Exception {
        long id1 = createTag(unique("taga"));
        long id2 = createTag(unique("tagb"));

        // rinomina id2 con il nome di id1 → 400
        String name1 = readJson(mockMvc.perform(get("/api/tags/" + id1))
                .andExpect(status().isOk()).andReturn()).get("name").asText();
        mockMvc.perform(put("/api/tags/" + id2).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name1 + "\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void deleteTag_inesistente_lancia404() throws Exception {
        mockMvc.perform(delete("/api/tags/999999"))
                .andExpect(status().isNotFound());
    }

    // ---- elenco paginato con filtro q --------------------------------------

    @Test
    void listTags_conFiltroQ_eBookCount() throws Exception {
        String name = unique("romanzo");
        long id = createTag(name);

        // q case-insensitive (query minuscola)
        MvcResult byName = mockMvc.perform(get("/api/tags?q=" + name.toLowerCase()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode page = readJson(byName);
        assertThat(page.get("totalElements").asInt()).isEqualTo(1);
        assertThat(page.get("content").get(0).get("id").asLong()).isEqualTo(id);
        assertThat(page.get("content").get(0).get("bookCount").asInt()).isZero();

        // nessun match → pagina vuota
        MvcResult noMatch = mockMvc.perform(get("/api/tags?q=zznope" + UNIQUE.incrementAndGet()))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(readJson(noMatch).get("totalElements").asInt()).isZero();
    }
}
