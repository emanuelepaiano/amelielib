package com.emanuelepaiano.amelielib.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * OPS2 (TAG2.1): engine smoke suite shared by the PostgreSQL 16 and MySQL 8
 * testcontainers tests. The concrete subclasses only provide the container
 * and the datasource properties; the scenarios below exercise the
 * engine-sensitive paths: books/members/loans CRUD, backup round-trip and
 * books CSV round-trip.
 *
 * <p>No Spring annotations here on purpose: the JUnit extensions of the
 * concrete classes ({@code @SpringBootTest}, {@code @AutoConfigureMockMvc},
 * {@code @Testcontainers}) are registered from the subclass. The container
 * is started lazily inside the subclass's {@code @DynamicPropertySource}
 * URL supplier, because Spring's {@code beforeAll} runs before
 * Testcontainers' {@code beforeAll}, so the container is not guaranteed to
 * be up before the Spring context is created.
 */
abstract class AbstractEngineSmokeTest {

    @Autowired
    protected MockMvc mockMvc;

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final AtomicLong UNIQUE = new AtomicLong();

    protected String unique(String prefix) {
        return prefix + UNIQUE.incrementAndGet();
    }

    protected String login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return readJson(result).get("token").asText();
    }

    protected long createBook(String token, String title, String status, int copies) throws Exception {
        String body = "{\"title\":\"" + title + "\",\"author\":\"Autore OPS2\",\"status\":\"" + status + "\",\"copies\":" + copies + "}";
        MvcResult result = mockMvc.perform(post("/api/books")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(result).get("id").asLong();
    }

    protected long createMember(String token, String firstName, String lastName) throws Exception {
        String email = "ops2" + UNIQUE.incrementAndGet() + "@example.com";
        String body = "{\"firstName\":\"" + firstName + "\",\"lastName\":\"" + lastName + "\",\"email\":\"" + email + "\"}";
        MvcResult result = mockMvc.perform(post("/api/members")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(result).get("id").asLong();
    }

    protected long createLoan(String token, long bookId, long memberId) throws Exception {
        String body = "{\"bookId\":" + bookId + ",\"memberId\":" + memberId + "}";
        MvcResult result = mockMvc.perform(post("/api/loans")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(result).get("id").asLong();
    }

    protected JsonNode getJson(String token, String path) throws Exception {
        MvcResult result = mockMvc.perform(get(path)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return readJson(result);
    }

    protected JsonNode readJson(MvcResult result) throws Exception {
        return MAPPER.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    // --- smoke scenarios -------------------------------------------------------

    @Test
    void booksCrud() throws Exception {
        String token = login("admin", "admin");
        String title = unique("OPS2 Book");
        long id = createBook(token, title, "AVAILABLE", 2);

        JsonNode book = getJson(token, "/api/books/" + id);
        assertThat(book.get("title").asText()).isEqualTo(title);
        assertThat(book.get("status").asText()).isEqualTo("AVAILABLE");
        assertThat(book.get("copies").asInt()).isEqualTo(2);

        String updatedTitle = title + " 2";
        mockMvc.perform(put("/api/books/" + id)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + updatedTitle + "\",\"author\":\"Autore OPS2\",\"status\":\"AVAILABLE\"}"))
                .andExpect(status().isOk());
        assertThat(getJson(token, "/api/books/" + id).get("title").asText()).isEqualTo(updatedTitle);

        mockMvc.perform(delete("/api/books/" + id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/books/" + id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    void membersCrud() throws Exception {
        String token = login("admin", "admin");
        String firstName = unique("OPS2 First");
        long id = createMember(token, firstName, "Cognome");

        JsonNode member = getJson(token, "/api/members/" + id);
        assertThat(member.get("firstName").asText()).isEqualTo(firstName);
        assertThat(member.get("active").asBoolean()).isTrue();

        String updatedName = firstName + " 2";
        mockMvc.perform(put("/api/members/" + id)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"" + updatedName + "\",\"lastName\":\"Cognome\",\"email\":\"" + member.get("email").asText() + "\"}"))
                .andExpect(status().isOk());
        assertThat(getJson(token, "/api/members/" + id).get("firstName").asText()).isEqualTo(updatedName);

        mockMvc.perform(delete("/api/members/" + id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/members/" + id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    void loansCheckoutAndReturn() throws Exception {
        String token = login("admin", "admin");
        long bookId = createBook(token, unique("OPS2 Loan Book"), "AVAILABLE", 1);
        long memberId = createMember(token, "Prestamo", "OPS2");
        long loanId = createLoan(token, bookId, memberId);

        JsonNode loan = getJson(token, "/api/loans/" + loanId);
        assertThat(loan.get("status").asText()).isEqualTo("PENDING");
        assertThat(getJson(token, "/api/books/" + bookId).get("status").asText()).isEqualTo("CHECKED_OUT");

        // double checkout of the same book → 400
        mockMvc.perform(post("/api/loans")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":" + bookId + ",\"memberId\":" + memberId + "}"))
                .andExpect(status().isBadRequest());

        // return → loan RETURNED, book AVAILABLE again
        mockMvc.perform(post("/api/loans/" + loanId + "/return")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        assertThat(getJson(token, "/api/loans/" + loanId).get("status").asText()).isEqualTo("RETURNED");
        assertThat(getJson(token, "/api/books/" + bookId).get("status").asText()).isEqualTo("AVAILABLE");
    }

    @Test
    void backupRoundTrip() throws Exception {
        String token = login("admin", "admin");
        String title = unique("OPS2 Backup Book");
        long bookId = createBook(token, title, "AVAILABLE", 1);
        long memberId = createMember(token, "Backup", "OPS2");
        long loanId = createLoan(token, bookId, memberId);
        mockMvc.perform(post("/api/loans/" + loanId + "/return")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        JsonNode export = getJson(token, "/api/admin/backup/export");
        ObjectNode backup = trimmedBackup(export, bookId, memberId, loanId);

        MvcResult result = mockMvc.perform(post("/api/admin/backup/import")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(MAPPER.writeValueAsString(backup)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode counts = readJson(result);
        assertThat(counts.get("books").asInt()).isEqualTo(1);
        assertThat(counts.get("members").asInt()).isEqualTo(1);
        assertThat(counts.get("loans").asInt()).isEqualTo(1);

        // the imported book gets a new id (no overwrite)
        MvcResult books = mockMvc.perform(get("/api/books")
                        .header("Authorization", "Bearer " + token)
                        .param("title", title))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode page = readJson(books);
        assertThat(page.get("totalElements").asInt()).isEqualTo(2);
        long newBookId = -1;
        for (JsonNode b : page.get("content")) {
            if (b.get("id").asLong() != bookId) newBookId = b.get("id").asLong();
        }
        assertThat(newBookId).isNotEqualTo(-1);

        // the imported loan references the imported book (ids remapped)
        MvcResult loans = mockMvc.perform(get("/api/loans")
                        .header("Authorization", "Bearer " + token)
                        .param("q", "Backup").param("size", "100"))
                .andExpect(status().isOk())
                .andReturn();
        boolean remapped = false;
        for (JsonNode l : readJson(loans).get("content")) {
            if (l.get("bookId").asLong() == newBookId) remapped = true;
        }
        assertThat(remapped).isTrue();
    }

    @Test
    void booksCsvRoundTrip() throws Exception {
        String token = login("admin", "admin");
        String title = unique("OPS2 CSV Book");
        createBook(token, title, "AVAILABLE", 1);

        // export → CSV (UTF-8 with BOM)
        MvcResult export = mockMvc.perform(get("/api/export/books")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        String csv = export.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(csv).startsWith("\uFEFF");
        assertThat(csv).contains(title);

        // import the exported file back → the book is recreated with a new id
        MockMultipartFile file = new MockMultipartFile("file", "books.csv", "text/csv",
                csv.getBytes(StandardCharsets.UTF_8));
        MvcResult result = mockMvc.perform(multipart("/api/import/books")
                        .file(file)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode counts = readJson(result);
        assertThat(counts.get("imported").asInt()).isGreaterThanOrEqualTo(1);

        MvcResult books = mockMvc.perform(get("/api/books")
                        .header("Authorization", "Bearer " + token)
                        .param("title", title))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(readJson(books).get("totalElements").asInt()).isEqualTo(2);
    }

    /** Extracts from a full export the sections trimmed to the given rows. */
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
        backup.putArray("users"); // empty section: the import does not touch existing users
        return backup;
    }
}
