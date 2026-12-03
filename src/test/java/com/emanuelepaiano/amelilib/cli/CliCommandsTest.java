package com.emanuelepaiano.amelielib.cli;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import picocli.CommandLine;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * AG4 TAG4.2: end-to-end CLI command tests against a mocked REST API
 * (JDK {@link HttpServer}); verifies request path/body and CLI output.
 */
class CliCommandsTest {

    private HttpServer server;
    private int port;
    private final AtomicReference<String> lastMethod = new AtomicReference<>();
    private final AtomicReference<String> lastPath = new AtomicReference<>();
    private final AtomicReference<String> lastBody = new AtomicReference<>("");

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        port = server.getAddress().getPort();
        server.createContext("/", exchange -> {
            lastMethod.set(exchange.getRequestMethod());
            lastPath.set(exchange.getRequestURI().toString());
            lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            String response = switch (exchange.getRequestURI().getPath()) {
                case "/api/books" -> """
                        {"content":[{"id":1,"title":"Dune","author":"Frank Herbert","isbn":"9780441172744","publishedDate":"1965-08-01","genre":"Science Fiction","status":"AVAILABLE","copies":2,"availableCopies":2,"language":"en","description":null,"locationId":null,"locationName":null}],"totalElements":1,"totalPages":1,"size":10,"number":0}
                        """;
                case "/api/books/1" -> """
                        {"id":1,"title":"Dune","author":"Frank Herbert","isbn":"9780441172744","publishedDate":"1965-08-01","genre":"Science Fiction","status":"AVAILABLE","copies":2,"availableCopies":2,"language":"en","description":null,"locationId":null,"locationName":null}
                        """;
                case "/api/loans" -> """
                        {"id":10,"bookId":1,"memberId":2,"bookTitle":"Dune","memberName":"Amelia Earhart","locationName":null,"checkoutDate":"2026-11-29","dueDate":"2026-12-13","returnDate":null,"status":"PENDING","overdue":false}
                        """;
                case "/api/locations/1" -> """
                        {"id":1,"name":"Scaffale 3","corridor":"Corridoio A","display":"Corridoio A · Scaffale 3"}
                        """;
                default -> "{}";
            };
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private record RunResult(int code, String out) {
    }

    /** Runs the CLI with {@code --url http://127.0.0.1:<port>} and captures stdout. */
    private RunResult run(String... args) {
        String[] full = new String[args.length + 2];
        full[0] = "--url";
        full[1] = "http://127.0.0.1:" + port;
        System.arraycopy(args, 0, full, 2, args.length);
        PrintStream original = System.out;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        System.setOut(new PrintStream(out));
        try {
            int code = AmelielibCli.createCommandLine().execute(full);
            return new RunResult(code, out.toString(StandardCharsets.UTF_8));
        } finally {
            System.setOut(original);
        }
    }

    @Test
    void booksListSendsFiltersAndPrintsJson() {
        RunResult result = run("books", "list", "--title", "Dune", "--status", "available");
        assertThat(result.code()).isZero();
        assertThat(lastPath.get()).startsWith("/api/books?");
        assertThat(lastPath.get()).contains("title=Dune");
        assertThat(lastPath.get()).contains("status=AVAILABLE");
        assertThat(result.out()).contains("\"Dune\"");
    }

    @Test
    void booksListTableOutput() {
        RunResult result = run("--table", "books", "list");
        assertThat(result.code()).isZero();
        assertThat(result.out()).contains("id");
        assertThat(result.out()).contains("title");
        assertThat(result.out()).contains("total 1");
    }

    @Test
    void booksAddSendsBody() {
        RunResult result = run("books", "add", "--title", "Dune", "--author", "Herbert",
                "--copies", "3", "--published-date", "1965-08-01");
        assertThat(result.code()).isZero();
        assertThat(lastMethod.get()).isEqualTo("POST");
        assertThat(lastPath.get()).isEqualTo("/api/books");
        assertThat(lastBody.get()).contains("\"title\":\"Dune\"");
        assertThat(lastBody.get()).contains("\"copies\":3");
        assertThat(lastBody.get()).contains("\"publishedDate\":\"1965-08-01\"");
    }

    @Test
    void booksUpdateReadsThenPutsOnlyChangedFields() {
        RunResult result = run("books", "update", "1", "--genre", "Fantasy");
        assertThat(result.code()).isZero();
        assertThat(lastMethod.get()).isEqualTo("PUT");
        assertThat(lastBody.get()).contains("\"genre\":\"Fantasy\"");
        assertThat(lastBody.get()).contains("\"author\":\"Frank Herbert\"");
    }

    @Test
    void loansCheckoutSendsBody() {
        RunResult result = run("loans", "checkout", "--book-id", "1", "--member-id", "2");
        assertThat(result.code()).isZero();
        assertThat(lastMethod.get()).isEqualTo("POST");
        assertThat(lastPath.get()).isEqualTo("/api/loans");
        assertThat(lastBody.get()).contains("\"bookId\":1");
        assertThat(lastBody.get()).contains("\"memberId\":2");
    }

    @Test
    void loansReturnPostsToReturnEndpoint() {
        RunResult result = run("loans", "return", "10");
        assertThat(result.code()).isZero();
        assertThat(lastMethod.get()).isEqualTo("POST");
        assertThat(lastPath.get()).isEqualTo("/api/loans/10/return");
    }

    @Test
    void locationsUpdateClearsCorridorWithEmptyString() {
        RunResult result = run("locations", "update", "1", "--corridor", "");
        assertThat(result.code()).isZero();
        assertThat(lastMethod.get()).isEqualTo("PUT");
        assertThat(lastBody.get()).contains("\"corridor\":null");
    }

    @Test
    void membersAddSendsBody() {
        RunResult result = run("members", "add", "--first-name", "Amelia",
                "--last-name", "Earhart", "--email", "amelia@example.com");
        assertThat(result.code()).isZero();
        assertThat(lastMethod.get()).isEqualTo("POST");
        assertThat(lastPath.get()).isEqualTo("/api/members");
        assertThat(lastBody.get()).contains("\"email\":\"amelia@example.com\"");
    }
}
