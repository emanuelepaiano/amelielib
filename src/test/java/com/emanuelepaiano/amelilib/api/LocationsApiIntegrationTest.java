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
 * AM7 (TAM7.3): test di integrazione API per il CRUD posizioni
 * (/api/locations) e l'effetto sui libri (locationId/locationName, filtro).
 * Formato errori: {timestamp, status, error, message}.
 */
@SpringBootTest
@AutoConfigureMockMvc
class LocationsApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    private static final AtomicLong UNIQUE = new AtomicLong();

    private String unique(String prefix) {
        return prefix + UNIQUE.incrementAndGet();
    }

    private long createLocation(String name, String corridor) throws Exception {
        String body = "{\"name\":\"" + name + "\""
                + (corridor != null ? ",\"corridor\":\"" + corridor + "\"" : "") + "}";
        MvcResult result = mockMvc.perform(post("/api/locations").contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(result).get("id").asLong();
    }

    private long createBookWithLocation(String title, Long locationId) throws Exception {
        String body = "{\"title\":\"" + title + "\",\"author\":\"Autori Vari\",\"status\":\"AVAILABLE\""
                + (locationId != null ? ",\"locationId\":" + locationId : "") + "}";
        MvcResult result = mockMvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(result).get("id").asLong();
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    // ---- CRUD posizioni ----------------------------------------------------------

    @Test
    void locationsCrudFlow() throws Exception {
        String name = unique("Scaffale");
        long id = createLocation(name, "Corridoio A");

        mockMvc.perform(get("/api/locations/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.name").value(name))
                .andExpect(jsonPath("$.corridor").value("Corridoio A"))
                .andExpect(jsonPath("$.display").value("Corridoio A · " + name));

        // update: cambia nome, rimuove il corridio
        mockMvc.perform(put("/api/locations/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ripiano 2\",\"corridor\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Ripiano 2"))
                .andExpect(jsonPath("$.corridor").isEmpty())
                .andExpect(jsonPath("$.display").value("Ripiano 2"));

        // delete
        mockMvc.perform(delete("/api/locations/" + id))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/locations/" + id))
                .andExpect(status().isNotFound());
    }

    @Test
    void locationDeleteConLibriPosizionati_400() throws Exception {
        long locationId = createLocation(unique("Scaffale"), null);
        createBookWithLocation(unique("Dune"), locationId);

        mockMvc.perform(delete("/api/locations/" + locationId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Impossibile eliminare la posizione con ID " + locationId + ": ci sono libri posizionati."));
    }

    @Test
    void locationSenzaNome_400BeanValidation() throws Exception {
        mockMvc.perform(post("/api/locations").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void posizioneInesistente_404() throws Exception {
        mockMvc.perform(get("/api/locations/999999"))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/locations/999999")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/locations/999999"))
                .andExpect(status().isNotFound());
    }

    // ---- Libri con/senza posizione ------------------------------------------------

    @Test
    void bookConPosizione_restituisceLocationIdENomeComposto() throws Exception {
        String locName = unique("Scaffale 3");
        long locationId = createLocation(locName, "Corridoio A");
        long bookId = createBookWithLocation(unique("Dune"), locationId);

        mockMvc.perform(get("/api/books/" + bookId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locationId").value(locationId))
                .andExpect(jsonPath("$.locationName").value("Corridoio A · " + locName));
    }

    @Test
    void bookSenzaPosizione_locationNameNull() throws Exception {
        long bookId = createBookWithLocation(unique("Dune"), null);

        mockMvc.perform(get("/api/books/" + bookId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locationId").isEmpty())
                .andExpect(jsonPath("$.locationName").isEmpty());
    }

    @Test
    void bookConPosizioneInesistente_400() throws Exception {
        mockMvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"X\",\"author\":\"Y\",\"status\":\"AVAILABLE\",\"locationId\":999999}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("La posizione con ID 999999 non esiste."));
    }

    @Test
    void bookUpdateCambiaPosizione() throws Exception {
        long oldId = createLocation(unique("Scaffale A"), null);
        String newName = unique("Scaffale B");
        long newId = createLocation(newName, "Corridoio B");
        long bookId = createBookWithLocation(unique("Dune"), oldId);

        mockMvc.perform(put("/api/books/" + bookId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Dune\",\"author\":\"Autori Vari\",\"status\":\"AVAILABLE\",\"locationId\":" + newId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locationId").value(newId))
                .andExpect(jsonPath("$.locationName").value("Corridoio B · " + newName));

        // l'update senza locationId rimuove la posizione
        mockMvc.perform(put("/api/books/" + bookId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Dune\",\"author\":\"Autori Vari\",\"status\":\"AVAILABLE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locationId").isEmpty());
    }

    // ---- Filtro GET /api/books?locationId= -----------------------------------------

    @Test
    void booksFiltratiPerPosizione() throws Exception {
        long loc1 = createLocation(unique("Scaffale 1"), null);
        long loc2 = createLocation(unique("Scaffale 2"), null);
        long book1 = createBookWithLocation(unique("Dune"), loc1);
        createBookWithLocation(unique("Dune Messiah"), loc2);
        createBookWithLocation(unique("Il Nome della Rosa"), null);

        MvcResult result = mockMvc.perform(get("/api/books?locationId=" + loc1))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode page = readJson(result);

        assertThat(page.get("totalElements").asInt()).isEqualTo(1);
        assertThat(page.get("content").get(0).get("id").asLong()).isEqualTo(book1);
        assertThat(page.get("content").get(0).get("locationName").asText()).contains("Scaffale 1");
    }

    @Test
    void positionsFilteredByQ_sullNomeEIlCorridio() throws Exception {
        // Termini di ricerca unici: il contesto in-memory è condiviso con gli altri
        // test, quindi il conteggio dei match deve dipendere solo da questi dati.
        String shelf = "Scaf" + UNIQUE.incrementAndGet();
        String corridor = "Corr" + UNIQUE.incrementAndGet();
        long id = createLocation(shelf, corridor);

        // q su nome (sottoset case-insensitive)
        MvcResult byName = mockMvc.perform(get("/api/locations?q=" + shelf))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode namePage = readJson(byName);
        assertThat(namePage.get("totalElements").asInt()).isEqualTo(1);
        assertThat(namePage.get("content").get(0).get("id").asLong()).isEqualTo(id);

        // q su corridio (case-insensitive: query minuscola)
        MvcResult byCorridor = mockMvc.perform(get("/api/locations?q=" + corridor.toLowerCase()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode corridorPage = readJson(byCorridor);
        assertThat(corridorPage.get("totalElements").asInt()).isEqualTo(1);
        assertThat(corridorPage.get("content").get(0).get("id").asLong()).isEqualTo(id);

        // nessun match → pagina vuota
        MvcResult noMatch = mockMvc.perform(get("/api/locations?q=zznope" + UNIQUE.incrementAndGet()))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(readJson(noMatch).get("totalElements").asInt()).isZero();
    }
}
