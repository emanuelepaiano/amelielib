package com.emanuelepaiano.amelielib.api;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T3.4: test di integrazione API (@SpringBootTest + MockMvc) — un percorso per
 * endpoint: 200/201, 400, 404 con i body JSON attesi (formato
 * {timestamp, status, error, message} per gli errori).
 */
@SpringBootTest
@AutoConfigureMockMvc
class LibraryApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    private static final LocalDate TODAY = LocalDate.now();
    private static final java.util.concurrent.atomic.AtomicLong UNIQUE = new java.util.concurrent.atomic.AtomicLong();

    /** Suffix univoco per test: evita collisioni con lo stato condiviso nel DB H2. */
    private String unique(String prefix) {
        return prefix + UNIQUE.incrementAndGet();
    }

    // ---- helper -----------------------------------------------------------------

    private long createBook(String title, String status) throws Exception {
        return createBook(title, status, null);
    }

    // FE8: variante con language opzionale
    private long createBook(String title, String status, String language) throws Exception {
        String body = "{\"title\":\"" + title + "\",\"author\":\"Autori Vari\",\"status\":\"" + status + "\""
                + (language != null ? ",\"language\":\"" + language + "\"" : "")
                + "}";
        MvcResult result = mockMvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapperId(result);
    }

    // AM6: variante con genere e/o descrizione (status sempre AVAILABLE)
    private long createBookWithGenre(String title, String genre, String description) throws Exception {
        String body = "{\"title\":\"" + title + "\",\"author\":\"Autori Vari\",\"status\":\"AVAILABLE\""
                + (genre != null ? ",\"genre\":\"" + genre + "\"" : "")
                + (description != null ? ",\"description\":\"" + description + "\"" : "")
                + "}";
        MvcResult result = mockMvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapperId(result);
    }

    // AM8: variante con posizione (status sempre AVAILABLE)
    private long createBookWithLocation(String title, long locationId) throws Exception {
        String body = "{\"title\":\"" + title + "\",\"author\":\"Autori Vari\",\"status\":\"AVAILABLE\",\"locationId\":" + locationId + "}";
        MvcResult result = mockMvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapperId(result);
    }

    private long createMember(String firstName, String lastName, Boolean active) throws Exception {
        // email sempre valida: il nome può contenere spazi
        String email = "e" + UNIQUE.incrementAndGet() + "@example.com";
        String body = active == null
                ? "{\"firstName\":\"" + firstName + "\",\"lastName\":\"" + lastName + "\",\"email\":\"" + email + "\"}"
                : "{\"firstName\":\"" + firstName + "\",\"lastName\":\"" + lastName + "\",\"email\":\"" + email + "\",\"active\":" + active + "}";
        MvcResult result = mockMvc.perform(post("/api/members").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapperId(result);
    }

    private long createLoan(long bookId, long memberId, LocalDate checkoutDate, LocalDate dueDate) throws Exception {
        String body = "{\"bookId\":" + bookId + ",\"memberId\":" + memberId
                + (checkoutDate != null ? ",\"checkoutDate\":\"" + checkoutDate + "\"" : "")
                + (dueDate != null ? ",\"dueDate\":\"" + dueDate + "\"" : "")
                + "}";
        MvcResult result = mockMvc.perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapperId(result);
    }

    private long objectMapperId(MvcResult result) throws Exception {
        JsonNode node = readJson(result);
        return node.get("id").asLong();
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        return mapper.readTree(result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    }

    private JsonNode getJson(String url) throws Exception {
        MvcResult result = mockMvc.perform(get(url)).andExpect(status().isOk()).andReturn();
        return readJson(result);
    }

    // ---- Books -------------------------------------------------------------------

    @Test
    void booksCrudFlow() throws Exception {
        long id = createBook("Il Nome della Rosa", "AVAILABLE");

        mockMvc.perform(get("/api/books/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Il Nome della Rosa"))
                .andExpect(jsonPath("$.status").value("AVAILABLE"));

        // FE8: update con language
        mockMvc.perform(put("/api/books/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Il Nome della Rosa (edit)\",\"author\":\"Umberto Eco\",\"status\":\"AVAILABLE\",\"language\":\"Italiano\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Il Nome della Rosa (edit)"))
                .andExpect(jsonPath("$.author").value("Umberto Eco"))
                .andExpect(jsonPath("$.language").value("Italiano"));

        mockMvc.perform(delete("/api/books/" + id)).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/books/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void booksListFilteringAndPagination() throws Exception {
        // token univoco per test: gli asserzioni restano corrette anche con stato condiviso nel DB
        String u = unique("T");
        createBook(u + " Dune", "AVAILABLE");
        createBook(u + " Dune2", "CHECKED_OUT");
        createBook(u + " Solo", "AVAILABLE");

        // filtro per titolo (sottoset, case-insensitive)
        JsonNode filtered = getJson("/api/books?title=" + u);
        assertThat(filtered.get("totalElements").asInt()).isEqualTo(3);

        // filtro combinato titolo + stato
        JsonNode byStatus = getJson("/api/books?title=" + u + "&status=CHECKED_OUT");
        assertThat(byStatus.get("totalElements").asInt()).isEqualTo(1);
        assertThat(byStatus.get("content").get(0).get("title").asText()).isEqualTo(u + " Dune2");

        // filtro solo per stato: include almeno il libro creato qui
        // (size ampio: altri test della stessa esecuzione creano prestiti →
        //  altri libri CHECKED_OUT, il libro di questo test non è garantito in pagina 1)
        JsonNode onlyStatus = getJson("/api/books?status=CHECKED_OUT&size=100");
        List<String> titles = new java.util.ArrayList<>();
        onlyStatus.get("content").forEach(n -> titles.add(n.get("title").asText()));
        assertThat(titles).contains(u + " Dune2");

        // paginazione: la prima pagina rispetta il size
        JsonNode page0 = getJson("/api/books?page=0&size=2");
        assertThat(page0.get("size").asInt()).isEqualTo(2);
        assertThat(page0.get("numberOfElements").asInt()).isEqualTo(2);
        assertThat(page0.get("totalElements").asInt()).isGreaterThanOrEqualTo(3);
    }

    // ---- AM15 (TAG15.2): tag dei libri ----------------------------------------

    private long createTag(String name) throws Exception {
        String body = "{\"name\":\"" + name + "\"}";
        MvcResult result = mockMvc.perform(post("/api/tags").contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapperId(result);
    }

    private long createBookWithTags(String title, List<String> tags) throws Exception {
        StringBuilder tagsJson = new StringBuilder();
        for (String t : tags) {
            if (tagsJson.length() > 0) {
                tagsJson.append(",");
            }
            tagsJson.append("\"").append(t).append("\"");
        }
        String body = "{\"title\":\"" + title + "\",\"author\":\"Autori Vari\",\"status\":\"AVAILABLE\",\"tags\":[" + tagsJson + "]}";
        MvcResult result = mockMvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapperId(result);
    }

    @Test
    void booksWithTags_salvaETornaINomi() throws Exception {
        String u = unique("TAG");
        String tagName = u.toLowerCase();
        createTag(tagName);
        long bookId = createBookWithTags(u + " Libro", List.of(tagName));

        JsonNode book = getJson("/api/books/" + bookId);
        assertThat(book.get("tags").get(0).asText()).isEqualTo(tagName);
    }

    @Test
    void booksWithUnknownTag_risponde400() throws Exception {
        String u = unique("TAG");
        String body = "{\"title\":\"" + u + " Libro\",\"author\":\"Autori Vari\",\"status\":\"AVAILABLE\",\"tags\":[\"non-esistente-" + u + "\"]}";
        MvcResult result = mockMvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andReturn();
        JsonNode error = readJson(result);
        assertThat(error.get("message").asText()).contains("non esiste");
    }

    @Test
    void booksFilterByTag_filtraPerNomeEsatto() throws Exception {
        String u = unique("TAGF");
        String tagName = u.toLowerCase();
        createTag(tagName);
        long withTag = createBookWithTags(u + " ConTag", List.of(tagName));
        createBook(u + " SenzaTag", "AVAILABLE");

        JsonNode filtered = getJson("/api/books?tag=" + tagName);
        assertThat(filtered.get("totalElements").asInt()).isEqualTo(1);
        assertThat(filtered.get("content").get(0).get("id").asLong()).isEqualTo(withTag);
    }

    // AM15 (TAG15.2): la ricerca per titolo cerca anche nei nomi dei tag
    @Test
    void booksTitleSearchCercaAncheNeiTag() throws Exception {
        String u = unique("TAGT");
        String tagName = u.toLowerCase();
        createTag(tagName);
        // il titolo NON contiene il nome del tag: il match avviene solo via il tag
        long withTag = createBookWithTags("Titolo Neutro", List.of(tagName));

        JsonNode found = getJson("/api/books?title=" + tagName);
        assertThat(found.get("totalElements").asInt()).isEqualTo(1);
        assertThat(found.get("content").get(0).get("id").asLong()).isEqualTo(withTag);
    }

    // FE8 (TFE8.4): filtro language su GET /api/books (sottoset case-insensitive)
    @Test
    void booksFilterByLanguage_filtraPerSottosetInsensibileAlCase() throws Exception {
        String u = unique("L");
        createBook(u + " LibroA", "AVAILABLE", "Italiano");
        createBook(u + " LibroB", "AVAILABLE", "English");

        // sottoset case-insensitive: "ita" → solo "Italiano"
        JsonNode ita = getJson("/api/books?language=ita");
        assertThat(ita.get("totalElements").asInt()).isEqualTo(1);
        assertThat(ita.get("content").get(0).get("title").asText()).isEqualTo(u + " LibroA");

        // nessun match → pagina vuota
        JsonNode none = getJson("/api/books?language=francese");
        assertThat(none.get("totalElements").asInt()).isZero();

        // combinato con il filtro title
        JsonNode both = getJson("/api/books?title=" + u + "&language=eng");
        assertThat(both.get("totalElements").asInt()).isEqualTo(1);
        assertThat(both.get("content").get(0).get("title").asText()).isEqualTo(u + " LibroB");
    }

    // AM6 (TAM6.3): filtro genre su GET /api/books (sottoset case-insensitive)
    @Test
    void booksFilterByGenre_filtraPerSottosetInsensibileAlCase() throws Exception {
        String u = unique("G");
        createBookWithGenre(u + " LibroA", "Fantasy", null);
        createBookWithGenre(u + " LibroB", "Fantascienza", null);
        createBookWithGenre(u + " LibroC", "Romanzo", null);

        // sottoset case-insensitive: "fanta" → Fantasy + Fantascienza
        JsonNode fanta = getJson("/api/books?genre=fanta");
        assertThat(fanta.get("totalElements").asInt()).isEqualTo(2);

        // case-insensitive: "FANTASY" → solo Fantasy
        JsonNode upper = getJson("/api/books?genre=FANTASY");
        assertThat(upper.get("totalElements").asInt()).isEqualTo(1);
        assertThat(upper.get("content").get(0).get("title").asText()).isEqualTo(u + " LibroA");

        // nessun match → pagina vuota
        JsonNode none = getJson("/api/books?genre=poesia");
        assertThat(none.get("totalElements").asInt()).isZero();

        // combinato con il filtro title
        JsonNode both = getJson("/api/books?title=" + u + "&genre=rom");
        assertThat(both.get("totalElements").asInt()).isEqualTo(1);
        assertThat(both.get("content").get(0).get("title").asText()).isEqualTo(u + " LibroC");
    }

    // AM6 (TAM6.3): descrizione nel CRUD (create → read → update)
    @Test
    void booksCrudFlowConDescrizione() throws Exception {
        long id = createBookWithGenre("Romanzo con descrizione", null, "Un riassunto del libro.");

        mockMvc.perform(get("/api/books/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Un riassunto del libro."));

        mockMvc.perform(put("/api/books/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Romanzo con descrizione (edit)\",\"author\":\"Autori Vari\",\"status\":\"AVAILABLE\",\"description\":\"Descrizione aggiornata.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Descrizione aggiornata."));

        mockMvc.perform(delete("/api/books/" + id)).andExpect(status().isNoContent());
    }

    // AM6 (TAM6.3): description oltre il limite (4000 caratteri) → 400 Bean Validation
    @Test
    void bookPostDescriptionOltreLimite_400() throws Exception {
        String longDesc = "a".repeat(4001);
        mockMvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"X\",\"author\":\"Y\",\"status\":\"AVAILABLE\",\"description\":\"" + longDesc + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("description")));
    }

    // AM6 (TAM6.3): ordinamento per genere (sort=genre,asc)
    @Test
    void booksSortByGenre_ritornaPagineOrdinate() throws Exception {
        String u = unique("S");
        createBookWithGenre(u + " Zeta", "Zanzibar", null);
        createBookWithGenre(u + " Alfa", "Avventura", null);

        JsonNode page = getJson("/api/books?title=" + u + "&sort=genre,asc");
        assertThat(page.get("totalElements").asInt()).isEqualTo(2);
        assertThat(page.get("content").get(0).get("title").asText()).isEqualTo(u + " Alfa");
        assertThat(page.get("content").get(1).get("title").asText()).isEqualTo(u + " Zeta");
    }

    // S48: il filtro title cerca anche nella descrizione (sottoset, case-insensitive)
    @Test
    void booksFilterByTitle_cercaAncheNellaDescrizione() throws Exception {
        String u = unique("TD");
        String term = u.toLowerCase() + "x"; // compare solo nella descrizione, non nei titoli
        createBookWithGenre("Libro A " + u, null, "Storia ambientata nel " + term + " del nord.");
        createBookWithGenre("Libro B " + u, null, null);

        // il termine compare solo nella descrizione di A
        JsonNode byDesc = getJson("/api/books?title=" + term);
        assertThat(byDesc.get("totalElements").asInt()).isEqualTo(1);
        assertThat(byDesc.get("content").get(0).get("title").asText()).isEqualTo("Libro A " + u);

        // case-insensitive sulla descrizione
        JsonNode upper = getJson("/api/books?title=" + term.toUpperCase());
        assertThat(upper.get("totalElements").asInt()).isEqualTo(1);
        assertThat(upper.get("content").get(0).get("title").asText()).isEqualTo("Libro A " + u);

        // nessun match → pagina vuota
        JsonNode none = getJson("/api/books?title=" + term + "zz");
        assertThat(none.get("totalElements").asInt()).isZero();
    }

    @Test
    void bookPostValidation400() throws Exception {
        mockMvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"author\":\"Senza Titolo\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("title")));
    }

    @Test
    void bookNotFound404() throws Exception {
        mockMvc.perform(get("/api/books/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Libro non trovato")));
    }

    // Fix S58: il guard blocca il delete con ANY prestito (anche RETURNED),
    // così il backup (AM5) non può mai contenere prestiti orfani
    @Test
    void bookDeleteGuard400ConPrestiti() throws Exception {
        long bookId = createBook("Dune", "AVAILABLE");
        long memberId = createMember("Mario", "Rossi", null);
        createLoan(bookId, memberId, null, null);

        mockMvc.perform(delete("/api/books/" + bookId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("prestiti associati")));

        // anche dopo il return il delete resta bloccato: la storia del prestito
        // non può essere orfana (GET /api/members/{id}/loans restituisce un array JSON)
        MvcResult loanResult = mockMvc.perform(get("/api/members/" + memberId + "/loans"))
                .andExpect(status().isOk()).andReturn();
        long loanId = readJson(loanResult).get(0).get("id").asLong();
        mockMvc.perform(post("/api/loans/" + loanId + "/return")).andExpect(status().isOk());

        mockMvc.perform(delete("/api/books/" + bookId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("prestiti associati")));
    }

    // ---- Members -------------------------------------------------------------------

    @Test
    void membersCrudFlow() throws Exception {
        long id = createMember("Mario", "Rossi", null);

        // default: attivo + data di registrazione di oggi
        JsonNode member = getJson("/api/members/" + id);
        assertThat(member.get("active").asBoolean()).isTrue();
        assertThat(member.get("registrationDate").asText()).isEqualTo(TODAY.toString());

        mockMvc.perform(put("/api/members/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Mariano\",\"lastName\":\"Rossi\",\"email\":\"mariano@example.com\",\"phone\":\"333\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Mariano"))
                .andExpect(jsonPath("$.phone").value("333"));

        mockMvc.perform(delete("/api/members/" + id)).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/members/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void membersListFiltering() throws Exception {
        // token univoco per test: nomi distinti da quelli creati dagli altri test
        String u = unique("U");
        createMember(u + " Mario", "Rossi", null);
        createMember(u + " Anna", "Neri", false);

        JsonNode byName = getJson("/api/members?firstName=" + u);
        assertThat(byName.get("totalElements").asInt()).isEqualTo(2);
        List<String> firstNames = new java.util.ArrayList<>();
        byName.get("content").forEach(n -> firstNames.add(n.get("firstName").asText()));
        assertThat(firstNames).contains(u + " Mario", u + " Anna");

        JsonNode inactive = getJson("/api/members?active=false");
        List<String> inactiveNames = new java.util.ArrayList<>();
        inactive.get("content").forEach(n -> inactiveNames.add(n.get("firstName").asText()));
        assertThat(inactiveNames).contains(u + " Anna");
    }

    // S48: indirizzo di domicilio (opzionale) + flag `active` modificabile via PUT
    @Test
    void membersConIndirizzoEToggleActive_crudCompleto() throws Exception {
        String email = "e" + UNIQUE.incrementAndGet() + "@example.com";

        // create con indirizzo: i campi compaiono nella risposta, `active` default true
        MvcResult created = mockMvc.perform(post("/api/members").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Lucia\",\"lastName\":\"Bianchi\",\"email\":\"" + email + "\"," +
                                "\"street\":\"Via Roma 1\",\"zipCode\":\"00100\",\"city\":\"Roma\",\"province\":\"RM\"}"))
                .andExpect(status().isCreated()).andReturn();
        long id = objectMapperId(created);
        JsonNode node = readJson(created);
        assertThat(node.get("street").asText()).isEqualTo("Via Roma 1");
        assertThat(node.get("zipCode").asText()).isEqualTo("00100");
        assertThat(node.get("city").asText()).isEqualTo("Roma");
        assertThat(node.get("province").asText()).isEqualTo("RM");
        assertThat(node.get("active").asBoolean()).isTrue();

        // PUT: aggiorna l'indirizzo e disattiva l'iscritto
        mockMvc.perform(put("/api/members/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Lucia\",\"lastName\":\"Bianchi\",\"email\":\"" + email + "\"," +
                                "\"street\":\"Via Torino 5\",\"zipCode\":\"10100\",\"city\":\"Torino\",\"province\":\"TO\",\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.street").value("Via Torino 5"))
                .andExpect(jsonPath("$.city").value("Torino"))
                .andExpect(jsonPath("$.active").value(false));

        // PUT senza `active` → lo stato resta invariato
        mockMvc.perform(put("/api/members/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Lucia\",\"lastName\":\"Bianchi\",\"email\":\"" + email + "\"," +
                                "\"street\":\"Via Torino 5\",\"zipCode\":\"10100\",\"city\":\"Torino\",\"province\":\"TO\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.street").value("Via Torino 5"))
                .andExpect(jsonPath("$.active").value(false));

        // riattiva e rimuove l'indirizzo (null → campi svuotati)
        MvcResult cleared = mockMvc.perform(put("/api/members/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Lucia\",\"lastName\":\"Bianchi\",\"email\":\"" + email + "\"," +
                                "\"street\":null,\"zipCode\":null,\"city\":null,\"province\":null,\"active\":true}"))
                .andExpect(status().isOk()).andReturn();
        JsonNode finalNode = readJson(cleared);
        assertThat(finalNode.get("active").asBoolean()).isTrue();
        assertThat(finalNode.get("street").isNull()).isTrue();
        assertThat(finalNode.get("city").isNull()).isTrue();

        mockMvc.perform(delete("/api/members/" + id)).andExpect(status().isNoContent());
    }

    @Test
    void memberPostValidation400() throws Exception {
        mockMvc.perform(post("/api/members").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"A\",\"lastName\":\"B\",\"email\":\"non-è-una-email\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("email")));
    }

    // Fix S58: il guard blocca il delete con ANY prestito (anche RETURNED),
    // così il backup (AM5) non può mai contenere prestiti orfani
    @Test
    void memberDeleteGuard400ConPrestiti() throws Exception {
        long bookId = createBook("Dune", "AVAILABLE");
        long memberId = createMember("Mario", "Rossi", null);
        createLoan(bookId, memberId, null, null);

        mockMvc.perform(delete("/api/members/" + memberId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("prestiti associati")));

        // anche dopo il return il delete resta bloccato: la storia del prestito
        // non può essere orfana
        JsonNode loans = getJson("/api/members/" + memberId + "/loans");
        long loanId = loans.get(0).get("id").asLong();
        mockMvc.perform(post("/api/loans/" + loanId + "/return")).andExpect(status().isOk());
        mockMvc.perform(delete("/api/members/" + memberId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("prestiti associati")));
    }

    @Test
    void memberLoansEndpointRitornaPrestitiEnriched() throws Exception {
        long bookId = createBook("Dune", "AVAILABLE");
        long memberId = createMember("Mario", "Rossi", null);
        createLoan(bookId, memberId, null, null);

        JsonNode loans = getJson("/api/members/" + memberId + "/loans");
        assertThat(loans.size()).isEqualTo(1);
        assertThat(loans.get(0).get("bookTitle").asText()).isEqualTo("Dune");
        // UX3: l'ID dell'iscritto è esposto per il dettaglio (popup informazioni)
        assertThat(loans.get(0).get("memberId").asLong()).isEqualTo(memberId);
        assertThat(loans.get(0).get("memberName").asText()).isEqualTo("Mario Rossi");
    }

    // ---- Loans -------------------------------------------------------------------

    @Test
    void loanCheckoutReturnE2E_sincronizzaStati() throws Exception {
        // Scenario M2: libro -> iscritto -> check-out -> return, stato verificato a ogni passo
        long bookId = createBook("Dune", "AVAILABLE");
        long memberId = createMember("Mario", "Rossi", null);

        MvcResult checkout = mockMvc.perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":" + bookId + ",\"memberId\":" + memberId + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.bookTitle").value("Dune"))
                .andExpect(jsonPath("$.memberName").value("Mario Rossi"))
                .andReturn();
        long loanId = objectMapperId(checkout);

        // default date: checkout oggi, dueDate +14
        JsonNode loan = getJson("/api/loans/" + loanId);
        assertThat(loan.get("checkoutDate").asText()).isEqualTo(TODAY.toString());
        assertThat(loan.get("dueDate").asText()).isEqualTo(TODAY.plusDays(14).toString());
        assertThat(loan.get("overdue").asBoolean()).isFalse();
        // UX3: l'ID dell'iscritto è esposto per il dettaglio (popup informazioni)
        assertThat(loan.get("memberId").asLong()).isEqualTo(memberId);

        // il libro passa a CHECKED_OUT
        JsonNode book = getJson("/api/books/" + bookId);
        assertThat(book.get("status").asText()).isEqualTo("CHECKED_OUT");

        // return: il libro torna ad AVAILABLE
        mockMvc.perform(post("/api/loans/" + loanId + "/return"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RETURNED"))
                .andExpect(jsonPath("$.returnDate").value(TODAY.toString()));

        book = getJson("/api/books/" + bookId);
        assertThat(book.get("status").asText()).isEqualTo("AVAILABLE");
    }

    @Test
    void loanCheckoutConflittiEValidazioni() throws Exception {
        long bookId = createBook("Dune", "AVAILABLE");
        long memberId = createMember("Mario", "Rossi", null);
        long inactiveId = createMember("Luca", "Verdi", false);
        createLoan(bookId, memberId, null, null);

        // tutte le copie già in prestito -> 400 (FE7: messaggio basato sulle copie)
        mockMvc.perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":" + bookId + ",\"memberId\":" + memberId + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("non ha copie disponibili")));

        // iscritto inattivo -> 400
        long book2 = createBook("Dune 2", "AVAILABLE");
        mockMvc.perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":" + book2 + ",\"memberId\":" + inactiveId + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("non è attivo")));

        // libro inesistente -> 404
        mockMvc.perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":999999,\"memberId\":" + memberId + "}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        // iscritto inesistente -> 404
        mockMvc.perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":" + book2 + ",\"memberId\":999999}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void loanDoppioReturn400() throws Exception {
        long bookId = createBook("Dune", "AVAILABLE");
        long memberId = createMember("Mario", "Rossi", null);
        long loanId = createLoan(bookId, memberId, null, null);

        mockMvc.perform(post("/api/loans/" + loanId + "/return")).andExpect(status().isOk());
        mockMvc.perform(post("/api/loans/" + loanId + "/return"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void loansListOverdueFilter() throws Exception {
        long bookId = createBook("Dune", "AVAILABLE");
        long memberId = createMember("Mario", "Rossi", null);
        // prestito con scadenza nel passato -> overdue
        long overdueLoanId = createLoan(bookId, memberId, TODAY.minusDays(10), TODAY.minusDays(1));

        JsonNode loan = getJson("/api/loans/" + overdueLoanId);
        assertThat(loan.get("overdue").asBoolean()).isTrue();

        // filtro overdue=true restituisce solo i prestiti scaduti PENDING
        JsonNode overdue = getJson("/api/loans?status=PENDING&overdue=true");
        assertThat(overdue.get("totalElements").asInt()).isGreaterThanOrEqualTo(1);
        for (JsonNode item : overdue.get("content")) {
            assertThat(item.get("overdue").asBoolean()).isTrue();
            assertThat(item.get("status").asText()).isEqualTo("PENDING");
        }
    }

    @Test
    void loansListQuerySearchPerLibroEIscritto() throws Exception {
        // FE5 (S17): q = sottoset case-insensitive su titolo/autore del libro o nome/cognome dell'iscritto
        String u = unique("LQ");
        long bookId = createBook(u + " Mille Notti", "AVAILABLE");
        long memberId = createMember(u + " Fatima", u + " Ali", null);
        long otherBookId = createBook(u + " Altro", "AVAILABLE");
        long otherMemberId = createMember(u + " Bruno", u + " Corti", null);
        createLoan(bookId, memberId, null, null);
        createLoan(otherBookId, otherMemberId, null, null);

        // (i query param con spazi passano via .param: MockMvc non decodifica le URL string)
        JsonNode byBook = readJson(mockMvc.perform(get("/api/loans").param("q", u + " Mille"))
                .andExpect(status().isOk()).andReturn());
        assertThat(byBook.get("totalElements").asInt()).isEqualTo(1);
        assertThat(byBook.get("content").get(0).get("bookTitle").asText()).isEqualTo(u + " Mille Notti");

        // ricerca per nome dell'iscritto
        JsonNode byFirstName = readJson(mockMvc.perform(get("/api/loans").param("q", u + " Fatima"))
                .andExpect(status().isOk()).andReturn());
        assertThat(byFirstName.get("totalElements").asInt()).isEqualTo(1);
        assertThat(byFirstName.get("content").get(0).get("memberName").asText()).isEqualTo(u + " Fatima " + u + " Ali");

        // ricerca per cognome dell'iscritto (case-insensitive)
        JsonNode byLastName = readJson(mockMvc.perform(get("/api/loans").param("q", u + " CORTI"))
                .andExpect(status().isOk()).andReturn());
        assertThat(byLastName.get("totalElements").asInt()).isEqualTo(1);
        assertThat(byLastName.get("content").get(0).get("bookTitle").asText()).isEqualTo(u + " Altro");

        // combinato con il filtro status
        JsonNode withStatus = readJson(mockMvc.perform(get("/api/loans")
                        .param("q", u + " Mille").param("status", "PENDING"))
                .andExpect(status().isOk()).andReturn());
        assertThat(withStatus.get("totalElements").asInt()).isEqualTo(1);

        // nessuna corrispondenza: pagina vuota
        JsonNode none = readJson(mockMvc.perform(get("/api/loans").param("q", u + " Nessuno"))
                .andExpect(status().isOk()).andReturn());
        assertThat(none.get("totalElements").asInt()).isZero();
        assertThat(none.get("content").size()).isZero();
    }

    @Test
    void loansInvalidStatusParam400() throws Exception {
        mockMvc.perform(get("/api/loans?status=FOO"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("status")));
    }

    // ---- FE7 (TFE7.4): copie per libro ----------------------------------------

    @Test
    void bookCopiesE2E_doppiaConsegnaETerzoBloccato() throws Exception {
        // libro con 2 copie: due check-out simultanei, il terzo è bloccato
        long bookId = createBookWithCopies("Copie Doppie", 2);
        long m1 = createMember("Anna", "Ferre", null);
        long m2 = createMember("Bruno", "Galli", null);

        long loan1 = createLoan(bookId, m1, null, null);
        // la prima copia va in prestito: il libro resta AVAILABLE
        JsonNode book = getJson("/api/books/" + bookId);
        assertThat(book.get("status").asText()).isEqualTo("AVAILABLE");
        assertThat(book.get("copies").asInt()).isEqualTo(2);
        assertThat(book.get("availableCopies").asInt()).isEqualTo(1);

        long loan2 = createLoan(bookId, m2, null, null);
        book = getJson("/api/books/" + bookId);
        assertThat(book.get("status").asText()).isEqualTo("CHECKED_OUT");
        assertThat(book.get("availableCopies").asInt()).isZero();

        // terzo check-out: nessuna copia disponibile -> 400
        mockMvc.perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":" + bookId + ",\"memberId\":" + m1 + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("non ha copie disponibili")));

        // il return di un prestito libera una copia
        mockMvc.perform(post("/api/loans/" + loan2 + "/return")).andExpect(status().isOk());
        book = getJson("/api/books/" + bookId);
        assertThat(book.get("status").asText()).isEqualTo("AVAILABLE");
        assertThat(book.get("availableCopies").asInt()).isEqualTo(1);

        // la copia liberata può essere prestata a un altro iscritto
        MvcResult third = mockMvc.perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":" + bookId + ",\"memberId\":" + m2 + "}"))
                .andExpect(status().isCreated())
                .andReturn();
        long loan3 = objectMapperId(third);

        // cleanup
        mockMvc.perform(post("/api/loans/" + loan3 + "/return")).andExpect(status().isOk());
        mockMvc.perform(post("/api/loans/" + loan1 + "/return")).andExpect(status().isOk());
    }

    @Test
    void bookCopiesMinimoUno400() throws Exception {
        // validazione Bean: copies < 1 → 400
        mockMvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"No copie\",\"author\":\"X\",\"copies\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("copies")));
    }

    private long createBookWithCopies(String title, int copies) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + title + "\",\"author\":\"Autori Vari\",\"status\":\"AVAILABLE\",\"copies\":" + copies + "}"))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapperId(result);
    }

    // ---- FE6 (TFE6.3): sort per colonna ----------------------------------------

    @Test
    void booksSortByTitle_ritornaPagineOrdinate() throws Exception {
        String u = unique("BS");
        createBook(u + " Gamma", "AVAILABLE");
        createBook(u + " Alfa", "AVAILABLE");
        createBook(u + " Beta", "AVAILABLE");

        JsonNode desc = getJson("/api/books?title=" + u + "&sort=title,desc");
        assertThat(desc.get("totalElements").asInt()).isEqualTo(3);
        assertThat(desc.get("content").get(0).get("title").asText()).isEqualTo(u + " Gamma");
        assertThat(desc.get("content").get(1).get("title").asText()).isEqualTo(u + " Beta");
        assertThat(desc.get("content").get(2).get("title").asText()).isEqualTo(u + " Alfa");

        // senza direzione esplicita: default asc
        JsonNode asc = getJson("/api/books?title=" + u + "&sort=title");
        assertThat(asc.get("content").get(0).get("title").asText()).isEqualTo(u + " Alfa");
    }

    @Test
    void membersSortByLastName_ritornaPagineOrdinate() throws Exception {
        String u = unique("MS");
        createMember("A", u + " Zeta", null);
        createMember("B", u + " Alpha", null);
        createMember("C", u + " Middle", null);

        JsonNode page = getJson("/api/members?lastName=" + u + "&sort=lastName,asc");
        assertThat(page.get("totalElements").asInt()).isEqualTo(3);
        assertThat(page.get("content").get(0).get("lastName").asText()).isEqualTo(u + " Alpha");
        assertThat(page.get("content").get(1).get("lastName").asText()).isEqualTo(u + " Middle");
        assertThat(page.get("content").get(2).get("lastName").asText()).isEqualTo(u + " Zeta");
    }

    @Test
    void loansSortByDueDate_ritornaPagineOrdinate() throws Exception {
        String u = unique("LS");
        long m1 = createMember(u + " M1", "Rossi", null);
        long m2 = createMember(u + " M2", "Rossi", null);
        long b1 = createBook(u + " Libro1", "AVAILABLE");
        long b2 = createBook(u + " Libro2", "AVAILABLE");
        long earlyId = createLoan(b1, m1, TODAY.minusDays(30), TODAY.minusDays(20));
        long lateId = createLoan(b2, m2, TODAY.minusDays(30), TODAY.plusDays(20));

        JsonNode page = getJson("/api/loans?status=PENDING&size=200&sort=dueDate,asc");
        List<Long> ids = new java.util.ArrayList<>();
        page.get("content").forEach(n -> ids.add(n.get("id").asLong()));
        assertThat(ids).contains(earlyId, lateId);
        assertThat(ids.indexOf(earlyId)).isLessThan(ids.indexOf(lateId));
    }

    @Test
    void booksSortCampoInvalido400() throws Exception {
        mockMvc.perform(get("/api/books?sort=isbn,asc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("isbn")));
    }

    @Test
    void loansSortDirezioneInvalida400() throws Exception {
        mockMvc.perform(get("/api/loans?sort=dueDate,mega"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("asc")));
    }

    @Test
    void loansAliasDeprecatoRimosso() throws Exception {
        // T5.4: l'alias GET /api/loans/member/{name} è stato rimosso in M5
        // → 404 JSON (NoResourceFoundException gestita dall'handler globale)
        mockMvc.perform(get("/api/loans/member/Rossi"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void loanNotFound404() throws Exception {
        mockMvc.perform(get("/api/loans/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Prestito non trovato")));
    }

    // TAM2.5/TAM2.6: guard ultimo Administrator nella suite ermetica (auth
    // disabilitata, nessun utente corrente nella request): la retrogradazione
    // dell'unico ADMIN → 400 e il ruolo resta ADMIN
    @Test
    void demoteLastAdminConAuthDisabilitata_400() throws Exception {
        JsonNode page = getJson("/api/admin/users?q=admin");
        long adminId = page.get("content").get(0).get("id").asLong();

        mockMvc.perform(put("/api/admin/users/" + adminId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"OPERATOR\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("L'ultimo Administrator non può essere retrogradato"));

        JsonNode after = getJson("/api/admin/users?q=admin");
        assertThat(after.get("content").get(0).get("role").asText()).isEqualTo("ADMIN");
    }

    // ---- LE1: estensione del prestito (POST /api/loans/{id}/extend) ----

    @Test
    void extend_prestitoAttivo_200ConNuovaScadenza() throws Exception {
        long bookId = createBook(unique("E1"), "AVAILABLE");
        long memberId = createMember("Ester", "Esteso", null);
        long loanId = createLoan(bookId, memberId, TODAY, TODAY.plusDays(14));

        mockMvc.perform(post("/api/loans/" + loanId + "/extend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dueDate\":\"" + TODAY.plusDays(21) + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dueDate").value(TODAY.plusDays(21).toString()))
                .andExpect(jsonPath("$.status").value("PENDING"));

        JsonNode loan = getJson("/api/loans/" + loanId);
        assertThat(loan.get("dueDate").asText()).isEqualTo(TODAY.plusDays(21).toString());
        assertThat(loan.get("overdue").asBoolean()).isFalse();
    }

    @Test
    void extend_prestitoGiàRestituito_400() throws Exception {
        long bookId = createBook(unique("E2"), "AVAILABLE");
        long memberId = createMember("Ester", "Ritorno", null);
        long loanId = createLoan(bookId, memberId, TODAY, TODAY.plusDays(14));
        mockMvc.perform(post("/api/loans/" + loanId + "/return")).andExpect(status().isOk());

        mockMvc.perform(post("/api/loans/" + loanId + "/extend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dueDate\":\"" + TODAY.plusDays(30) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        "Solo i prestiti attivi (in attesa di restituzione) possono essere estesi."));
    }

    @Test
    void extend_prestitoScaduto_400() throws Exception {
        long bookId = createBook(unique("E3"), "AVAILABLE");
        long memberId = createMember("Ester", "Scaduta", null);
        long loanId = createLoan(bookId, memberId, TODAY.minusDays(30), TODAY.minusDays(16));

        mockMvc.perform(post("/api/loans/" + loanId + "/extend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dueDate\":\"" + TODAY.plusDays(5) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Non è possibile estendere un prestito già scaduto."));
    }

    @Test
    void extend_conNuovaDataNonSuccessiva_400() throws Exception {
        long bookId = createBook(unique("E4"), "AVAILABLE");
        long memberId = createMember("Ester", "Brevi", null);
        long loanId = createLoan(bookId, memberId, TODAY, TODAY.plusDays(14));

        // stessa data → 400
        mockMvc.perform(post("/api/loans/" + loanId + "/extend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dueDate\":\"" + TODAY.plusDays(14) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        "La nuova data di scadenza deve essere successiva a quella attuale."));

        // data precedente → 400
        mockMvc.perform(post("/api/loans/" + loanId + "/extend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dueDate\":\"" + TODAY.plusDays(7) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        "La nuova data di scadenza deve essere successiva a quella attuale."));
    }

    @Test
    void extend_conBodyInvalido_400BeanValidation() throws Exception {
        long bookId = createBook(unique("E5"), "AVAILABLE");
        long memberId = createMember("Ester", "Vuota", null);
        long loanId = createLoan(bookId, memberId, TODAY, TODAY.plusDays(14));

        mockMvc.perform(post("/api/loans/" + loanId + "/extend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(
                        "Dati di richiesta non validi: dueDate (dueDate è obbligatoria)"));
    }

    // ---- AM8: enrichment della posizione del libro (locationName) ----

    @Test
    void loansEnrichedWithLocationName_quandoIlLibroLaHa() throws Exception {
        long n = UNIQUE.incrementAndGet();
        String corridor = "Corridoio T" + n;
        String name = "Scaffale T" + n;
        MvcResult loc = mockMvc.perform(post("/api/locations").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"corridor\":\"" + corridor + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long locationId = readJson(loc).get("id").asLong();

        String title = "LocBook T" + n;
        long bookId = createBookWithLocation(title, locationId);
        // titolo distintissimo: il filtro q è un sottoset (il contrario non deve matchare)
        long noLocBookId = createBook("Noloc T" + n, "AVAILABLE");
        long memberId = createMember("Loc", "Member T" + n, true);
        long loanId = createLoan(bookId, memberId, null, null);
        long loanNoLocId = createLoan(noLocBookId, memberId, null, null);

        // dettaglio: display composto della posizione
        JsonNode loan = getJson("/api/loans/" + loanId);
        assertThat(loan.get("locationName").asText()).isEqualTo(corridor + " · " + name);

        // dettaglio: libro senza posizione → locationName null
        JsonNode loanNoLoc = getJson("/api/loans/" + loanNoLocId);
        assertThat(loanNoLoc.has("locationName")).isTrue();
        assertThat(loanNoLoc.get("locationName").isNull()).isTrue();

        // elenco: locationName presente nella pagina (q per ermeticità)
        JsonNode page = readJson(mockMvc.perform(get("/api/loans").param("q", title))
                .andExpect(status().isOk()).andReturn());
        assertThat(page.get("totalElements").asInt()).isEqualTo(1);
        assertThat(page.get("content").get(0).get("locationName").asText())
                .isEqualTo(corridor + " · " + name);
    }
}
