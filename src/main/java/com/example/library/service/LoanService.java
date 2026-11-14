package com.example.library.service;

import com.example.library.dto.LoanRequest;
import com.example.library.dto.LoanResponse;
import com.example.library.exception.BusinessException;
import com.example.library.exception.ResourceNotFoundException;
import com.example.library.model.Book;
import com.example.library.model.BookStatus;
import com.example.library.model.Loan;
import com.example.library.model.LoanStatus;
import com.example.library.model.Member;
import com.example.library.repository.BookRepository;
import com.example.library.repository.LoanRepository;
import com.example.library.repository.MemberRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class LoanService {

    static final long LOAN_PERIOD_DAYS = 14;

    private final LoanRepository loanRepository;
    private final BookRepository bookRepository;
    private final MemberRepository memberRepository;

    // T1.3: constructor injection, nessun @Autowired sui campi
    public LoanService(LoanRepository loanRepository, BookRepository bookRepository,
                       MemberRepository memberRepository) {
        this.loanRepository = loanRepository;
        this.bookRepository = bookRepository;
        this.memberRepository = memberRepository;
    }

    // T2.2 (B-7) + T2.3 (B-8): check-out atomico e validazioni di dominio.
    // Verifica libro esista (404) -> iscritto esista e sia attivo (404/400) ->
    // libro disponibile (400) -> imposta CHECKED_OUT e crea il prestito in una
    // sola transazione.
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
        if (book.getStatus() != BookStatus.AVAILABLE) {
            throw new BusinessException(
                    "Il libro con ID " + request.bookId() + " non è disponibile.");
        }

        LocalDate checkoutDate = request.checkoutDate() != null
                ? request.checkoutDate() : LocalDate.now();
        LocalDate dueDate = request.dueDate() != null
                ? request.dueDate() : checkoutDate.plusDays(LOAN_PERIOD_DAYS);

        Loan loan = new Loan(request.bookId(), request.memberId(), checkoutDate, dueDate);
        book.setStatus(BookStatus.CHECKED_OUT);
        bookRepository.save(book);
        return toResponse(loanRepository.save(loan));
    }

    // T2.2 (B-7): il return ripristina lo stato del libro nella stessa transazione.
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
            book.setStatus(BookStatus.AVAILABLE);
            bookRepository.save(book);
        });
        return toResponse(loan);
    }

    public LoanResponse findById(Long id) {
        return loanRepository.findById(id)
                .map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Prestito non trovato con ID " + id));
    }

    // T2.4: pagina di prestiti filtrabile per stato e (computato) overdue.
    public Page<LoanResponse> findAll(LoanStatus status, Boolean overdue, int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        if (Boolean.TRUE.equals(overdue)) {
            // overdue non è una colonna: seleziona PENDING con scadenza passata, poi paginazione in memoria
            List<Loan> dueLoans = loanRepository
                    .findAllByStatusAndDueDateBefore(LoanStatus.PENDING, LocalDate.now());
            return sliceToPage(dueLoans, pageable);
        }
        Page<Loan> loans = (status == null)
                ? loanRepository.findAll(pageable)
                : loanRepository.findAllByStatus(status, pageable);
        return loans.map(loan -> toResponse(loan));
    }

    // T2.1: prestiti di un iscritto per ID (nuovo endpoint GET /api/members/{id}/loans)
    public List<LoanResponse> findByMemberId(Long memberId) {
        return enrich(loanRepository.findAllByMemberId(memberId));
    }

    // T2.1: alias deprecato per nome (rimosso in M5): risolve gli iscritti
    // il cui nome completo contiene il termine, poi i loro prestiti.
    public List<LoanResponse> findByMember(String name) {
        String term = name.toLowerCase();
        List<Long> memberIds = memberRepository.findAll().stream()
                .filter(m -> fullName(m).toLowerCase().contains(term))
                .map(Member::getId)
                .toList();
        if (memberIds.isEmpty()) {
            return List.of();
        }
        return enrich(loanRepository.findAllByMemberIdIn(memberIds));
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
        LocalDate today = LocalDate.now();
        return loans.stream().map(loan -> {
            Book book = books.get(loan.getBookId());
            Member member = members.get(loan.getMemberId());
            boolean overdue = loan.getStatus() == LoanStatus.PENDING
                    && loan.getDueDate() != null && loan.getDueDate().isBefore(today);
            return new LoanResponse(loan.getId(), loan.getBookId(),
                    book != null ? book.getTitle() : null,
                    member != null ? fullName(member) : null,
                    loan.getCheckoutDate(), loan.getDueDate(), loan.getReturnDate(),
                    loan.getStatus(), overdue);
        }).toList();
    }

    private String fullName(Member member) {
        return (member.getFirstName() + " " + member.getLastName()).trim();
    }
}
