package com.emanuelepaiano.amelielib.cli;

import com.emanuelepaiano.amelielib.model.BookStatus;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParentCommand;
import picocli.CommandLine.Parameters;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Callable;

/**
 * AG4: {@code amelilib books} — book management (mirrors {@code /api/books}).
 */
@Command(name = "books", description = "Book management")
public class BooksCommand {

    @ParentCommand
    AmelielibCli root;

    public AmelielibCli root() {
        return root;
    }

    @Command(name = "list", description = "List books (paginated, filters)")
    public static class ListBooksCommand implements Callable<Integer> {
        @ParentCommand
        BooksCommand parent;

        @Option(names = "--title", description = "Title (case-insensitive substring, also searches the description)")
        String title;
        @Option(names = "--language")
        String language;
        @Option(names = "--genre")
        String genre;
        @Option(names = "--status")
        BookStatus status;
        @Option(names = "--location-id")
        Long locationId;
        @Option(names = "--page")
        int page = 0;
        @Option(names = "--size")
        int size = 10;

        @Override
        public Integer call() {
            Map<String, String> query = new LinkedHashMap<>();
            query.put("title", title);
            query.put("language", language);
            query.put("genre", genre);
            query.put("status", status == null ? null : status.name());
            query.put("locationId", locationId == null ? null : String.valueOf(locationId));
            query.put("page", String.valueOf(page));
            query.put("size", String.valueOf(size));
            parent.root().printPage(parent.root().client().get("/api/books", query));
            return 0;
        }
    }

    @Command(name = "get", description = "Get a book by id")
    public static class GetBookCommand implements Callable<Integer> {
        @ParentCommand
        BooksCommand parent;

        @Parameters(index = "0", description = "Book id")
        long id;

        @Override
        public Integer call() {
            Output.json(parent.root().client().get("/api/books/" + id, null));
            return 0;
        }
    }

    @Command(name = "add", description = "Add a book")
    public static class AddBookCommand implements Callable<Integer> {
        @ParentCommand
        BooksCommand parent;

        @Option(names = "--title", required = true)
        String title;
        @Option(names = "--author", required = true)
        String author;
        @Option(names = "--isbn")
        String isbn;
        @Option(names = "--published-date", description = "ISO-8601 date (yyyy-MM-dd)")
        LocalDate publishedDate;
        @Option(names = "--genre")
        String genre;
        @Option(names = "--status")
        BookStatus status;
        @Option(names = "--copies", description = "Copies (default 1)")
        int copies = 1;
        @Option(names = "--language")
        String language;
        @Option(names = "--description")
        String description;
        @Option(names = "--location-id")
        Long locationId;

        @Override
        public Integer call() {
            ObjectNode body = new ObjectMapper().createObjectNode();
            body.put("title", title);
            body.put("author", author);
            if (isbn != null) {
                body.put("isbn", isbn);
            }
            if (publishedDate != null) {
                body.putPOJO("publishedDate", publishedDate);
            }
            if (genre != null) {
                body.put("genre", genre);
            }
            if (status != null) {
                body.put("status", status.name());
            }
            body.put("copies", copies);
            if (language != null) {
                body.put("language", language);
            }
            if (description != null) {
                body.put("description", description);
            }
            if (locationId != null) {
                body.put("locationId", locationId);
            }
            Output.json(parent.root().client().post("/api/books", body));
            return 0;
        }
    }

    @Command(name = "update", description = "Update a book (only the given fields)")
    public static class UpdateBookCommand implements Callable<Integer> {
        @ParentCommand
        BooksCommand parent;

        @Parameters(index = "0", description = "Book id")
        long id;
        @Option(names = "--title")
        String title;
        @Option(names = "--author")
        String author;
        @Option(names = "--isbn")
        String isbn;
        @Option(names = "--published-date", description = "ISO-8601 date (yyyy-MM-dd)")
        LocalDate publishedDate;
        @Option(names = "--genre")
        String genre;
        @Option(names = "--status")
        BookStatus status;
        @Option(names = "--copies", description = "Copies (>= 1)")
        int copies = 0;
        @Option(names = "--language")
        String language;
        @Option(names = "--description")
        String description;
        @Option(names = "--location-id")
        Long locationId;

        @Override
        public Integer call() {
            AmelielibCli root = parent.root();
            JsonNode current = root.client().get("/api/books/" + id, null);
            ObjectNode body = (ObjectNode) current.deepCopy();
            if (title != null) {
                body.put("title", title);
            }
            if (author != null) {
                body.put("author", author);
            }
            if (isbn != null) {
                body.put("isbn", isbn);
            }
            if (publishedDate != null) {
                body.putPOJO("publishedDate", publishedDate);
            }
            if (genre != null) {
                body.put("genre", genre);
            }
            if (status != null) {
                body.put("status", status.name());
            }
            if (copies > 0) {
                body.put("copies", copies);
            }
            if (language != null) {
                body.put("language", language);
            }
            if (description != null) {
                body.put("description", description);
            }
            if (locationId != null) {
                body.put("locationId", locationId);
            }
            Output.json(root.client().put("/api/books/" + id, body));
            return 0;
        }
    }

    @Command(name = "delete", description = "Delete a book (400 if it has associated loans)")
    public static class DeleteBookCommand implements Callable<Integer> {
        @ParentCommand
        BooksCommand parent;

        @Parameters(index = "0", description = "Book id")
        long id;

        @Override
        public Integer call() {
            parent.root().client().delete("/api/books/" + id);
            System.out.println("Book " + id + " deleted");
            return 0;
        }
    }
}
