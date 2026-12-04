package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.dto.BackupExportResponse;
import com.emanuelepaiano.amelielib.dto.BackupImportRequest;
import com.emanuelepaiano.amelielib.dto.BackupImportResponse;
import com.emanuelepaiano.amelielib.exception.BusinessException;
import com.emanuelepaiano.amelielib.model.Book;
import com.emanuelepaiano.amelielib.model.BookStatus;
import com.emanuelepaiano.amelielib.model.Loan;
import com.emanuelepaiano.amelielib.model.LoanStatus;
import com.emanuelepaiano.amelielib.model.Member;
import com.emanuelepaiano.amelielib.model.Role;
import com.emanuelepaiano.amelielib.model.Tag;
import com.emanuelepaiano.amelielib.model.User;
import com.emanuelepaiano.amelielib.repository.BookRepository;
import com.emanuelepaiano.amelielib.repository.LoanRepository;
import com.emanuelepaiano.amelielib.repository.MemberRepository;
import com.emanuelepaiano.amelielib.repository.TagRepository;
import com.emanuelepaiano.amelielib.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * AM5 (TAM5.1): backup completo dei dati — esportazione (JSON: books,
 * members, loans, users con gli ID correnti) e importazione atomica.
 *
 * <p>Export: i prestiti riferiscono gli ID del backup; gli utenti includono
 * salt e hash SHA-256 della password (mai in chiaro) e l'eventuale avatar,
 * così la migrazione tra engine di DB (AM3) è completa.
 *
 * <p>Import: prima di tutto viene validata ogni riga — se anche una sola è
 * invalida → 400 con il dettaglio per riga e nessun dato viene scritto (nessun
 * import parziale). Le entità vengono poi create in una sola transazione con
 * gli ID riassegnati dal database; i riferimenti dei prestiti
 * (bookId/memberId) vengono rimappati sugli ID importati, quindi l'import può
 * avvenire anche su un database non vuoto (libri/iscritti/prestiti vengono
 * aggiunti, mai sovrascritti).
 *
 * <p>Gli utenti sono identificati dall'username: se esiste già nel database
 * viene <b>aggiornato</b> (salt, hash, ruolo, attivo, avatar, createdAt) —
 * necessario per la migrazione tra engine, dove il DB di destinazione ha già
 * l'utente di seed {@code admin} (Decisione di design S43).
 *
 * <p>AM15: ogni libro include i nomi dei suoi tag (ordinati). All'import i
 * tag sono identificati dal nome: se esiste già nel database viene riusato,
 * altrimenti viene creato (upsert per nome normalizzato).
 */
@Service
public class BackupService {

    /** Versione del formato del backup (estendibile in futuro). */
    static final int BACKUP_VERSION = 1;

    /** Numero massimo di errori per riga inclusi nel messaggio 400. */
    private static final int MAX_ERRORS = 10;

    /** Limite lunghezza nome tag (stesso @Size dell'entità {@link Tag}). */
    private static final int MAX_TAG_NAME = 50;

    /** Controllo formato email (stessa intent della {@code @Email} al create). */
    private static final Pattern EMAIL_FORMAT = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final BookRepository bookRepository;
    private final MemberRepository memberRepository;
    private final LoanRepository loanRepository;
    private final UserRepository userRepository;
    private final TagRepository tagRepository;

    public BackupService(BookRepository bookRepository, MemberRepository memberRepository,
                         LoanRepository loanRepository, UserRepository userRepository,
                         TagRepository tagRepository) {
        this.bookRepository = bookRepository;
        this.memberRepository = memberRepository;
        this.loanRepository = loanRepository;
        this.userRepository = userRepository;
        this.tagRepository = tagRepository;
    }

    /** Esporta tutti i dati con gli ID correnti (ordinati per id, output deterministico). */
    public BackupExportResponse export() {
        List<Book> allBooks = bookRepository.findAll();
        Map<Long, List<String>> tagsByBook = tagNamesByBook(allBooks);
        List<BackupExportResponse.BookDto> books = allBooks.stream()
                .sorted(Comparator.comparing(Book::getId))
                .map(b -> new BackupExportResponse.BookDto(
                        b.getId(), b.getTitle(), b.getAuthor(), b.getIsbn(),
                        b.getPublishedDate(), b.getGenre(), b.getStatus(),
                        b.copiesOrOne(), b.getLanguage(),
                        tagsByBook.getOrDefault(b.getId(), List.of())))
                .toList();

        List<BackupExportResponse.MemberDto> members = memberRepository.findAll().stream()
                .sorted(Comparator.comparing(Member::getId))
                .map(m -> new BackupExportResponse.MemberDto(
                        m.getId(), m.getFirstName(), m.getLastName(), m.getEmail(),
                        m.getPhone(), m.getStreet(), m.getZipCode(), m.getCity(), m.getProvince(),
                        m.getRegistrationDate(), m.isActive()))
                .toList();

        List<BackupExportResponse.LoanDto> loans = loanRepository.findAll().stream()
                .sorted(Comparator.comparing(Loan::getId))
                .map(l -> new BackupExportResponse.LoanDto(
                        l.getId(), l.getBookId(), l.getMemberId(),
                        l.getCheckoutDate(), l.getDueDate(), l.getReturnDate(), l.getStatus()))
                .toList();

        List<BackupExportResponse.UserDto> users = userRepository.findAll().stream()
                .sorted(Comparator.comparing(User::getId))
                .map(u -> new BackupExportResponse.UserDto(
                        u.getId(), u.getUsername(), u.getRole(), u.isActive(),
                        u.getSalt(), u.getPasswordHash(), u.getAvatar(), u.getCreatedAt()))
                .toList();

        return new BackupExportResponse(BACKUP_VERSION, LocalDateTime.now(), books, members, loans, users);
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

    /**
     * Importa un backup: prima valida tutte le righe (una sola invalida → 400
     * con dettaglio per riga, nessun dato scritto), poi crea tutte le entità
     * in una sola transazione riassegnando gli ID dal database e rimappando
     * i riferimenti dei prestiti sugli ID importati.
     */
    @Transactional
    public BackupImportResponse importData(BackupImportRequest request) {
        if (request.books() == null) throw new BusinessException("Import non valida: sezione books mancante");
        if (request.members() == null) throw new BusinessException("Import non valida: sezione members mancante");
        if (request.loans() == null) throw new BusinessException("Import non valida: sezione loans mancante");
        if (request.users() == null) throw new BusinessException("Import non valida: sezione users mancante");

        List<String> errors = new ArrayList<>();
        Map<Long, BackupImportRequest.BookImport> books = validateBooks(request.books(), errors);
        Map<Long, BackupImportRequest.MemberImport> members = validateMembers(request.members(), errors);
        validateLoans(request.loans(), books.keySet(), members.keySet(), errors);
        validateUsers(request.users(), errors);

        if (!errors.isEmpty()) {
            throw new BusinessException("Import non valida: " + detail(errors));
        }

        // Applicazione atomica: ID riassegnati dal database, riferimenti rimappati
        Map<Long, Long> importedBookIds = new LinkedHashMap<>();
        // AM15: i tag sono identificati dal nome — se esiste già nel database
        // viene riusato, altrimenti viene creato (upsert per nome normalizzato).
        Map<String, Tag> tagsByName = new HashMap<>();
        for (BackupImportRequest.BookImport in : books.values()) {
            Book book = new Book();
            book.setTitle(in.title().trim());
            book.setAuthor(in.author().trim());
            book.setIsbn(in.isbn());
            book.setPublishedDate(parseDate(in.publishedDate()));
            book.setGenre(in.genre());
            book.setStatus(parseEnum(BookStatus.class, in.status()));
            book.setCopies(in.copies() == null ? 1 : in.copies());
            book.setLanguage(in.language());
            if (in.tags() != null) {
                Set<Tag> tags = new HashSet<>();
                for (String name : in.tags()) {
                    String normalized = name.trim().toLowerCase(Locale.ROOT);
                    Tag tag = tagsByName.get(normalized);
                    if (tag == null) {
                        tag = tagRepository.findByName(normalized);
                        if (tag == null) {
                            tag = tagRepository.save(new Tag(normalized));
                        }
                        tagsByName.put(normalized, tag);
                    }
                    tags.add(tag);
                }
                book.setTags(tags);
            }
            importedBookIds.put(in.id(), bookRepository.save(book).getId());
        }

        Map<Long, Long> importedMemberIds = new LinkedHashMap<>();
        for (BackupImportRequest.MemberImport in : members.values()) {
            Member member = new Member();
            member.setFirstName(in.firstName().trim());
            member.setLastName(in.lastName().trim());
            member.setEmail(in.email().trim());
            member.setPhone(in.phone());
            member.setStreet(in.street());
            member.setZipCode(in.zipCode());
            member.setCity(in.city());
            member.setProvince(in.province());
            member.setRegistrationDate(parseDate(in.registrationDate()));
            member.setActive(in.active() == null || in.active());
            importedMemberIds.put(in.id(), memberRepository.save(member).getId());
        }

        for (BackupImportRequest.LoanImport in : request.loans()) {
            Loan loan = new Loan();
            loan.setBookId(importedBookIds.get(in.bookId()));
            loan.setMemberId(importedMemberIds.get(in.memberId()));
            loan.setCheckoutDate(parseDate(in.checkoutDate()));
            loan.setDueDate(parseDate(in.dueDate()));
            loan.setReturnDate(parseDate(in.returnDate()));
            loan.setStatus(parseEnum(LoanStatus.class, in.status()));
            loanRepository.save(loan);
        }

        for (BackupImportRequest.UserImport in : request.users()) {
            String username = in.username().trim();
            // Gli utenti sono identificati dall'username: se esiste già nel
            // database viene aggiornato (migliore per la migrazione tra engine,
            // dove il DB di destinazione ha già l'utente di seed admin).
            User user = userRepository.findByUsername(username)
                    .orElseGet(() -> new User(username, in.salt(), in.passwordHash(), parseEnum(Role.class, in.role())));
            user.setSalt(in.salt());
            user.setPasswordHash(in.passwordHash());
            user.setRole(parseEnum(Role.class, in.role()));
            user.setActive(in.active() == null || in.active());
            user.setAvatar(in.avatar());
            if (in.createdAt() != null && !in.createdAt().isBlank()) {
                user.setCreatedAt(LocalDateTime.parse(in.createdAt()));
            }
            userRepository.save(user);
        }

        return new BackupImportResponse(books.size(), members.size(), request.loans().size(), request.users().size());
    }

    /** Validazione riga per riga dei libri; restituisce id → riga per la fase di scrittura. */
    private Map<Long, BackupImportRequest.BookImport> validateBooks(
            List<BackupImportRequest.BookImport> rows, List<String> errors) {
        Map<Long, BackupImportRequest.BookImport> valid = new LinkedHashMap<>();
        Set<Long> seen = new HashSet<>();
        for (int i = 0; i < rows.size(); i++) {
            BackupImportRequest.BookImport b = rows.get(i);
            String prefix = "books[" + i + "]";
            if (b.id() == null || b.id() <= 0) {
                errors.add(prefix + ": id mancante o non positivo");
                continue;
            }
            if (!seen.add(b.id())) {
                errors.add(prefix + ": id " + b.id() + " duplicato nel backup");
                continue;
            }
            if (isBlank(b.title())) errors.add(prefix + ": title mancante");
            if (isBlank(b.author())) errors.add(prefix + ": author mancante");
            if (b.copies() != null && b.copies() < 1) errors.add(prefix + ": copies deve essere ≥ 1");
            parseEnum(BookStatus.class, b.status(), "status", prefix, errors);
            parseDate(b.publishedDate(), "publishedDate", prefix, errors);
            // AM15: i nomi dei tag sono validati riga per riga (non vuoti, max 50)
            if (b.tags() != null) {
                for (String tag : b.tags()) {
                    if (isBlank(tag)) {
                        errors.add(prefix + ": tag mancante (vuoto)");
                    } else if (tag.trim().length() > MAX_TAG_NAME) {
                        errors.add(prefix + ": tag \"" + tag.trim() + "\" oltre " + MAX_TAG_NAME + " caratteri");
                    }
                }
            }
            valid.put(b.id(), b);
        }
        return valid;
    }

    /** Validazione riga per riga degli iscritti; restituisce id → riga per la fase di scrittura. */
    private Map<Long, BackupImportRequest.MemberImport> validateMembers(
            List<BackupImportRequest.MemberImport> rows, List<String> errors) {
        Map<Long, BackupImportRequest.MemberImport> valid = new LinkedHashMap<>();
        Set<Long> seen = new HashSet<>();
        for (int i = 0; i < rows.size(); i++) {
            BackupImportRequest.MemberImport m = rows.get(i);
            String prefix = "members[" + i + "]";
            if (m.id() == null || m.id() <= 0) {
                errors.add(prefix + ": id mancante o non positivo");
                continue;
            }
            if (!seen.add(m.id())) {
                errors.add(prefix + ": id " + m.id() + " duplicato nel backup");
                continue;
            }
            if (isBlank(m.firstName())) errors.add(prefix + ": firstName mancante");
            if (isBlank(m.lastName())) errors.add(prefix + ": lastName mancante");
            if (isBlank(m.email())) {
                errors.add(prefix + ": email mancante");
            } else if (!EMAIL_FORMAT.matcher(m.email().trim()).matches()) {
                errors.add(prefix + ": email \"" + m.email() + "\" non valida");
            }
            parseDate(m.registrationDate(), "registrationDate", prefix, errors);
            valid.put(m.id(), m);
        }
        return valid;
    }

    /** I riferimenti dei prestiti devono puntare a ID presenti nel backup (rimappatura). */
    private void validateLoans(List<BackupImportRequest.LoanImport> rows,
                              Set<Long> bookIds, Set<Long> memberIds, List<String> errors) {
        Set<Long> seen = new HashSet<>();
        for (int i = 0; i < rows.size(); i++) {
            BackupImportRequest.LoanImport l = rows.get(i);
            String prefix = "loans[" + i + "]";
            if (l.id() == null || l.id() <= 0) {
                errors.add(prefix + ": id mancante o non positivo");
                continue;
            }
            if (!seen.add(l.id())) {
                errors.add(prefix + ": id " + l.id() + " duplicato nel backup");
                continue;
            }
            if (l.bookId() == null || !bookIds.contains(l.bookId())) {
                errors.add(prefix + ": bookId " + l.bookId() + " non presente nel backup");
            }
            if (l.memberId() == null || !memberIds.contains(l.memberId())) {
                errors.add(prefix + ": memberId " + l.memberId() + " non presente nel backup");
            }
            parseEnum(LoanStatus.class, l.status(), "status", prefix, errors);
            parseDate(l.checkoutDate(), "checkoutDate", prefix, errors);
            parseDate(l.dueDate(), "dueDate", prefix, errors);
            parseDate(l.returnDate(), "returnDate", prefix, errors);
        }
    }

    /** Gli username devono essere unici dentro il backup (rispetto al DB esistente → upsert in fase di scrittura). */
    private void validateUsers(List<BackupImportRequest.UserImport> rows, List<String> errors) {
        Set<Long> seen = new HashSet<>();
        Set<String> usernames = new HashSet<>();
        for (int i = 0; i < rows.size(); i++) {
            BackupImportRequest.UserImport u = rows.get(i);
            String prefix = "users[" + i + "]";
            if (u.id() == null || u.id() <= 0) {
                errors.add(prefix + ": id mancante o non positivo");
                continue;
            }
            if (!seen.add(u.id())) {
                errors.add(prefix + ": id " + u.id() + " duplicato nel backup");
                continue;
            }
            if (isBlank(u.username())) {
                errors.add(prefix + ": username mancante");
            } else if (!usernames.add(u.username().trim())) {
                errors.add(prefix + ": username \"" + u.username() + "\" duplicato nel backup");
            }
            parseEnum(Role.class, u.role(), "role", prefix, errors);
            if (isBlank(u.salt())) errors.add(prefix + ": salt mancante (il backup deve includere gli hash password)");
            if (isBlank(u.passwordHash())) errors.add(prefix + ": passwordHash mancante (il backup deve includere gli hash password)");
            if (u.createdAt() != null && !u.createdAt().isBlank()) {
                try {
                    LocalDateTime.parse(u.createdAt());
                } catch (DateTimeParseException e) {
                    errors.add(prefix + ": createdAt non valida (attesa ISO-8601)");
                }
            }
        }
    }

    /** Messaggio 400: i primi MAX_ERRORS errori, con il conteggio degli altri. */
    private String detail(List<String> errors) {
        String joined = String.join("; ", errors.stream().limit(MAX_ERRORS).toList());
        if (errors.size() > MAX_ERRORS) {
            joined += " … e altri " + (errors.size() - MAX_ERRORS) + " errori";
        }
        return joined;
    }

    /** Parse enum case-insensitive (fase di validazione: l'errore va in {@code errors}). */
    private <E extends Enum<E>> E parseEnum(Class<E> type, String value, String field, String prefix, List<String> errors) {
        if (value == null || value.isBlank()) {
            errors.add(prefix + ": " + field + " mancante");
            return null;
        }
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            errors.add(prefix + ": " + field + " \"" + value + "\" non valido");
            return null;
        }
    }

    /** Parse data ISO-8601 (fase di validazione: l'errore va in {@code errors}). */
    private LocalDate parseDate(String value, String field, String prefix, List<String> errors) {
        if (value == null || value.isBlank()) return null;
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            errors.add(prefix + ": " + field + " non valida (attesa ISO-8601 yyyy-MM-dd)");
            return null;
        }
    }

    // --- Parsing della fase di scrittura (le righe sono già validate: non lanciano) ---

    private <E extends Enum<E>> E parseEnum(Class<E> type, String value) {
        return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
    }

    private LocalDate parseDate(String value) {
        return value == null || value.isBlank() ? null : LocalDate.parse(value);
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
