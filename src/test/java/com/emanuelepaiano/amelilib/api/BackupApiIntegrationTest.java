package com.emanuelepaiano.amelielib.api;

import com.emanuelepaiano.amelielib.service.PasswordHasher;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * AM5 (TAM5.1): endpoint backup ({@code /api/admin/backup/export|import},
 * solo Administrator). Come in {@link AdminApiIntegrationTest} il filtro di
 * autenticazione è ABILITATO; il DB in-memory è condiviso con le altre
 * classi di test, quindi i dati creati usano suffissi univoci.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.auth.enabled=true")
class BackupApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final AtomicLong UNIQUE = new AtomicLong();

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
        JsonNode node = MAPPER.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        return node.get("token").asText();
    }

    private long createBook(String token, String title, String status, int copies) throws Exception {
        String body = "{\"title\":\"" + title + "\",\"author\":\"Autore Test\",\"status\":\"" + status
                + "\",\"copies\":" + copies + "}";
        MvcResult result = mockMvc.perform(post("/api/books")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return id(result);
    }

    private long createMember(String token, String firstName, String lastName) throws Exception {
        String email = "bk" + UNIQUE.incrementAndGet() + "@example.com";
        String body = "{\"firstName\":\"" + firstName + "\",\"lastName\":\"" + lastName + "\",\"email\":\"" + email + "\"}";
        MvcResult result = mockMvc.perform(post("/api/members")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return id(result);
    }

    private long createLoan(String token, long bookId, long memberId) throws Exception {
        String body = "{\"bookId\":" + bookId + ",\"memberId\":" + memberId + "}";
        MvcResult result = mockMvc.perform(post("/api/loans")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return id(result);
    }

    private long createTag(String token, String name) throws Exception {
        String body = "{\"name\":\"" + name + "\"}";
        MvcResult result = mockMvc.perform(post("/api/tags")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return id(result);
    }

    private long createBookWithTags(String token, String title, String status, int copies,
                                    List<String> tags) throws Exception {
        ObjectNode body = MAPPER.createObjectNode();
        body.put("title", title);
        body.put("author", "Autore Test");
        body.put("status", status);
        body.put("copies", copies);
        ArrayNode tagArr = body.putArray("tags");
        tags.forEach(tagArr::add);
        MvcResult result = mockMvc.perform(post("/api/books")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(MAPPER.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        return id(result);
    }

    private long id(MvcResult result) throws Exception {
        return readJson(result).get("id").asLong();
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return MAPPER.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    /** Export completo → JsonNode (200). */
    private JsonNode export(String token) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/admin/backup/export")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return readJson(result);
    }

    /** POST /api/admin/backup/import con il JsonNode dato. */
    private ResultActions importBackup(String token, JsonNode backup) throws Exception {
        return mockMvc.perform(post("/api/admin/backup/import")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(MAPPER.writeValueAsString(backup)));
    }

    /** Estrae da un export le sezioni ridotte alle righe con gli ID dati. */
    private ObjectNode trimmedBackup(JsonNode export, long bookId, long memberId, long loanId) {
        ObjectNode backup = MAPPER.createObjectNode();
        ArrayNode books = backup.putArray("books");
        for (JsonNode b : export.get("books")) {
            if (b.get("id").asLong() == bookId) books.add(b);
        }
        ArrayNode members = backup.putArray("members");
        for (JsonNode m : export.get("members")) {
            if (m.get("id").asLong() == memberId) members.add(m);
        }
        ArrayNode loans = backup.putArray("loans");
        for (JsonNode l : export.get("loans")) {
            if (l.get("id").asLong() == loanId) loans.add(l);
        }
        backup.putArray("users"); // sezione vuota: l'import non tocca gli utenti esistenti
        return backup;
    }

    // TAM5.1: export 200 con le quattro sezioni e gli ID stabili; gli utenti
    // escono con salt/hash (non in chiaro)
    @Test
    void adminEsportaBackup_200ConLeQuattroSezioniEIdStabili() throws Exception {
        String token = login("admin", "admin");
        long bookId = createBook(token, unique("AM5 Export Book"), "AVAILABLE", 2);
        long memberId = createMember(token, "Esportata", "Test");
        long memberId2 = createMember(token, "Esportata2", "Test");
        long loanId = createLoan(token, bookId, memberId);
        createLoan(token, bookId, memberId2); // 2/2 copie in prestito → CHECKED_OUT (FE7)

        JsonNode export = export(token);

        assertThat(export.get("version").asInt()).isEqualTo(1);
        assertThat(export.has("exportedAt")).isTrue();

        JsonNode book = null;
        for (JsonNode b : export.get("books")) {
            if (b.get("id").asLong() == bookId) book = b;
        }
        assertThat(book).isNotNull();
        assertThat(book.get("title").asText()).startsWith("AM5 Export Book");
        assertThat(book.get("author").asText()).isEqualTo("Autore Test");
        assertThat(book.get("copies").asInt()).isEqualTo(2);
        assertThat(book.get("status").asText()).isEqualTo("CHECKED_OUT"); // il check-out sincronizza lo stato

        JsonNode loan = null;
        for (JsonNode l : export.get("loans")) {
            if (l.get("id").asLong() == loanId) loan = l;
        }
        assertThat(loan).isNotNull();
        assertThat(loan.get("bookId").asLong()).isEqualTo(bookId);
        assertThat(loan.get("memberId").asLong()).isEqualTo(memberId);
        assertThat(loan.get("status").asText()).isEqualTo("PENDING");

        // l'utente admin esiste con salt e hash (mai la password in chiaro)
        boolean hasAdmin = false;
        for (JsonNode u : export.get("users")) {
            if ("admin".equals(u.get("username").asText())) {
                hasAdmin = true;
                assertThat(u.get("salt").asText()).isNotBlank();
                assertThat(u.get("passwordHash").asText()).isNotBlank();
                assertThat(u.get("role").asText()).isEqualTo("ADMIN");
            }
        }
        assertThat(hasAdmin).isTrue();
    }

    // TAM5.1: round-trip export → import — le entità tornano con gli ID
    // riassegnati dal DB e il prestito riferisce le copie importate
    @Test
    void exportImportRoundTrip_rimappaIReferenceDeiPrestiti() throws Exception {
        String token = login("admin", "admin");
        long bookId = createBook(token, unique("AM5 Roundtrip Book"), "AVAILABLE", 1);
        long memberId = createMember(token, "Roundtrip", "Test");
        long loanId = createLoan(token, bookId, memberId);

        JsonNode export = export(token);
        ObjectNode backup = trimmedBackup(export, bookId, memberId, loanId);

        MvcResult result = importBackup(token, backup)
                .andExpect(status().isOk())
                .andReturn();
        JsonNode counts = readJson(result);
        assertThat(counts.get("books").asInt()).isEqualTo(1);
        assertThat(counts.get("members").asInt()).isEqualTo(1);
        assertThat(counts.get("loans").asInt()).isEqualTo(1);
        assertThat(counts.get("users").asInt()).isEqualTo(0);

        // il libro è stato ricreato con un ID nuovo (nessun sovrascrivimento)
        MvcResult books = mockMvc.perform(get("/api/books")
                        .header("Authorization", "Bearer " + token)
                        .param("title", "AM5 Roundtrip Book"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode page = readJson(books);
        assertThat(page.get("totalElements").asInt()).isEqualTo(2);
        long newBookId = -1;
        for (JsonNode b : page.get("content")) {
            if (b.get("id").asLong() != bookId) newBookId = b.get("id").asLong();
        }
        assertThat(newBookId).isNotEqualTo(-1);

        // il prestito importato riferisce il libro e l'iscritto importati (ID rimappati)
        MvcResult loans = mockMvc.perform(get("/api/loans")
                        .header("Authorization", "Bearer " + token)
                        .param("q", "Roundtrip").param("size", "100"))
                .andExpect(status().isOk())
                .andReturn();
        boolean remapped = false;
        for (JsonNode l : readJson(loans).get("content")) {
            if (l.get("bookId").asLong() == newBookId) remapped = true;
        }
        assertThat(remapped).isTrue();
    }

    // AM15: l'export include i nomi dei tag di ogni libro
    @Test
    void exportConTag_includelaColonnaTags() throws Exception {
        String token = login("admin", "admin");
        String tagName = unique("bk-fantascienza");
        createTag(token, tagName);
        long bookId = createBookWithTags(token, unique("AM5 Tag Book"), "AVAILABLE", 1, List.of(tagName));

        JsonNode export = export(token);
        JsonNode book = null;
        for (JsonNode b : export.get("books")) {
            if (b.get("id").asLong() == bookId) book = b;
        }
        assertThat(book).isNotNull();
        assertThat(book.get("tags").size()).isEqualTo(1);
        assertThat(book.get("tags").get(0).asText()).isEqualTo(tagName);
    }

    // AM15: round-trip export → import — il libro importato conserva il tag
    // (il tag è riutilizzato per nome, non duplicato)
    @Test
    void exportImportRoundTrip_conTag_iTagSonoPreservati() throws Exception {
        String token = login("admin", "admin");
        String tagName = unique("bk-nigeriana");
        createTag(token, tagName);
        long bookId = createBookWithTags(token, unique("AM5 Tag Roundtrip"), "AVAILABLE", 1, List.of(tagName));
        long memberId = createMember(token, "TagRoundtrip", "Test");
        long loanId = createLoan(token, bookId, memberId);

        JsonNode export = export(token);
        ObjectNode backup = trimmedBackup(export, bookId, memberId, loanId);
        importBackup(token, backup).andExpect(status().isOk());

        // il libro importato (ID nuovo) conserva il tag
        MvcResult books = mockMvc.perform(get("/api/books")
                        .header("Authorization", "Bearer " + token)
                        .param("title", "AM5 Tag Roundtrip"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode page = readJson(books);
        assertThat(page.get("totalElements").asInt()).isEqualTo(2); // originale + importato
        JsonNode imported = null;
        for (JsonNode b : page.get("content")) {
            if (b.get("id").asLong() != bookId) imported = b;
        }
        assertThat(imported).isNotNull();
        assertThat(imported.get("tags").size()).isEqualTo(1);
        assertThat(imported.get("tags").get(0).asText()).isEqualTo(tagName);
    }

    // AM15: un nome tag oltre 50 caratteri nel backup → 400 (validazione riga per riga)
    @Test
    void importConTagNomeTropoLungo_400() throws Exception {
        String token = login("admin", "admin");
        ObjectNode backup = MAPPER.createObjectNode();
        ArrayNode books = backup.putArray("books");
        books.addObject().put("id", 1).put("title", "Libro Tag Lungo").put("author", "A")
                .put("status", "AVAILABLE").put("copies", 1);
        ((ObjectNode) books.get(0)).putArray("tags").add("tag" + "x".repeat(50)); // 54 caratteri
        backup.putArray("members");
        backup.putArray("loans");
        backup.putArray("users");

        importBackup(token, backup)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("oltre 50 caratteri")));
    }

    // TAM5.1: una riga invalida → 400 con il dettaglio per riga e nessun
    // dato viene importato (nessun import parziale)
    @Test
    void importConRigaInvalida_400ENienteImportato() throws Exception {
        String token = login("admin", "admin");
        String title = unique("AM5 Invalid Book");

        ObjectNode backup = MAPPER.createObjectNode();
        ArrayNode books = backup.putArray("books");
        books.addObject().put("id", 1).put("title", title).put("author", "OK").put("status", "AVAILABLE");
        books.addObject().put("id", 2).put("title", "   ").put("author", "KO").put("status", "AVAILABLE");
        backup.putArray("members");
        backup.putArray("loans");
        backup.putArray("users");

        importBackup(token, backup)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("books[1]: title mancante")));

        // la riga valida del backup non è stata importata
        MvcResult booksResult = mockMvc.perform(get("/api/books")
                        .header("Authorization", "Bearer " + token)
                        .param("title", title)).andExpect(status().isOk()).andReturn();
        assertThat(readJson(booksResult).get("totalElements").asInt()).isZero();
    }

    // TAM5.1: il prestito che riferisce un bookId assente nel backup → 400
    @Test
    void importConPrestitoCheRiferisceBookAssente_400() throws Exception {
        String token = login("admin", "admin");

        ObjectNode backup = MAPPER.createObjectNode();
        backup.putArray("books").addObject()
                .put("id", 101).put("title", "Libro Valid").put("author", "A").put("status", "AVAILABLE");
        backup.putArray("members").addObject()
                .put("id", 201).put("firstName", "Fa").put("lastName", "Fa")
                .put("email", "fa@example.com").put("active", true);
        backup.putArray("loans").addObject()
                .put("id", 301).put("bookId", 999).put("memberId", 201)
                .put("checkoutDate", "2026-01-01").put("status", "PENDING");
        backup.putArray("users");

        importBackup(token, backup)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("bookId 999 non presente nel backup")));
    }

    // TAM5.1: sezione users assente → 400
    @Test
    void importSenzaSezioneUsers_400() throws Exception {
        String token = login("admin", "admin");

        String body = "{\"books\":[],\"members\":[],\"loans\":[]}";
        mockMvc.perform(post("/api/admin/backup/import")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Import non valida: sezione users mancante"));
    }

    // TAM5.1: body non JSON → 400 (non 500)
    @Test
    void importConBodyNonJson_400() throws Exception {
        String token = login("admin", "admin");

        mockMvc.perform(post("/api/admin/backup/import")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("questo non è un json"))
                .andExpect(status().isBadRequest());
    }

    // TAM5.1: importare un utente con username già presente nel database →
    // l'utente viene AGGIORNATO (upsert per username, decisione di design S43:
    // la migrazione tra engine parte da un DB di destinazione che ha già
    // l'admin di seed). Nessun duplicato creato. Il test usa un utente
    // dedicato (non l'admin condiviso) per non alterare lo stato del DB
    // in-memory condiviso con le altre classi di test.
    @Test
    void importConUsernameGiàPresenteNelDatabase_aggiornaLUtente() throws Exception {
        String token = login("admin", "admin");
        String username = unique("upsert-user");
        String password = "pw-orig-1";

        MvcResult created = mockMvc.perform(post("/api/admin/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\",\"role\":\"OPERATOR\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        assertThat(id(created)).isPositive();
        JsonNode export = export(token);

        ObjectNode userRow = null;
        for (JsonNode u : export.get("users")) {
            if (username.equals(u.get("username").asText())) {
                userRow = MAPPER.createObjectNode().setAll(((com.fasterxml.jackson.databind.node.ObjectNode) u));
            }
        }
        assertThat(userRow).isNotNull();

        // il backup porta una nuova password (salt + hash) per lo stesso username
        String salt = PasswordHasher.randomSalt();
        userRow.put("salt", salt);
        userRow.put("passwordHash", PasswordHasher.hash("pw-nuova-2", salt));

        ObjectNode backup = MAPPER.createObjectNode();
        backup.putArray("books");
        backup.putArray("members");
        backup.putArray("loans");
        backup.putArray("users").add(userRow);

        importBackup(token, backup)
                .andExpect(status().isOk());

        // l'utente è stato aggiornato: login solo con la nuova password
        String newToken = login(username, "pw-nuova-2");
        assertThat(newToken).isNotBlank();
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isUnauthorized());

        // nessun duplicato: un solo utente con questo username
        MvcResult users = mockMvc.perform(get("/api/admin/users").param("q", username)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(readJson(users).get("totalElements").asInt()).isEqualTo(1);
    }

    // TAM5.1: ID duplicato all'interno del backup → 400
    @Test
    void importConIdDuplicatoNelBackup_400() throws Exception {
        String token = login("admin", "admin");

        ObjectNode backup = MAPPER.createObjectNode();
        ArrayNode books = backup.putArray("books");
        books.addObject().put("id", 5).put("title", "Primo").put("author", "A").put("status", "AVAILABLE");
        books.addObject().put("id", 5).put("title", "Secondo").put("author", "B").put("status", "AVAILABLE");
        backup.putArray("members");
        backup.putArray("loans");
        backup.putArray("users");

        importBackup(token, backup)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("id 5 duplicato nel backup")));
    }

    // TAM5.1: l'Operator non può esportare né importare → 403
    @Test
    void operatorSulBackup_403() throws Exception {
        String adminToken = login("admin", "admin");
        MvcResult created = mockMvc.perform(post("/api/admin/users")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"op-backup\",\"password\":\"pw1\",\"role\":\"OPERATOR\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long id = id(created);
        try {
            String operatorToken = login("op-backup", "pw1");

            mockMvc.perform(get("/api/admin/backup/export")
                            .header("Authorization", "Bearer " + operatorToken))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("Ruolo insufficiente: richiede Administrator"));

            importBackup(operatorToken, MAPPER.createObjectNode()
                            .putNull("books").putNull("members").putNull("loans").putNull("users"))
                    .andExpect(status().isForbidden());
        } finally {
            mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/admin/users/" + id)
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isNoContent());
        }
    }

    // TAM5.1: senza token valido → 401
    @Test
    void backupSenzaToken_401() throws Exception {
        mockMvc.perform(get("/api/admin/backup/export"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Non autenticato: token assente o non valido"));

        mockMvc.perform(post("/api/admin/backup/import")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"books\":[],\"members\":[],\"loans\":[],\"users\":[]}"))
                .andExpect(status().isUnauthorized());
    }
}
