package com.emanuelepaiano.amelielib.mcp;

import com.emanuelepaiano.amelielib.dto.BookRequest;
import com.emanuelepaiano.amelielib.dto.LoanRequest;
import com.emanuelepaiano.amelielib.dto.LocationRequest;
import com.emanuelepaiano.amelielib.dto.MemberRequest;
import com.emanuelepaiano.amelielib.dto.TagRequest;
import com.emanuelepaiano.amelielib.model.BookStatus;
import com.emanuelepaiano.amelielib.model.LoanStatus;
import com.emanuelepaiano.amelielib.service.BookService;
import com.emanuelepaiano.amelielib.service.LoanService;
import com.emanuelepaiano.amelielib.service.LocationService;
import com.emanuelepaiano.amelielib.service.MemberService;
import com.emanuelepaiano.amelielib.service.TagService;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.server.McpSyncServerExchange;
import io.modelcontextprotocol.spec.McpSchema;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

/**
 * AG1: MCP tools exposing the library business operations (books, members,
 * loans, locations, tags) to AI agents over the Streamable HTTP endpoint
 * {@code POST /mcp}.
 * Each tool is a thin wrapper over the existing services; domain errors are
 * returned as error tool results ({@code isError=true}) carrying the service
 * message, so the agent can react without a transport-level failure.
 * AM15 follow-up: tag tools ({@code list_tags}, {@code get_tag},
 * {@code create_tag}, {@code update_tag}, {@code delete_tag}) + {@code tags}
 * in {@code create_book}/{@code update_book} + {@code tag} filter in
 * {@code list_books}.
 */
@Component
public class LibraryMcpTools {

    private static final int DEFAULT_PAGE = 0;
    private static final int DEFAULT_SIZE = 10;

    private final BookService bookService;
    private final MemberService memberService;
    private final LoanService loanService;
    private final LocationService locationService;
    private final TagService tagService;
    private final McpToolSupport support;

    public LibraryMcpTools(BookService bookService, MemberService memberService,
                          LoanService loanService, LocationService locationService,
                          TagService tagService, ObjectMapper objectMapper) {
        this.bookService = bookService;
        this.memberService = memberService;
        this.loanService = loanService;
        this.locationService = locationService;
        this.tagService = tagService;
        this.support = new McpToolSupport(objectMapper);
    }

    /** All tool specifications registered with the MCP server. */
    public List<McpServerFeatures.SyncToolSpecification> specifications() {
        return List.of(
                // ---- books ----
                tool("list_books",
                        "Lists books with optional filters and pagination. Returns a page of book objects.",
                        schema(props(
                                prop("title", "string", "Case-insensitive substring search on title, author or description"),
                                prop("language", "string", "Case-insensitive substring search on language"),
                                prop("genre", "string", "Case-insensitive substring search on genre"),
                                prop("status", "string", "Exact book status", List.of("AVAILABLE", "CHECKED_OUT", "RETURNED")),
                                prop("locationId", "integer", "Exact location ID"),
                                prop("tag", "string", "Exact tag name (case-insensitive)"),
                                prop("page", "integer", "Page index (0-based, default 0)"),
                                prop("size", "integer", "Page size (default 10)"),
                                prop("sort", "string", "Sortable field: title, author, publishedDate, genre, status")),
                        null),
                        (exchange, request) -> support.call(() -> bookService.findAll(
                                support.str(request.arguments(), "title"),
                                support.str(request.arguments(), "language"),
                                support.str(request.arguments(), "genre"),
                                support.enumVal(BookStatus.class, request.arguments(), "status"),
                                support.lng(request.arguments(), "locationId"),
                                support.str(request.arguments(), "tag"),
                                page(request.arguments()),
                                size(request.arguments()),
                                support.str(request.arguments(), "sort")))),

                tool("get_book",
                        "Gets a single book by ID.",
                        schema(props(prop("id", "integer", "Book ID")), List.of("id")),
                        (exchange, request) -> support.call(
                                () -> bookService.findById(support.lng(request.arguments(), "id")))),

                tool("create_book",
                        "Creates a new book. title and author are required; the other fields are optional.",
                        schema(props(
                                prop("title", "string", "Book title (required)"),
                                prop("author", "string", "Book author (required)"),
                                prop("isbn", "string", "ISBN"),
                                prop("publishedDate", "string", "Publication date (ISO-8601, yyyy-MM-dd)"),
                                prop("genre", "string", "Genre"),
                                prop("status", "string", "Book status", List.of("AVAILABLE", "CHECKED_OUT", "RETURNED")),
                                prop("copies", "integer", "Number of copies (>= 1, default 1)"),
                                prop("language", "string", "Language (e.g. \"Italiano\")"),
                                prop("description", "string", "Summary/review (max 4000 characters)"),
                                prop("locationId", "integer", "Existing location ID"),
                                propArray("tags", "Tag names to associate (existing tags; error if a name doesn't exist)")),
                        List.of("title", "author")),
                        (exchange, request) -> support.call(
                                () -> bookService.save(bookRequest(request.arguments())))),

                tool("update_book",
                        "Updates an existing book by ID. title and author are required; absent optional fields keep their current value.",
                        schema(props(
                                prop("id", "integer", "Book ID (required)"),
                                prop("title", "string", "Book title (required)"),
                                prop("author", "string", "Book author (required)"),
                                prop("isbn", "string", "ISBN"),
                                prop("publishedDate", "string", "Publication date (ISO-8601, yyyy-MM-dd)"),
                                prop("genre", "string", "Genre"),
                                prop("status", "string", "Book status", List.of("AVAILABLE", "CHECKED_OUT", "RETURNED")),
                                prop("copies", "integer", "Number of copies (>= 1)"),
                                prop("language", "string", "Language (e.g. \"Italiano\")"),
                                prop("description", "string", "Summary/review (max 4000 characters)"),
                                prop("locationId", "integer", "Existing location ID"),
                                propArray("tags", "Tag names to associate (existing tags; error if a name doesn't exist). Absent → unchanged")),
                        List.of("id", "title", "author")),
                        (exchange, request) -> support.call(() -> bookService.update(
                                support.lng(request.arguments(), "id"), bookRequest(request.arguments())))),

                tool("delete_book",
                        "Deletes a book by ID. Fails if the book has associated loans.",
                        schema(props(prop("id", "integer", "Book ID")), List.of("id")),
                        (exchange, request) -> support.call(() -> {
                            Long id = support.lng(request.arguments(), "id");
                            bookService.delete(id);
                            return Map.of("deleted", true, "id", id);
                        })),

                // ---- members ----
                tool("list_members",
                        "Lists members with optional filters and pagination. Returns a page of member objects.",
                        schema(props(
                                prop("firstName", "string", "Case-insensitive substring search on first name"),
                                prop("lastName", "string", "Case-insensitive substring search on last name"),
                                prop("active", "boolean", "Exact active flag"),
                                prop("page", "integer", "Page index (0-based, default 0)"),
                                prop("size", "integer", "Page size (default 10)"),
                                prop("sort", "string", "Sortable field: firstName, lastName, registrationDate, active")),
                        null),
                        (exchange, request) -> support.call(() -> memberService.findAll(
                                support.str(request.arguments(), "firstName"),
                                support.str(request.arguments(), "lastName"),
                                support.bool(request.arguments(), "active"),
                                page(request.arguments()),
                                size(request.arguments()),
                                support.str(request.arguments(), "sort")))),

                tool("get_member",
                        "Gets a single member by ID.",
                        schema(props(prop("id", "integer", "Member ID")), List.of("id")),
                        (exchange, request) -> support.call(
                                () -> memberService.findById(support.lng(request.arguments(), "id")))),

                tool("create_member",
                        "Creates a new member. firstName, lastName and email are required; the other fields are optional.",
                        schema(props(
                                prop("firstName", "string", "First name (required)"),
                                prop("lastName", "string", "Last name (required)"),
                                prop("email", "string", "Email address (required)"),
                                prop("phone", "string", "Phone number"),
                                prop("street", "string", "Street"),
                                prop("zipCode", "string", "Zip code"),
                                prop("city", "string", "City"),
                                prop("province", "string", "Province"),
                                prop("registrationDate", "string", "Registration date (ISO-8601, yyyy-MM-dd, default today)"),
                                prop("active", "boolean", "Active flag (default true)")),
                        List.of("firstName", "lastName", "email")),
                        (exchange, request) -> support.call(
                                () -> memberService.save(memberRequest(request.arguments())))),

                tool("update_member",
                        "Updates an existing member by ID. firstName, lastName and email are required; absent optional fields keep their current value.",
                        schema(props(
                                prop("id", "integer", "Member ID (required)"),
                                prop("firstName", "string", "First name (required)"),
                                prop("lastName", "string", "Last name (required)"),
                                prop("email", "string", "Email address (required)"),
                                prop("phone", "string", "Phone number"),
                                prop("street", "string", "Street"),
                                prop("zipCode", "string", "Zip code"),
                                prop("city", "string", "City"),
                                prop("province", "string", "Province"),
                                prop("registrationDate", "string", "Registration date (ISO-8601, yyyy-MM-dd)"),
                                prop("active", "boolean", "Active flag (absent: unchanged)")),
                        List.of("id", "firstName", "lastName", "email")),
                        (exchange, request) -> support.call(() -> memberService.update(
                                support.lng(request.arguments(), "id"), memberRequest(request.arguments())))),

                tool("delete_member",
                        "Deletes a member by ID. Fails if the member has associated loans.",
                        schema(props(prop("id", "integer", "Member ID")), List.of("id")),
                        (exchange, request) -> support.call(() -> {
                            Long id = support.lng(request.arguments(), "id");
                            memberService.delete(id);
                            return Map.of("deleted", true, "id", id);
                        })),

                // ---- loans ----
                tool("list_loans",
                        "Lists loans with optional filters and pagination. Returns a page of loan objects.",
                        schema(props(
                                prop("status", "string", "Exact loan status", List.of("PENDING", "RETURNED")),
                                prop("overdue", "boolean", "true: only pending loans past their due date"),
                                prop("q", "string", "Search on book title/author or member first/last name"),
                                prop("page", "integer", "Page index (0-based, default 0)"),
                                prop("size", "integer", "Page size (default 10)"),
                                prop("sort", "string", "Sortable field: id, checkoutDate, dueDate, returnDate, status")),
                        null),
                        (exchange, request) -> support.call(() -> loanService.findAll(
                                support.enumVal(LoanStatus.class, request.arguments(), "status"),
                                support.bool(request.arguments(), "overdue"),
                                support.str(request.arguments(), "q"),
                                page(request.arguments()),
                                size(request.arguments()),
                                support.str(request.arguments(), "sort")))),

                tool("get_loan",
                        "Gets a single loan by ID.",
                        schema(props(prop("id", "integer", "Loan ID")), List.of("id")),
                        (exchange, request) -> support.call(
                                () -> loanService.findById(support.lng(request.arguments(), "id")))),

                tool("checkout_book",
                        "Checks a book out to a member (atomic). Dates are optional: dueDate defaults to checkout + the configured loan period.",
                        schema(props(
                                prop("bookId", "integer", "Book ID (required)"),
                                prop("memberId", "integer", "Member ID (required)"),
                                prop("checkoutDate", "string", "Checkout date (ISO-8601, yyyy-MM-dd, default today)"),
                                prop("dueDate", "string", "Due date (ISO-8601, yyyy-MM-dd)")),
                        List.of("bookId", "memberId")),
                        (exchange, request) -> support.call(() -> loanService.save(loanRequest(request.arguments())))),

                tool("return_loan",
                        "Returns a pending loan by ID (atomic).",
                        schema(props(prop("loanId", "integer", "Loan ID")), List.of("loanId")),
                        (exchange, request) -> support.call(
                                () -> loanService.returnLoan(support.lng(request.arguments(), "loanId")))),

                tool("extend_loan",
                        "Extends a pending, not-overdue loan to a new due date later than the current one.",
                        schema(props(
                                prop("loanId", "integer", "Loan ID (required)"),
                                prop("dueDate", "string", "New due date (ISO-8601, yyyy-MM-dd, required)")),
                        List.of("loanId", "dueDate")),
                        (exchange, request) -> support.call(() -> loanService.extend(
                                support.lng(request.arguments(), "loanId"),
                                support.date(request.arguments(), "dueDate")))),

                // ---- locations ----
                tool("list_locations",
                        "Lists locations with an optional filter and pagination. Returns a page of location objects.",
                        schema(props(
                                prop("q", "string", "Case-insensitive substring search on name or corridor"),
                                prop("page", "integer", "Page index (0-based, default 0)"),
                                prop("size", "integer", "Page size (default 10)")),
                        null),
                        (exchange, request) -> support.call(() -> locationService.findAll(
                                support.str(request.arguments(), "q"),
                                page(request.arguments()),
                                size(request.arguments())))),

                tool("get_location",
                        "Gets a single location by ID.",
                        schema(props(prop("id", "integer", "Location ID")), List.of("id")),
                        (exchange, request) -> support.call(
                                () -> locationService.findById(support.lng(request.arguments(), "id")))),

                tool("create_location",
                        "Creates a new location. name is required; corridor is optional.",
                        schema(props(
                                prop("name", "string", "Location name (required, e.g. \"Scaffale 3\")"),
                                prop("corridor", "string", "Corridor (optional, e.g. \"Corridoio A\")")),
                        List.of("name")),
                        (exchange, request) -> support.call(
                                () -> locationService.save(locationRequest(request.arguments())))),

                tool("update_location",
                        "Updates an existing location by ID. name is required; absent corridor removes it.",
                        schema(props(
                                prop("id", "integer", "Location ID (required)"),
                                prop("name", "string", "Location name (required)"),
                                prop("corridor", "string", "Corridor (optional; absent removes it)")),
                        List.of("id", "name")),
                        (exchange, request) -> support.call(() -> locationService.update(
                                support.lng(request.arguments(), "id"), locationRequest(request.arguments())))),

                tool("delete_location",
                        "Deletes a location by ID. Fails if there are books placed there.",
                        schema(props(prop("id", "integer", "Location ID")), List.of("id")),
                        (exchange, request) -> support.call(() -> {
                            Long id = support.lng(request.arguments(), "id");
                            locationService.delete(id);
                            return Map.of("deleted", true, "id", id);
                        })),

                // ---- tags (AM15 follow-up) ----
                tool("list_tags",
                        "Lists tags with an optional filter and pagination. Returns a page of tag objects, each with its bookCount.",
                        schema(props(
                                prop("q", "string", "Case-insensitive substring search on name"),
                                prop("page", "integer", "Page index (0-based, default 0)"),
                                prop("size", "integer", "Page size (default 10)")),
                        null),
                        (exchange, request) -> support.call(() -> tagService.findAll(
                                support.str(request.arguments(), "q"),
                                page(request.arguments()),
                                size(request.arguments())))),

                tool("get_tag",
                        "Gets a single tag by ID.",
                        schema(props(prop("id", "integer", "Tag ID")), List.of("id")),
                        (exchange, request) -> support.call(
                                () -> tagService.findById(support.lng(request.arguments(), "id")))),

                tool("create_tag",
                        "Creates a new tag. name is required (max 50 characters, normalized to lowercase, unique).",
                        schema(props(prop("name", "string", "Tag name (required, max 50 characters)")),
                                List.of("name")),
                        (exchange, request) -> support.call(
                                () -> tagService.save(new TagRequest(support.str(request.arguments(), "name"))))),

                tool("update_tag",
                        "Renames an existing tag by ID. name is required (max 50 characters, unique).",
                        schema(props(
                                prop("id", "integer", "Tag ID (required)"),
                                prop("name", "string", "New tag name (required, max 50 characters)")),
                        List.of("id", "name")),
                        (exchange, request) -> support.call(() -> tagService.update(
                                support.lng(request.arguments(), "id"),
                                new TagRequest(support.str(request.arguments(), "name"))))),

                tool("delete_tag",
                        "Deletes a tag by ID and removes its associations from the books that use it.",
                        schema(props(prop("id", "integer", "Tag ID")), List.of("id")),
                        (exchange, request) -> support.call(() -> {
                            Long id = support.lng(request.arguments(), "id");
                            tagService.delete(id);
                            return Map.of("deleted", true, "id", id);
                        })));
    }

    // ---- DTO builders from tool arguments --------------------------------------

    private BookRequest bookRequest(Map<String, Object> args) {
        return new BookRequest(
                support.str(args, "title"),
                support.str(args, "author"),
                support.str(args, "isbn"),
                support.date(args, "publishedDate"),
                support.str(args, "genre"),
                support.enumVal(BookStatus.class, args, "status"),
                support.intVal(args, "copies"),
                support.str(args, "language"),
                support.str(args, "description"),
                support.lng(args, "locationId"),
                support.strList(args, "tags"));
    }

    private MemberRequest memberRequest(Map<String, Object> args) {
        return new MemberRequest(
                support.str(args, "firstName"),
                support.str(args, "lastName"),
                support.str(args, "email"),
                support.str(args, "phone"),
                support.str(args, "street"),
                support.str(args, "zipCode"),
                support.str(args, "city"),
                support.str(args, "province"),
                support.date(args, "registrationDate"),
                support.bool(args, "active"));
    }

    private LoanRequest loanRequest(Map<String, Object> args) {
        return new LoanRequest(
                support.lng(args, "bookId"),
                support.lng(args, "memberId"),
                support.date(args, "checkoutDate"),
                support.date(args, "dueDate"));
    }

    private LocationRequest locationRequest(Map<String, Object> args) {
        String name = support.str(args, "name");
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name is required");
        }
        return new LocationRequest(name, support.str(args, "corridor"));
    }

    // ---- schema helpers ----------------------------------------------------------

    private static int page(Map<String, Object> args) {
        Integer v = args.get("page") instanceof Number n ? n.intValue() : null;
        return v == null ? DEFAULT_PAGE : v;
    }

    private static int size(Map<String, Object> args) {
        Integer v = args.get("size") instanceof Number n ? n.intValue() : null;
        return v == null ? DEFAULT_SIZE : v;
    }

    private static McpServerFeatures.SyncToolSpecification tool(
            String name, String description, Map<String, Object> schema,
            BiFunction<McpSyncServerExchange, McpSchema.CallToolRequest, McpSchema.CallToolResult> handler) {
        return new McpServerFeatures.SyncToolSpecification(
                McpSchema.Tool.builder().name(name).description(description).inputSchema(schema).build(),
                handler);
    }

    private static Map<String, Object> schema(Map<String, Object> properties, List<String> required) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        if (required != null && !required.isEmpty()) {
            schema.put("required", required);
        }
        return schema;
    }

    private static Map<String, Object> props(Map<String, Object>... props) {
        Map<String, Object> properties = new LinkedHashMap<>();
        for (Map<String, Object> prop : props) {
            properties.put((String) prop.remove("name"), prop);
        }
        return properties;
    }

    private static Map<String, Object> prop(String name, String type, String description) {
        return prop(name, type, description, null);
    }

    private static Map<String, Object> prop(String name, String type, String description,
                                            List<String> enumValues) {
        Map<String, Object> prop = new LinkedHashMap<>();
        prop.put("name", name);
        prop.put("type", type);
        prop.put("description", description);
        if (enumValues != null) {
            prop.put("enum", enumValues);
        }
        return prop;
    }

    private static Map<String, Object> propArray(String name, String description) {
        Map<String, Object> prop = new LinkedHashMap<>();
        prop.put("name", name);
        prop.put("type", "array");
        prop.put("items", Map.of("type", "string"));
        prop.put("description", description);
        return prop;
    }
}
