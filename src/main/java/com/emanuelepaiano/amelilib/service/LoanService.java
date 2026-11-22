package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.dto.LoanRequest;
import com.emanuelepaiano.amelielib.dto.LoanResponse;
import com.emanuelepaiano.amelielib.exception.BusinessException;
import com.emanuelepaiano.amelielib.exception.ResourceNotFoundException;
import com.emanuelepaiano.amelielib.model.Book;
import com.emanuelepaiano.amelielib.model.BookStatus;
import com.emanuelepaiano.amelielib.model.Loan;
import com.emanuelepaiano.amelielib.model.LoanStatus;
import com.emanuelepaiano.amelielib.model.Location;
import com.emanuelepaiano.amelielib.model.Member;
import com.emanuelepaiano.amelielib.repository.BookRepository;
import com.emanuelepaiano.amelielib.repository.LocationRepository;
import com.emanuelepaiano.amelielib.repository.LoanRepository;
import com.emanuelepaiano.amelielib.repository.MemberRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class LoanService {

    private final LoanRepository loanRepository;
    private final BookRepository bookRepository;
    private final MemberRepository memberRepository;
    // AM7: posizioni dei libri (AM8: enrichment locationName)
    private final LocationRepository locationRepository;
    // AM4 (TAM4.3): durata predefinita del prestito configurabile (impostazioni avanzate)
    private final LoanPeriodProvider loanPeriodProvider;

    // T1.3: constructor injection, nessun @Autowired sui campi
    public LoanService(LoanRepository loanRepository, BookRepository bookRepository,
                       MemberRepository memberRepository,
                       LocationRepository locationRepository,
                       LoanPeriodProvider loanPeriodProvider) {
        this.loanRepository = loanRepository;
        this.bookRepository = bookRepository;
        this.memberRepository = memberRepository;
        this.locationRepository = locationRepository;
        this.loanPeriodProvider = loanPeriodProvider;
    }

    // T2.2 (B-7) + T2.3 (B-8): check-out atomico e validazioni di dominio.
    // FE7: prestito consentito finché i prestiti attivi (PENDING) sono < copie;
    // il stato del libro resta aggregato (CHECKED_OUT solo se nessuna copia disponibile).
    @Transactional
    public LoanResponse save(LoanRequest request) {
        Book book = bookRepository.findById(request.bookId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Libro non trovato con ID " + request.bookId()));
        Member member = memberRepository.findById(request.memberId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Iscritto non trovato con ID " + request.memberId()));
        if (!member.isActive()) {
            throw new BusinessException(
                    "L'iscritto con ID " + request.memberId() + " non è attivo.");
        }
        int copies = book.copiesOrOne();
        long active = loanRepository.countByBookIdAndStatus(book.getId(), LoanStatus.PENDING);
        if (active >= copies) {
            throw new BusinessException(
                    "Il libro con ID " + book.getId() + " non ha copie disponibili ("
                            + active + " di " + copies + " in prestito).");
        }

        LocalDate checkoutDate = request.checkoutDate() != null
                ? request.checkoutDate() : LocalDate.now();
        // AM4 (TAM4.3): senza dueDate esplicita si usa la durata predefinita
        // configurabile nelle impostazioni avanzate (default 14 giorni).
        LocalDate dueDate = request.dueDate() != null
                ? request.dueDate() : checkoutDate.plusDays(loanPeriodProvider.loanDays());

        Loan loan = new Loan(request.bookId(), request.memberId(), checkoutDate, dueDate);
        loanRepository.save(loan);
        syncBookStatus(book, active + 1, copies);
        return toResponse(loan);
    }

    // T2.2 (B-7): il return rilascia una copia nella stessa transazione.
    // FE7: lo stato del libro è ricalcolato sulle copie rimaste in prestito.
    @Transactional
    public LoanResponse returnLoan(Long id) {
        Loan loan = loanRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Prestito non trovato con ID " + id));
        if (loan.getStatus() != LoanStatus.PENDING) {
            throw new BusinessException("Il prestito non è in attesa di essere restituito.");
        }
        loan.setReturnDate(LocalDate.now());
        loan.setStatus(LoanStatus.RETURNED);
        loanRepository.save(loan);
        bookRepository.findById(loan.getBookId()).ifPresent(book -> {
            int copies = book.copiesOrOne();
            long active = loanRepository.countByBookIdAndStatus(book.getId(), LoanStatus.PENDING);
            syncBookStatus(book, active, copies);
        });
        return toResponse(loan);
    }

    /**
     * LE1: estende un prestito ancora attivo (PENDING, non scaduto) a una
     * nuova data di scadenza successiva all'attuale.
     * 404 se assente; 400 se già restituito, già scaduto o nuova data non successiva.
     */
    @Transactional
    public LoanResponse extend(Long id, LocalDate newDueDate) {
        Loan loan = loanRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Prestito non trovato con ID " + id));
        if (loan.getStatus() != LoanStatus.PENDING) {
            throw new BusinessException("Solo i prestiti attivi (in attesa di restituzione) possono essere estesi.");
        }
        if (loan.getDueDate().isBefore(LocalDate.now())) {
            throw new BusinessException("Non è possibile estendere un prestito già scaduto.");
        }
        if (!newDueDate.isAfter(loan.getDueDate())) {
            throw new BusinessException("La nuova data di scadenza deve essere successiva a quella attuale.");
        }
        loan.setDueDate(newDueDate);
        loanRepository.save(loan);
        return toResponse(loan);
    }

    // FE7: stato aggregato del libro — AVAILABLE se resta almeno una copia,
    // CHECKED_OUT se tutte le copie sono in prestito.
    private void syncBookStatus(Book book, long activeLoans, int copies) {
        book.setStatus(activeLoans < copies ? BookStatus.AVAILABLE : BookStatus.CHECKED_OUT);
        bookRepository.save(book);
    }

    public LoanResponse findById(Long id) {
        return loanRepository.findById(id)
                .map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Prestito non trovato con ID " + id));
    }

    // FE6 (TFE6.1): campi ordinabili lato API (whitelist; campo non ordinabile → 400).
    // `bookTitle`/`memberName` restano fuori: derivati in lettura, ordinabili solo via JOIN (non richiesti).
    private static final Set<String> SORTABLE = Set.of("id", "checkoutDate", "dueDate", "returnDate", "status");

    // T2.4: pagina di prestiti filtrabile per stato e (computato) overdue.
    // FE5 (S17): `query` cerca (sottoset, case-insensitive) nel titolo/autore del libro
    // o nel nome/cognome dell'iscritto: risolve gli ID corrispondenti e filtra i prestiti.
    // FE6 (S19): `sort` ordina per campo whitelist (Pageable lato API).
    public Page<LoanResponse> findAll(LoanStatus status, Boolean overdue, String query, int page, int size, String sort) {
        Sort order = SortSpec.parse(sort, SORTABLE);
        Pageable pageable = PageRequest.of(page, size, order);
        String q = (query == null || query.isBlank()) ? null : query.trim();
        final Set<Long> bookIds;
        final Set<Long> memberIds;
        if (q != null) {
            Set<Long> byTitle = bookRepository.findAllByTitleContainingIgnoreCase(q)
                    .stream().map(Book::getId).collect(Collectors.toSet());
            Set<Long> byAuthor = bookRepository.findAllByAuthorContainingIgnoreCase(q)
                    .stream().map(Book::getId).collect(Collectors.toSet());
            bookIds = new HashSet<>(byTitle);
            bookIds.addAll(byAuthor);
            Set<Long> byFirstName = memberRepository.findAllByFirstNameContainingIgnoreCase(q)
                    .stream().map(Member::getId).collect(Collectors.toSet());
            Set<Long> byLastName = memberRepository.findAllByLastNameContainingIgnoreCase(q)
                    .stream().map(Member::getId).collect(Collectors.toSet());
            memberIds = new HashSet<>(byFirstName);
            memberIds.addAll(byLastName);
        } else {
            bookIds = null;
            memberIds = null;
        }
        if (Boolean.TRUE.equals(overdue)) {
            // overdue non è una colonna: seleziona PENDING con scadenza passata, poi paginazione in memoria
            List<Loan> dueLoans = loanRepository
                    .findAllByStatusAndDueDateBefore(LoanStatus.PENDING, LocalDate.now());
            if (q != null) {
                dueLoans = dueLoans.stream()
                        .filter(loan -> matchesQuery(loan, bookIds, memberIds))
                        .toList();
            }
            // FE6: il sort lato API si applica in memoria sulla lista scaduta
            if (order.isSorted()) {
                dueLoans = sortInMemory(dueLoans, order);
            }
            return sliceToPage(dueLoans, pageable);
        }
        if (q != null && bookIds.isEmpty() && memberIds.isEmpty()) {
            // nessun libro/iscritto corrisponde alla ricerca: pagina vuota senza query
            return new PageImpl<>(List.of(), pageable, 0);
        }
        if (q == null) {
            Page<Loan> loans = (status == null)
                    ? loanRepository.findAll(pageable)
                    : loanRepository.findAllByStatus(status, pageable);
            return loans.map(loan -> toResponse(loan));
        }
        return loanRepository.findAll(querySpec(status, bookIds, memberIds), pageable)
                .map(loan -> toResponse(loan));
    }

    private boolean matchesQuery(Loan loan, Set<Long> bookIds, Set<Long> memberIds) {
        return bookIds.contains(loan.getBookId()) || memberIds.contains(loan.getMemberId());
    }

    // Il prestito corrisponde alla ricerca se il libro (titolo/autore) o l'iscritto
    // (nome/cognome) contiene la query; i filtri status restano combinati con AND.
    private Specification<Loan> querySpec(LoanStatus status, Set<Long> bookIds, Set<Long> memberIds) {
        return (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            List<Predicate> matches = new ArrayList<>();
            if (!bookIds.isEmpty()) {
                matches.add(root.get("bookId").in(bookIds));
            }
            if (!memberIds.isEmpty()) {
                matches.add(root.get("memberId").in(memberIds));
            }
            predicates.add(cb.or(matches.toArray(new Predicate[0])));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    // T2.1: prestiti di un iscritto per ID (nuovo endpoint GET /api/members/{id}/loans)
    public List<LoanResponse> findByMemberId(Long memberId) {
        return enrich(loanRepository.findAllByMemberId(memberId));
    }

    // FE6: ordinamento in memoria per il percorso overdue (la lista non passa per la DB).
    private List<Loan> sortInMemory(List<Loan> loans, Sort order) {
        Sort.Order first = order.iterator().next();
        int sign = first.getDirection() == Sort.Direction.DESC ? -1 : 1;
        List<Loan> copy = new ArrayList<>(loans);
        copy.sort((a, b) -> sign * compareField(a, b, first.getProperty()));
        return copy;
    }

    private static int compareField(Loan a, Loan b, String field) {
        return switch (field) {
            case "id" -> Long.compare(a.getId(), b.getId());
            case "checkoutDate" -> compareNullable(a.getCheckoutDate(), b.getCheckoutDate());
            case "dueDate" -> compareNullable(a.getDueDate(), b.getDueDate());
            case "returnDate" -> compareNullable(a.getReturnDate(), b.getReturnDate());
            case "status" -> a.getStatus().compareTo(b.getStatus());
            default -> 0; // campo già validato dalla whitelist SORTABLE
        };
    }

    private static int compareNullable(LocalDate a, LocalDate b) {
        if (a == null && b == null) {
            return 0;
        }
        if (a == null) {
            return -1;
        }
        if (b == null) {
            return 1;
        }
        return a.compareTo(b);
    }

    private Page<LoanResponse> sliceToPage(List<Loan> loans, Pageable pageable) {
        int from = (int) Math.min((long) pageable.getPageNumber() * pageable.getPageSize(), loans.size());
        int to = (int) Math.min(from + (long) pageable.getPageSize(), loans.size());
        List<LoanResponse> content = enrich(loans.subList(from, to));
        return new PageImpl<>(content, pageable, loans.size());
    }

    private LoanResponse toResponse(Loan loan) {
        return enrich(List.of(loan)).get(0);
    }

    // T2.1: arricchisce i prestiti con titolo del libro e nome dell'iscritto,
    // letto dalle entità di riferimento (batch: una sola query per tipo).
    // AM8: arricchisce anche con la posizione del libro (display composto, null se assente).
    private List<LoanResponse> enrich(List<Loan> loans) {
        if (loans.isEmpty()) {
            return List.of();
        }
        Map<Long, Book> books = bookRepository
                .findAllById(loans.stream().map(Loan::getBookId).distinct().toList())
                .stream().collect(Collectors.toMap(Book::getId, b -> b));
        Map<Long, Member> members = memberRepository
                .findAllById(loans.stream().map(Loan::getMemberId).distinct().toList())
                .stream().collect(Collectors.toMap(Member::getId, m -> m));
        // AM8: display delle posizioni dei libri del batch (una sola query)
        Map<Long, String> locations = locationNames(books.values().stream()
                .map(Book::getLocationId)
                .filter(Objects::nonNull)
                .distinct()
                .toList());
        LocalDate today = LocalDate.now();
        return loans.stream().map(loan -> {
            Book book = books.get(loan.getBookId());
            Member member = members.get(loan.getMemberId());
            boolean overdue = loan.getStatus() == LoanStatus.PENDING
                    && loan.getDueDate() != null && loan.getDueDate().isBefore(today);
            return new LoanResponse(loan.getId(), loan.getBookId(), loan.getMemberId(),
                    book != null ? book.getTitle() : null,
                    member != null ? fullName(member) : null,
                    book != null && book.getLocationId() != null ? locations.get(book.getLocationId()) : null,
                    loan.getCheckoutDate(), loan.getDueDate(), loan.getReturnDate(),
                    loan.getStatus(), overdue);
        }).toList();
    }

    // AM8: display composto delle posizioni usate dai libri del batch (stesso pattern di BookService)
    private Map<Long, String> locationNames(List<Long> locationIds) {
        if (locationIds.isEmpty()) {
            return Map.of();
        }
        return locationRepository.findAllById(locationIds).stream()
                .collect(Collectors.toMap(Location::getId, Location::displayName));
    }

    private String fullName(Member member) {
        return (member.getFirstName() + " " + member.getLastName()).trim();
    }
}
