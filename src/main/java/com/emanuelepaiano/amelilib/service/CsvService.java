package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.dto.CsvImportResponse;
import com.emanuelepaiano.amelielib.exception.BusinessException;
import com.emanuelepaiano.amelielib.model.Book;
import com.emanuelepaiano.amelielib.model.BookStatus;
import com.emanuelepaiano.amelielib.model.Location;
import com.emanuelepaiano.amelielib.model.Loan;
import com.emanuelepaiano.amelielib.model.LoanStatus;
import com.emanuelepaiano.amelielib.model.Member;
import com.emanuelepaiano.amelielib.model.Tag;
import com.emanuelepaiano.amelielib.repository.BookRepository;
import com.emanuelepaiano.amelielib.repository.LocationRepository;
import com.emanuelepaiano.amelielib.repository.LoanRepository;
import com.emanuelepaiano.amelielib.repository.MemberRepository;
import com.emanuelepaiano.amelielib.repository.TagRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * AM10 (TAM10.1): export/import CSV delle tabelle libri/iscritti/prestiti.
 * AM12 (TAM12.1): il carattere separatore di colonne è configurabile nelle
 * impostazioni avanzate (default virgola) — export e import lo usano
 * entrambi, così il round-trip export→import resta coerente.
 *
 * <p>Export: CSV UTF-8 <b>con BOM</b> (compatibilità Excel con gli accenti),
 * tutte le righe (no paginazione), ordinate per ID. Le colonne usano nomi
 * canonici in inglese, stabili e non tradotti:
 * <ul>
 *   <li>books: {@code title, author, isbn, publishedDate, genre, language, copies, status, description, location, tags}
 *       ({@code location} = display composto della posizione, vuoto se assente;
 *       {@code tags} = nomi dei tag uniti con {@code ;}, separatore fisso
 *       distinto dal delimiter configurabile, vuoto se assente)</li>
 *   <li>members: {@code firstName, lastName, email, active, registrationDate}</li>
 *   <li>loans: {@code bookId, memberId, checkoutDate, dueDate, returnDate, status} (solo export)</li>
 * </ul>
 *
 * <p>Import (libri e iscritti): <b>atomico</b> — prima di tutto viene validata
 * ogni riga; se anche una sola è invalida → 400 con il dettaglio per riga
 * ("Riga N: motivo", la riga 1 è l'intestazione) e nessun dato viene scritto.
 * Le colonne extra (es. {@code id}) sono ignorate; le date sono ISO-8601;
 * {@code status}/{@code active} sono case-insensitive; i valori vuoti usano
 * i default del dominio (copies 1, status AVAILABLE, active true,
 * registrazione di oggi).
 */
@Service
public class CsvService {

    /** BOM UTF-8, così Excel apre il file con gli accenti corretti. */
    static final String BOM = "\uFEFF";

    /** Intestazioni canoniche (nomi in inglese, stabili e non tradotti). */
    static final List<String> BOOK_COLUMNS = List.of("title", "author", "isbn", "publishedDate",
            "genre", "language", "copies", "status", "description", "location", "tags");
    static final List<String> MEMBER_COLUMNS = List.of("firstName", "lastName", "email",
            "active", "registrationDate");
    static final List<String> LOAN_COLUMNS = List.of("bookId", "memberId", "checkoutDate",
            "dueDate", "returnDate", "status");

    /** Numero massimo di errori per riga inclusi nel messaggio 400. */
    private static final int MAX_ERRORS = 10;

    /** Limite lunghezza description (stesso @Size del BookRequest). */
    private static final int MAX_DESCRIPTION = 4000;

    /** Controllo formato email (stessa intent della {@code @Email} al create). */
    private static final Pattern EMAIL_FORMAT = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final BookRepository bookRepository;
    private final MemberRepository memberRepository;
    private final LoanRepository loanRepository;
    private final LocationRepository locationRepository;
    private final TagRepository tagRepository;
    private final CsvConfigProvider csvConfig;

    public CsvService(BookRepository bookRepository, MemberRepository memberRepository,
                      LoanRepository loanRepository, LocationRepository locationRepository,
                      TagRepository tagRepository, CsvConfigProvider csvConfig) {
        this.bookRepository = bookRepository;
        this.memberRepository = memberRepository;
        this.loanRepository = loanRepository;
        this.locationRepository = locationRepository;
        this.tagRepository = tagRepository;
        this.csvConfig = csvConfig;
    }

    // --- Export ---

    /** Esporta tutti i libri in CSV (tutte le righe, ordinate per ID). */
    public String exportBooks() {
        List<Book> books = bookRepository.findAll().stream()
                .sorted(Comparator.comparing(Book::getId))
                .toList();
        Map<Long, String> locations = locationDisplayNames(books.stream()
                .map(Book::getLocationId).filter(Objects::nonNull).distinct().toList());
        // AM15: nomi dei tag per libro (una sola query batch per tutti i libri)
        Map<Long, List<String>> tagsByBook = tagNamesByBook(books);

        String separator = csvConfig.csvDelimiter();
        List<String> lines = new ArrayList<>();
        lines.add(header(BOOK_COLUMNS, separator));
        for (Book b : books) {
            // AM15: i tag sono uniti con `;` (separatore fisso, distinto dal delimiter)
            String tagsJoined = tagsByBook.getOrDefault(b.getId(), List.of())
                    .stream().collect(Collectors.joining(";"));
            lines.add(String.join(separator, new String[]{
                    escape(b.getTitle(), separator), escape(b.getAuthor(), separator), escape(b.getIsbn(), separator),
                    date(b.getPublishedDate()), escape(b.getGenre(), separator), escape(b.getLanguage(), separator),
                    String.valueOf(b.copiesOrOne()),
                    escape(b.getStatus() == null ? null : b.getStatus().name(), separator),
                    escape(b.getDescription(), separator),
                    escape(b.getLocationId() == null ? null : locations.get(b.getLocationId()), separator),
                    escape(tagsJoined, separator)
            }));
        }
        return BOM + String.join("\n", lines);
    }

    /** AM15: nomi dei tag per libro (una sola query batch per tutti i libri). */
    private Map<Long, List<String>> tagNamesByBook(List<Book> books) {
        List<Long> ids = books.stream().map(Book::getId).toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<String>> byBook = new LinkedHashMap<>();
        for (Object[] row : bookRepository.findTagNamesByBookIds(ids)) {
            Long bookId = (Long) row[0];
            byBook.computeIfAbsent(bookId, k -> new ArrayList<>()).add((String) row[1]);
        }
        return byBook;
    }

    /** Esporta tutti gli iscritti in CSV (tutte le righe, ordinate per ID). */
    public String exportMembers() {
        List<Member> members = memberRepository.findAll().stream()
                .sorted(Comparator.comparing(Member::getId))
                .toList();

        String separator = csvConfig.csvDelimiter();
        List<String> lines = new ArrayList<>();
        lines.add(header(MEMBER_COLUMNS, separator));
        for (Member m : members) {
            lines.add(String.join(separator, new String[]{
                    escape(m.getFirstName(), separator), escape(m.getLastName(), separator), escape(m.getEmail(), separator),
                    String.valueOf(m.isActive()), date(m.getRegistrationDate())
            }));
        }
        return BOM + String.join("\n", lines);
    }

    /** Esporta tutti i prestiti in CSV (tutte le righe, ordinate per ID). */
    public String exportLoans() {
        List<Loan> loans = loanRepository.findAll().stream()
                .sorted(Comparator.comparing(Loan::getId))
                .toList();

        String separator = csvConfig.csvDelimiter();
        List<String> lines = new ArrayList<>();
        lines.add(header(LOAN_COLUMNS, separator));
        for (Loan l : loans) {
            lines.add(String.join(separator, new String[]{
                    String.valueOf(l.getBookId()), String.valueOf(l.getMemberId()),
                    date(l.getCheckoutDate()), date(l.getDueDate()), date(l.getReturnDate()),
                    escape(l.getStatus() == null ? null : l.getStatus().name(), separator)
            }));
        }
        return BOM + String.join("\n", lines);
    }

    // --- Import ---

    /**
     * Importa i libri da un CSV: prima valida tutte le righe (una sola
     * invalida → 400 con il dettaglio per riga, nessun dato scritto), poi
     * crea tutte le entità in una sola transazione con gli ID assegnati dal
     * database.
     */
    @Transactional
    public CsvImportResponse importBooks(MultipartFile file) {
        List<List<String>> rows = readCsv(file);
        Map<String, Integer> col = columns(rows, List.of("title", "author"));

        Map<String, Long> locations = locationRepository.findAll().stream()
                .collect(Collectors.toMap(Location::displayName, Location::getId));
        // AM15: i tag esistenti, indicizzati per nome normalizzato (lowercase)
        Map<String, Tag> tagsByName = tagRepository.findAll().stream()
                .collect(Collectors.toMap(t -> t.getName().toLowerCase(Locale.ROOT), t -> t));

        List<BookRow> validated = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        for (int i = 1; i < rows.size(); i++) {
            List<String> r = rows.get(i);
            if (isBlankRow(r)) {
                continue;
            }
            // La riga 1 è l'intestazione: la prima riga di dati è la riga 2 (come in Excel)
            int row = i + 1;
            String title = value(r, col, "title");
            String author = value(r, col, "author");
            String isbn = value(r, col, "isbn");
            String genre = value(r, col, "genre");
            String language = value(r, col, "language");
            String description = value(r, col, "description");
            String locationName = value(r, col, "location");

            boolean valid = true;
            if (title == null) {
                errors.add(rowError(row, "title mancante"));
                valid = false;
            }
            if (author == null) {
                errors.add(rowError(row, "author mancante"));
                valid = false;
            }
            LocalDate publishedDate = null;
            String publishedRaw = value(r, col, "publishedDate");
            if (publishedRaw != null) {
                try {
                    publishedDate = LocalDate.parse(publishedRaw);
                } catch (DateTimeParseException e) {
                    errors.add(rowError(row, "publishedDate non valida (attesa ISO-8601 yyyy-MM-dd)"));
                    valid = false;
                }
            }
            int copies = 1;
            String copiesRaw = value(r, col, "copies");
            if (copiesRaw != null) {
                try {
                    copies = Integer.parseInt(copiesRaw);
                    if (copies < 1) {
                        errors.add(rowError(row, "copies non valida (atteso intero ≥ 1)"));
                        valid = false;
                    }
                } catch (NumberFormatException e) {
                    errors.add(rowError(row, "copies non valida (atteso intero ≥ 1)"));
                    valid = false;
                }
            }
            BookStatus status;
            String statusRaw = value(r, col, "status");
            if (statusRaw == null) {
                status = BookStatus.AVAILABLE; // default per i nuovi libri
            } else {
                try {
                    status = BookStatus.valueOf(statusRaw.toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException e) {
                    errors.add(rowError(row, "status \"" + statusRaw + "\" non valido"));
                    status = null;
                }
            }
            if (description != null && description.length() > MAX_DESCRIPTION) {
                errors.add(rowError(row, "description oltre " + MAX_DESCRIPTION + " caratteri"));
                valid = false;
            }
            Long locationId = null;
            if (locationName != null) {
                locationId = locations.get(locationName);
                if (locationId == null) {
                    errors.add(rowError(row, "posizione \"" + locationName + "\" non trovata"));
                    valid = false;
                }
            }
            // AM15: i tag sono uniti con `;` (separatore fisso, distinto dal delimiter);
            // ogni tag deve esistere già nel database (a differenza del backup, che crea i tag mancanti)
            List<Tag> tags = new ArrayList<>();
            String tagsRaw = value(r, col, "tags");
            if (tagsRaw != null) {
                for (String name : tagsRaw.split(";")) {
                    String trimmed = name.trim();
                    if (trimmed.isEmpty()) {
                        continue;
                    }
                    Tag tag = tagsByName.get(trimmed.toLowerCase(Locale.ROOT));
                    if (tag == null) {
                        errors.add(rowError(row, "tag \"" + trimmed + "\" non esiste"));
                        valid = false;
                    } else {
                        tags.add(tag);
                    }
                }
            }
            if (!valid || status == null) {
                continue;
            }
            validated.add(new BookRow(title, author, isbn, publishedDate, genre, language,
                    copies, status, description, locationId, tags));
        }

        if (!errors.isEmpty()) {
            throw new BusinessException("Import CSV non valido: " + detail(errors));
        }

        for (BookRow b : validated) {
            Book book = new Book();
            book.setTitle(b.title());
            book.setAuthor(b.author());
            book.setIsbn(b.isbn());
            book.setPublishedDate(b.publishedDate());
            book.setGenre(b.genre());
            book.setStatus(b.status());
            book.setCopies(b.copies());
            book.setLanguage(b.language());
            book.setDescription(b.description());
            book.setLocationId(b.locationId());
            if (!b.tags().isEmpty()) {
                book.setTags(new HashSet<>(b.tags()));
            }
            bookRepository.save(book);
        }
        return new CsvImportResponse(validated.size());
    }

    /**
     * Importa gli iscritti da un CSV: stesso pattern atomico di
     * {@link #importBooks(MultipartFile)}.
     */
    @Transactional
    public CsvImportResponse importMembers(MultipartFile file) {
        List<List<String>> rows = readCsv(file);
        Map<String, Integer> col = columns(rows, List.of("firstName", "lastName", "email"));

        List<MemberRow> validated = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        for (int i = 1; i < rows.size(); i++) {
            List<String> r = rows.get(i);
            if (isBlankRow(r)) {
                continue;
            }
            int row = i + 1;
            String firstName = value(r, col, "firstName");
            String lastName = value(r, col, "lastName");
            String email = value(r, col, "email");

            boolean valid = true;
            if (firstName == null) {
                errors.add(rowError(row, "firstName mancante"));
                valid = false;
            }
            if (lastName == null) {
                errors.add(rowError(row, "lastName mancante"));
                valid = false;
            }
            if (email == null) {
                errors.add(rowError(row, "email mancante"));
                valid = false;
            } else if (!EMAIL_FORMAT.matcher(email).matches()) {
                errors.add(rowError(row, "email \"" + email + "\" non valida"));
                valid = false;
            }
            LocalDate registrationDate = null;
            String regRaw = value(r, col, "registrationDate");
            if (regRaw != null) {
                try {
                    registrationDate = LocalDate.parse(regRaw);
                } catch (DateTimeParseException e) {
                    errors.add(rowError(row, "registrationDate non valida (attesa ISO-8601 yyyy-MM-dd)"));
                    valid = false;
                }
            }
            boolean active = true; // default per i nuovi iscritti
            String activeRaw = value(r, col, "active");
            if (activeRaw != null) {
                String a = activeRaw.toLowerCase(Locale.ROOT);
                if (a.equals("true")) {
                    active = true;
                } else if (a.equals("false")) {
                    active = false;
                } else {
                    errors.add(rowError(row, "active non valida (attesa true/false)"));
                    valid = false;
                }
            }
            if (!valid) {
                continue;
            }
            validated.add(new MemberRow(firstName, lastName, email, active, registrationDate));
        }

        if (!errors.isEmpty()) {
            throw new BusinessException("Import CSV non valido: " + detail(errors));
        }

        for (MemberRow m : validated) {
            Member member = new Member();
            member.setFirstName(m.firstName());
            member.setLastName(m.lastName());
            member.setEmail(m.email());
            member.setRegistrationDate(m.registrationDate() != null ? m.registrationDate() : LocalDate.now());
            member.setActive(m.active());
            memberRepository.save(member);
        }
        return new CsvImportResponse(validated.size());
    }

    // --- CSV format/parse ---

    /** Lettura del file e parsing CSV (UTF-8, BOM opzionale, campi tra virgolette). */
    private List<List<String>> readCsv(MultipartFile file) {
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BusinessException("Impossibile leggere il file CSV");
        }
        String text = new String(bytes, StandardCharsets.UTF_8);
        if (text.startsWith(BOM)) {
            text = text.substring(1);
        }
        return parse(text, csvConfig.csvDelimiter());
    }

    /**
     * Parsing RFC-4180 (sottosetto): campi separati dal separatore
     * configurato (default virgola), i campi tra virgolette possono
     * contenere separatore/virgolette (raddoppiate) e a capo; le terminazioni
     * CRLF e LF sono equivalenti.
     */
    static List<List<String>> parse(String text, String separator) {
        List<List<String>> rows = new ArrayList<>();
        List<String> current = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    field.append(c);
                }
            } else if (c == '"' && field.length() == 0) {
                inQuotes = true;
            } else if (c == separator.charAt(0)) {
                current.add(field.toString());
                field.setLength(0);
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    i++;
                }
                current.add(field.toString());
                field.setLength(0);
                rows.add(current);
                current = new ArrayList<>();
            } else {
                field.append(c);
            }
        }
        if (field.length() > 0 || !current.isEmpty()) {
            current.add(field.toString());
            rows.add(current);
        }
        return rows;
    }

    /** Display delle posizioni usate dai libri (una sola query batch). */
    private Map<Long, String> locationDisplayNames(List<Long> locationIds) {
        if (locationIds.isEmpty()) {
            return Map.of();
        }
        return locationRepository.findAllById(locationIds).stream()
                .collect(Collectors.toMap(Location::getId, Location::displayName));
    }

    /** Escaping CSV: il campo viene racchiuso tra virgolette se contiene il separatore, virgoletta o a capo. */
    static String escape(String value, String separator) {
        if (value == null) {
            return "";
        }
        if (value.indexOf(separator) >= 0 || value.indexOf('"') >= 0
                || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0) {
            return '"' + value.replace("\"", "\"\"") + '"';
        }
        return value;
    }

    /** Indice delle colonne dell'intestazione; colonna obbligatoria assente → 400. */
    private Map<String, Integer> columns(List<List<String>> rows, List<String> required) {
        if (rows.isEmpty()) {
            throw new BusinessException("Import CSV non valido: file vuoto");
        }
        Map<String, Integer> map = new LinkedHashMap<>();
        for (int i = 0; i < rows.get(0).size(); i++) {
            String name = rows.get(0).get(i);
            if (name != null && !name.isBlank()) {
                map.putIfAbsent(name.trim(), i);
            }
        }
        for (String name : required) {
            if (!map.containsKey(name)) {
                throw new BusinessException("Import CSV non valido: colonna obbligatoria '" + name + "' mancante");
            }
        }
        return map;
    }

    /** Intestazione (già escape, i nomi canonici non hanno caratteri speciali). */
    private static String header(List<String> columns, String separator) {
        return String.join(separator, columns);
    }

    /** Campo della riga: indice dall'intestazione; vuoto/assente → null (già trimmato). */
    private static String value(List<String> row, Map<String, Integer> columns, String name) {
        Integer i = columns.get(name);
        if (i == null || i >= row.size()) {
            return null;
        }
        String v = row.get(i);
        if (v == null || v.isBlank()) {
            return null;
        }
        return v.trim();
    }

    /** Riga di dati completamente vuota (es. a capo finale): ignoralata. */
    private static boolean isBlankRow(List<String> row) {
        return row.size() == 1 && row.get(0) != null && row.get(0).isBlank();
    }

    /** Data ISO-8601 o vuoto. */
    private static String date(LocalDate d) {
        return d == null ? "" : d.toString();
    }

    /** Messaggio errore per riga: "Riga N: motivo" (la riga 1 è l'intestazione). */
    private static String rowError(int row, String message) {
        return "Riga " + row + ": " + message;
    }

    /** Messaggio 400: i primi MAX_ERRORS errori, con il conteggio degli altri. */
    private static String detail(List<String> errors) {
        String joined = String.join("; ", errors.stream().limit(MAX_ERRORS).toList());
        if (errors.size() > MAX_ERRORS) {
            joined += " … e altri " + (errors.size() - MAX_ERRORS) + " errori";
        }
        return joined;
    }

    /** Riga libri validata per la fase di scrittura. */
    private record BookRow(String title, String author, String isbn, LocalDate publishedDate,
                           String genre, String language, int copies, BookStatus status,
                           String description, Long locationId, List<Tag> tags) {
    }

    /** Riga iscritti validata per la fase di scrittura. */
    private record MemberRow(String firstName, String lastName, String email,
                             boolean active, LocalDate registrationDate) {
    }
}
