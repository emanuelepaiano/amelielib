package com.emanuelepaiano.amelielib.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * AM10 (TAM10.1): endpoint export/import CSV
 * ({@code /api/export/books|members|loans}, {@code /api/import/books|members},
 * tutti i ruoli autenticati). Come in {@link BackupApiIntegrationTest} il
 * filtro di autenticazione è ABILITATO; il DB in-memory è condiviso con le
 * altre classi di test, quindi i dati creati usano suffissi univoci.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.auth.enabled=true")
class CsvApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final AtomicLong UNIQUE = new AtomicLong();
    private static final String BOOKS_HEADER =
            "title,author,isbn,publishedDate,genre,language,copies,status,description,location,tags";
    private static final String MEMBERS_HEADER =
            "firstName,lastName,email,active,registrationDate";

    /** Suffisso univoco: evita collisioni con lo stato condiviso nel DB H2. */
    private String unique(String prefix) {
        return prefix + UNIQUE.incrementAndGet();
    }

    private String login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return node(result).get("token").asText();
    }

    private long createBook(String token, String title, String author, String status) throws Exception {
        ObjectNode body = MAPPER.createObjectNode();
        body.put("title", title);
        body.put("author", author);
        body.put("status", status);
        MvcResult result = mockMvc.perform(post("/api/books")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(MAPPER.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        return node(result).get("id").asLong();
    }

    private long createMember(String token, String firstName, String lastName) throws Exception {
        String email = "csv" + UNIQUE.incrementAndGet() + "@example.com";
        String body = "{\"firstName\":\"" + firstName + "\",\"lastName\":\"" + lastName + "\",\"email\":\"" + email + "\"}";
        MvcResult result = mockMvc.perform(post("/api/members")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return node(result).get("id").asLong();
    }

    private long createLoan(String token, long bookId, long memberId) throws Exception {
        String body = "{\"bookId\":" + bookId + ",\"memberId\":" + memberId + "}";
        MvcResult result = mockMvc.perform(post("/api/loans")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return node(result).get("id").asLong();
    }

    private long createLocation(String token, String name, String corridor) throws Exception {
        String body = "{\"name\":\"" + name + "\",\"corridor\":\"" + corridor + "\"}";
        MvcResult result = mockMvc.perform(post("/api/locations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return node(result).get("id").asLong();
    }

    private long createTag(String token, String name) throws Exception {
        String body = "{\"name\":\"" + name + "\"}";
        MvcResult result = mockMvc.perform(post("/api/tags")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return node(result).get("id").asLong();
    }

    private long createBookWithTags(String token, String title, String author, String status,
                                    List<String> tags) throws Exception {
        ObjectNode body = MAPPER.createObjectNode();
        body.put("title", title);
        body.put("author", author);
        body.put("status", status);
        ArrayNode tagArr = body.putArray("tags");
        tags.forEach(tagArr::add);
        MvcResult result = mockMvc.perform(post("/api/books")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(MAPPER.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        return node(result).get("id").asLong();
    }

    private int count(String token, String path) throws Exception {
        MvcResult result = mockMvc.perform(get(path).param("size", "500")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return node(result).get("totalElements").asInt();
    }

    private String getExport(String token, String table) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/export/" + table)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private JsonNode node(MvcResult result) throws Exception {
        return MAPPER.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private JsonNode importCsv(String token, String path, String filename, String content) throws Exception {
        MvcResult result = mockMvc.perform(multipart(path)
                        .file(new MockMultipartFile("file", filename, "text/csv",
                                content.getBytes(StandardCharsets.UTF_8)))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return node(result);
    }

    // --- Export ---

    @Test
    void exportBooks_csvUtf8ConBomHeaderEContenutoEscapato() throws Exception {
        String token = login("admin", "admin");
        String title = unique("Rosa") + ", edizione \"speciale\"";
        createBook(token, title, "Eco, U.", "AVAILABLE");

        MvcResult result = mockMvc.perform(get("/api/export/books")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        String csv = result.getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(result.getResponse().getHeader(HttpHeaders.CONTENT_TYPE)).isEqualTo("text/csv;charset=UTF-8");
        assertThat(result.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION))
                .startsWith("attachment; filename=\"books-")
                .endsWith(".csv\"");
        assertThat(csv).startsWith("\uFEFF");
        assertThat(csv).contains(BOOKS_HEADER + "\n");
        assertThat(csv).contains("\"" + title.replace("\"", "\"\"") + "\"");
        assertThat(csv).contains("\"Eco, U.\"");
    }

    @Test
    void exportMembersEloans_headerErighe() throws Exception {
        String token = login("admin", "admin");
        String first = unique("Giulia");
        long memberId = createMember(token, first, "Bianchi");
        long bookId = createBook(token, unique("Libro CSV"), "Autore CSV", "AVAILABLE");
        createLoan(token, bookId, memberId);

        String membersCsv = getExport(token, "members");
        assertThat(membersCsv).startsWith("\uFEFF");
        assertThat(membersCsv).contains(MEMBERS_HEADER + "\n");
        assertThat(membersCsv).contains(first + ",Bianchi,csv");
        assertThat(membersCsv).contains(",true,");

        String loansCsv = getExport(token, "loans");
        assertThat(loansCsv).startsWith("\uFEFF");
        assertThat(loansCsv).contains("bookId,memberId,checkoutDate,dueDate,returnDate,status\n");
        assertThat(loansCsv).contains(bookId + "," + memberId + ",");
        assertThat(loansCsv).contains(",PENDING");
    }

    // --- AM15: tag in export/import CSV ---

    @Test
    void exportBooks_conTag_includelaColonnaTags() throws Exception {
        String token = login("admin", "admin");
        String tagName = unique("fantascienza");
        createTag(token, tagName);
        String title = unique("Oroverde");
        createBookWithTags(token, title, "Adichie, Nnedi", "AVAILABLE", List.of(tagName));

        String csv = getExport(token, "books");
        assertThat(csv).contains(BOOKS_HEADER + "\n");
        String line = Arrays.stream(csv.split("\n"))
                .filter(l -> l.startsWith(title + ","))
                .findFirst()
                .orElseThrow();
        // La colonna tags (ultima) contiene il nome del tag
        assertThat(line).endsWith("," + tagName);
    }

    @Test
    void importBooks_conTagEsistenti_assegnaITag() throws Exception {
        String token = login("admin", "admin");
        String tagName = unique("nigeriana");
        createTag(token, tagName);
        String title = unique("ImportTag");
        // 11 colonne: title,author,8 campi vuoti,tags
        String content = BOOKS_HEADER + "\n" + title + ",Autore,,,,,,,,," + tagName + "\n";

        JsonNode resp = importCsv(token, "/api/import/books", "books.csv", content);
        assertThat(resp.get("imported").asInt()).isEqualTo(1);

        MvcResult chk = mockMvc.perform(get("/api/books").param("title", title)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode b = node(chk).get("content").get(0);
        assertThat(b.get("tags").size()).isEqualTo(1);
        assertThat(b.get("tags").get(0).asText()).isEqualTo(tagName);
    }

    @Test
    void importBooks_conTagAssente_400() throws Exception {
        String token = login("admin", "admin");
        String title = unique("ImportTagAssente");
        String content = BOOKS_HEADER + "\n" + title + ",Autore,,,,,,,,,tagassente\n";

        MvcResult result = mockMvc.perform(multipart("/api/import/books")
                        .file(new MockMultipartFile("file", "books.csv", "text/csv",
                                content.getBytes(StandardCharsets.UTF_8)))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertThat(node(result).get("message").asText()).contains("tag \"tagassente\" non esiste");
    }

    // --- Import libri ---

    @Test
    void importBooks_righeNuoveDefaultEPosizione() throws Exception {
        String token = login("admin", "admin");
        createLocation(token, "Scaffale 7", "Corridoio B");
        String titleA = unique("A");
        String titleB = unique("B");
        String content = BOOKS_HEADER + "\n"
                + titleA + ",Autore A,,,Fantasy,Italiano,2,AVAILABLE,,Corridoio B · Scaffale 7\n"
                + titleB + ",Autore B,,,,,,,,\n";

        JsonNode resp = importCsv(token, "/api/import/books", "books.csv", content);
        assertThat(resp.get("imported").asInt()).isEqualTo(2);

        MvcResult chk = mockMvc.perform(get("/api/books").param("title", titleA)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode page = node(chk);
        assertThat(page.get("totalElements").asInt()).isEqualTo(1);
        JsonNode b = page.get("content").get(0);
        assertThat(b.get("status").asText()).isEqualTo("AVAILABLE");
        assertThat(b.get("copies").asInt()).isEqualTo(2);
        assertThat(b.get("genre").asText()).isEqualTo("Fantasy");
        assertThat(b.get("locationName").asText()).isEqualTo("Corridoio B · Scaffale 7");
    }

    @Test
    void importBooks_rigaInvalida_400ENessunDatoImportato() throws Exception {
        String token = login("admin", "admin");
        int before = count(token, "/api/books");
        String content = BOOKS_HEADER + "\n"
                + unique("Cattivo") + ",,\n"
                + ",,,invalida-data,\n";

        MvcResult result = mockMvc.perform(multipart("/api/import/books")
                        .file(new MockMultipartFile("file", "books.csv", "text/csv",
                                content.getBytes(StandardCharsets.UTF_8)))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andReturn();
        String message = node(result).get("message").asText();
        assertThat(message).contains("Riga 2: author mancante");
        assertThat(message).contains("Riga 3: title mancante");
        assertThat(message).contains("Riga 3: publishedDate non valida");
        assertThat(count(token, "/api/books")).isEqualTo(before);
    }

    @Test
    void importBooks_fileVuoto_400() throws Exception {
        String token = login("admin", "admin");
        MvcResult result = mockMvc.perform(multipart("/api/import/books")
                        .file(new MockMultipartFile("file", "books.csv", "text/csv", new byte[0]))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertThat(node(result).get("message").asText()).contains("file vuoto");
    }

    @Test
    void importBooks_mancaLaParteFile_400() throws Exception {
        String token = login("admin", "admin");
        MvcResult result = mockMvc.perform(multipart("/api/import/books")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertThat(node(result).get("message").asText()).contains("mancante nella richiesta");
    }

    // --- Import iscritti ---

    @Test
    void importMembers_righeNuoveConStatoEData() throws Exception {
        String token = login("admin", "admin");
        String first = "Clara" + UNIQUE.incrementAndGet();
        String email = "clara" + UNIQUE.incrementAndGet() + "@example.com";
        String content = MEMBERS_HEADER + "\n"
                + first + ",Neri," + email + ",FALSE,2022-03-11\n";

        JsonNode resp = importCsv(token, "/api/import/members", "members.csv", content);
        assertThat(resp.get("imported").asInt()).isEqualTo(1);

        MvcResult chk = mockMvc.perform(get("/api/members").param("firstName", first)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode page = node(chk);
        assertThat(page.get("totalElements").asInt()).isEqualTo(1);
        JsonNode m = page.get("content").get(0);
        assertThat(m.get("active").asBoolean()).isFalse();
        assertThat(m.get("registrationDate").asText()).isEqualTo("2022-03-11");
    }

    @Test
    void importMembers_rigaInvalida_400ENessunDatoImportato() throws Exception {
        String token = login("admin", "admin");
        int before = count(token, "/api/members");
        String content = MEMBERS_HEADER + "\n"
                + "Nonna,Neri,bad-email,,\n";

        MvcResult result = mockMvc.perform(multipart("/api/import/members")
                        .file(new MockMultipartFile("file", "members.csv", "text/csv",
                                content.getBytes(StandardCharsets.UTF_8)))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertThat(node(result).get("message").asText()).contains("Riga 2: email \"bad-email\" non valida");
        assertThat(count(token, "/api/members")).isEqualTo(before);
    }

    // --- Ruoli e auth ---

    @Test
    void exportImport_disponibiliAncheAlliOperator() throws Exception {
        String adminToken = login("admin", "admin");
        String username = "op" + UNIQUE.incrementAndGet();
        mockMvc.perform(post("/api/admin/users")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"op12345\",\"role\":\"OPERATOR\"}"))
                .andExpect(status().isCreated());
        String opToken = login(username, "op12345");

        // L'export è disponibile anche all'Operator
        assertThat(getExport(opToken, "books")).startsWith("\uFEFF");

        // E l'import
        String title = unique("OperatorBook");
        JsonNode resp = importCsv(opToken, "/api/import/books", "books.csv",
                BOOKS_HEADER + "\n" + title + ",Autore,,,\n");
        assertThat(resp.get("imported").asInt()).isEqualTo(1);
    }

    @Test
    void exportImport_senzaToken_401() throws Exception {
        mockMvc.perform(get("/api/export/books")).andExpect(status().isUnauthorized());
        mockMvc.perform(multipart("/api/import/books")
                        .file(new MockMultipartFile("file", "books.csv", "text/csv",
                                (BOOKS_HEADER + "\nX,Y\n").getBytes(StandardCharsets.UTF_8))))
                .andExpect(status().isUnauthorized());
    }
}
