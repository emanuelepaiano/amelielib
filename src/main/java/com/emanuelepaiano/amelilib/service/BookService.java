package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.dto.BookRequest;
import com.emanuelepaiano.amelielib.dto.BookResponse;
import com.emanuelepaiano.amelielib.exception.BusinessException;
import com.emanuelepaiano.amelielib.exception.ResourceNotFoundException;
import com.emanuelepaiano.amelielib.model.Book;
import com.emanuelepaiano.amelielib.model.BookStatus;
import com.emanuelepaiano.amelielib.model.Location;
import com.emanuelepaiano.amelielib.model.Loan;
import com.emanuelepaiano.amelielib.model.LoanStatus;
import com.emanuelepaiano.amelielib.model.Tag;
import com.emanuelepaiano.amelielib.repository.BookRepository;
import com.emanuelepaiano.amelielib.repository.LocationRepository;
import com.emanuelepaiano.amelielib.repository.LoanRepository;
import com.emanuelepaiano.amelielib.repository.TagRepository;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class BookService {

    private final BookRepository bookRepository;
    private final LoanRepository loanRepository;
    private final LocationRepository locationRepository;
    private final TagRepository tagRepository;

    // T1.3: constructor injection, nessun @Autowired sui campi
    public BookService(BookRepository bookRepository, LoanRepository loanRepository,
                       LocationRepository locationRepository, TagRepository tagRepository) {
        this.bookRepository = bookRepository;
        this.loanRepository = loanRepository;
        this.locationRepository = locationRepository;
        this.tagRepository = tagRepository;
    }

    // FE6 (TFE6.1): campi ordinabili lato API (whitelist; campo non ordinabile → 400)
    // AM6: `genre` aggiunto alla whitelist
    private static final Set<String> SORTABLE = Set.of("title", "author", "publishedDate", "genre", "status");

    // T2.6: ricerca con filtri (title contiene, status) e paginazione; FE6: ordine via `sort`
    // FE7: availableCopies calcolata in batch (una sola query per la pagina)
    // FE8: filtro language (sottoset case-insensitive, stesso pattern di title)
    // AM6: filtro genre (sottoset case-insensitive, stesso pattern di title/language)
    // AM7: filtro locationId (id esatto della posizione)
    // AM15: filtro tag (nome esatto, case-insensitive); i nomi dei tag sono arricchiti in batch
    public Page<BookResponse> findAll(String title, String language, String genre, BookStatus status,
                                      Long locationId, String tag, int page, int size, String sort) {
        Specification<Book> spec = buildSpecification(title, language, genre, status, locationId, tag);
        Page<Book> books = bookRepository.findAll(spec,
                PageRequest.of(page, size, SortSpec.parse(sort, SORTABLE)));
        Map<Long, Long> activeByBook = countActiveLoans(
                books.getContent().stream().map(Book::getId).toList());
        Map<Long, String> locations = locationNames(
                books.getContent().stream().map(Book::getLocationId).filter(Objects::nonNull).distinct().toList());
        Map<Long, List<String>> tagsByBook = tagNamesByBook(
                books.getContent().stream().map(Book::getId).toList());
        return books.map(book -> toResponse(book, activeByBook.getOrDefault(book.getId(), 0L),
                book.getLocationId() != null ? locations.get(book.getLocationId()) : null,
                tagsByBook.getOrDefault(book.getId(), List.of())));
    }

    // AM7: display delle posizioni usate dai libri della pagina (una sola query batch)
    private Map<Long, String> locationNames(List<Long> locationIds) {
        if (locationIds.isEmpty()) {
            return Map.of();
        }
        return locationRepository.findAllById(locationIds).stream()
                .collect(Collectors.toMap(Location::getId, Location::displayName));
    }

    /** FE7: prestiti PENDING per i libri della pagina (una query batch). */
    private Map<Long, Long> countActiveLoans(List<Long> bookIds) {
        if (bookIds.isEmpty()) {
            return Map.of();
        }
        return loanRepository.findAllByBookIdInAndStatus(bookIds, LoanStatus.PENDING).stream()
                .collect(Collectors.groupingBy(Loan::getBookId, Collectors.counting()));
    }

    private Specification<Book> buildSpecification(String title, String language, String genre,
                                                    BookStatus status, Long locationId, String tag) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            // S48: la ricerca titolo cerca anche nella descrizione (sottoset case-insensitive)
            // AM15: e anche nei nomi dei tag del libro
            if (title != null && !title.isBlank()) {
                String like = "%" + title.trim().toLowerCase() + "%";
                // AM15: EXISTS correlato — il sottoquery ha il proprio root (subRoot) e si
                // correla al root esterno per id; evita i duplicati di un INNER JOIN quando
                // più tag matchano. (Hibernate 6.4: un subquery senza FROM che referenzia il
                // root esterno causa NPE in query compilation.)
                Subquery<Long> tagSub = query.subquery(Long.class);
                Root<Book> subRoot = tagSub.from(Book.class);
                tagSub.select(subRoot.get("id"));
                tagSub.where(cb.and(
                        cb.equal(subRoot.get("id"), root.get("id")),
                        cb.like(cb.lower(subRoot.get("tags").get("name")), like)));
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), like),
                        cb.like(cb.lower(root.get("description")), like),
                        cb.exists(tagSub)));
            }
            // FE8: sottoset case-insensitive, stesso pattern del filtro title
            if (language != null && !language.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("language")),
                        "%" + language.trim().toLowerCase() + "%"));
            }
            // AM6: sottoset case-insensitive, stesso pattern del filtro title
            if (genre != null && !genre.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("genre")),
                        "%" + genre.trim().toLowerCase() + "%"));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            // AM7: posizione esatta per ID
            if (locationId != null) {
                predicates.add(cb.equal(root.get("locationId"), locationId));
            }
            // AM15: tag esatto (case-insensitive, sul nome normalizzato in minuscolo).
            // INNER JOIN: i nomi dei tag sono unici per libro, quindi nessun duplicato di righe.
            if (tag != null && !tag.isBlank()) {
                String normalizedTag = tag.trim().toLowerCase();
                Join<Book, Tag> tagJoin = root.join("tags", JoinType.INNER);
                predicates.add(cb.equal(tagJoin.get("name"), normalizedTag));
            }
            return predicates.isEmpty() ? cb.conjunction()
                    : cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    // FE7: availableCopies derivata dal numero di prestiti PENDING sul libro
    // AM15: readOnly per consentire il lazy-load dei tag (book.getTags())
    @Transactional(readOnly = true)
    public BookResponse findById(Long id) {
        return bookRepository.findById(id)
                .map(book -> {
                    long active = loanRepository.countByBookIdAndStatus(id, LoanStatus.PENDING);
                    String locationName = book.getLocationId() != null
                            ? locationRepository.findById(book.getLocationId())
                                    .map(Location::displayName).orElse(null)
                            : null;
                    return toResponse(book, active, locationName, tagNamesOf(book));
                })
                .orElseThrow(() -> new ResourceNotFoundException("Libro non trovato con ID " + id));
    }

    // T1.8: transazione sui metodi writer
    @Transactional
    public BookResponse save(BookRequest request) {
        Book book = new Book(request.title(), request.author(), request.isbn(),
                              request.publishedDate(), request.genre(), request.status());
        book.setCopies(request.copies() != null ? request.copies() : 1);
        // FE8: language opzionale (assente → null)
        book.setLanguage(request.language());
        // AM6: description opzionale (assente → null)
        book.setDescription(request.description());
        // AM7: posizione opzionale (deve esistere, altrimenti 400)
        book.setLocationId(requireExistingLocation(request.locationId()));
        // AM15: tag opzionali (ogni nome deve esistere, altrimenti 400)
        book.setTags(resolveTags(request.tags()));
        Book saved = bookRepository.save(book);
        return toResponse(saved, 0, locationNameOf(saved), tagNamesOf(saved));
    }

    // T1.6 (B-14): l'aggiornamento accetta un unico DTO, non 7 parametri
    @Transactional
    public BookResponse update(Long id, BookRequest request) {
        Book book = bookRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Libro non trovato con ID " + id));
        book.setTitle(request.title());
        book.setAuthor(request.author());
        book.setIsbn(request.isbn());
        book.setPublishedDate(request.publishedDate());
        book.setGenre(request.genre());
        book.setStatus(request.status());
        // FE8: language aggiornato dal DTO (assente → null)
        book.setLanguage(request.language());
        // AM6: description aggiornata dal DTO (assente → null)
        book.setDescription(request.description());
        // FE7: copies assente → invariata
        if (request.copies() != null) {
            book.setCopies(request.copies());
        }
        // AM7: posizione aggiornata dal DTO (assente → nessuna posizione; deve esistere)
        book.setLocationId(requireExistingLocation(request.locationId()));
        // AM15: tag aggiornati dal DTO (ogni nome deve esistere, altrimenti 400)
        book.setTags(resolveTags(request.tags()));
        Book saved = bookRepository.save(book);
        return toResponse(saved, loanRepository.countByBookIdAndStatus(id, LoanStatus.PENDING),
                locationNameOf(saved), tagNamesOf(saved));
    }

    // AM7: locationId null → nessun vincolo; un ID inesistente → 400
    private Long requireExistingLocation(Long locationId) {
        if (locationId == null) {
            return null;
        }
        if (!locationRepository.existsById(locationId)) {
            throw new BusinessException("La posizione con ID " + locationId + " non esiste.");
        }
        return locationId;
    }

    private String locationNameOf(Book book) {
        return book.getLocationId() != null
                ? locationRepository.findById(book.getLocationId())
                        .map(Location::displayName).orElse(null)
                : null;
    }

    // T2.5: un libro con prestiti attivi (PENDING) non può essere eliminato;
    // Fix S58: blocco esteso a TUTTI i prestiti (anche RETURNED) — altrimenti la
    // deletion lascia prestiti orfani (bookId assente) che rompono l'import dei
    // backup (AM5).
    @Transactional
    public void delete(Long id) {
        if (!bookRepository.existsById(id)) {
            throw new ResourceNotFoundException("Libro non trovato con ID " + id);
        }
        if (loanRepository.countByBookId(id) > 0) {
            throw new BusinessException(
                    "Impossibile eliminare il libro con ID " + id + ": ha prestiti associati.");
        }
        bookRepository.deleteById(id);
    }

    // FE7: arricchisce il libro con il totale copie e le copie disponibili
    // (derivati: copie − prestiti PENDING; i dati pre-FE7 con NULL sono letti come 1).
    // AM7: locationId + locationName (display composto, null se il libro non ha posizione).
    // AM15: tags = nomi dei tag del libro (lista ordinata, vuota se assente).
    private BookResponse toResponse(Book book, long activeLoans, String locationName, List<String> tagNames) {
        int copies = book.copiesOrOne();
        int available = Math.max(0, copies - (int) activeLoans);
        return new BookResponse(book.getId(), book.getTitle(), book.getAuthor(), book.getIsbn(),
                                book.getPublishedDate(), book.getGenre(), book.getStatus(),
                                copies, available, book.getLanguage(), book.getDescription(),
                                book.getLocationId(), locationName, tagNames);
    }

    // AM15: risolve i nomi dei tag dal DTO in entità Tag (ogni nome deve esistere,
    // altrimenti 400 — stesso pattern di requireExistingLocation). Nomi null/blank ignorati.
    private Set<Tag> resolveTags(List<String> tagNames) {
        if (tagNames == null || tagNames.isEmpty()) {
            return new HashSet<>();
        }
        Set<Tag> tags = new HashSet<>();
        for (String name : tagNames) {
            if (name == null || name.isBlank()) {
                continue;
            }
            String normalized = name.trim().toLowerCase();
            Tag tag = tagRepository.findByName(normalized);
            if (tag == null) {
                throw new BusinessException("Il tag '" + name.trim() + "' non esiste.");
            }
            tags.add(tag);
        }
        return tags;
    }

    // AM15: nomi dei tag del libro (ordinati; lazy-load dentro una transazione readOnly)
    private List<String> tagNamesOf(Book book) {
        return book.getTags().stream()
                .map(Tag::getName)
                .sorted()
                .toList();
    }

    // AM15: nomi dei tag per i libri della pagina (una query batch, nessuna N+1)
    private Map<Long, List<String>> tagNamesByBook(List<Long> bookIds) {
        if (bookIds.isEmpty()) {
            return Map.of();
        }
        return bookRepository.findTagNamesByBookIds(bookIds).stream()
                .collect(Collectors.groupingBy(
                        row -> (Long) row[0],
                        Collectors.mapping(row -> (String) row[1], Collectors.toList())));
    }
}
