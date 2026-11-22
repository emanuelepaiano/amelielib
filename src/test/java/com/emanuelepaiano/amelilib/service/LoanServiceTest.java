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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T3.2: unit test (Mockito) delle regole di dominio M2 di LoanService:
 * check-out/return atomici, conflitti, validazioni di dominio, overdue.
 */
@ExtendWith(MockitoExtension.class)
class LoanServiceTest {

    @Mock
    private LoanRepository loanRepository;
    @Mock
    private BookRepository bookRepository;
    @Mock
    private MemberRepository memberRepository;
    // AM7/AM8: posizioni dei libri (enrichment locationName)
    @Mock
    private LocationRepository locationRepository;
    // AM4 (TAM4.3): durata predefinita del prestito dalle impostazioni avanzate
    @Mock
    private LoanPeriodProvider loanPeriodProvider;

    @InjectMocks
    private LoanService loanService;

    private static final LocalDate TODAY = LocalDate.now();

    @BeforeEach
    void setUp() {
        // enrich() chiama findAllById per libri e iscritti: default di risposta vuota
        lenient().when(bookRepository.findAllById(anyList())).thenReturn(List.of());
        lenient().when(memberRepository.findAllById(anyList())).thenReturn(List.of());
        // AM4 (TAM4.3): durata predefinita = 14 giorni (default delle avanzate)
        lenient().when(loanPeriodProvider.loanDays()).thenReturn(AdvancedSettingsService.DEFAULT_LOAN_PERIOD_DAYS);
    }

    private Book book(Long id, BookStatus status, String title) {
        Book book = new Book(title, "Autore", "isbn", TODAY, "Fantasy", status);
        book.setId(id);
        return book;
    }

    private Member member(Long id, String firstName, String lastName, boolean active) {
        Member member = new Member();
        member.setId(id);
        member.setFirstName(firstName);
        member.setLastName(lastName);
        member.setEmail(firstName + "@example.com");
        member.setActive(active);
        return member;
    }

    private Loan pendingLoan(Long id, Long bookId, Long memberId, LocalDate dueDate) {
        Loan loan = new Loan(bookId, memberId, TODAY, dueDate);
        loan.setId(id);
        return loan;
    }

    @Test
    void checkOut_libroDisponibile_creaPrestitoPendingEContrassegnaLibro() {
        Book book = book(1L, BookStatus.AVAILABLE, "Il Nome della Rosa");
        Member member = member(1L, "Mario", "Rossi", true);
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));
        when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));
        when(bookRepository.findAllById(List.of(1L))).thenReturn(List.of(book));
        when(memberRepository.findAllById(List.of(1L))).thenReturn(List.of(member));

        LoanResponse response = loanService.save(new LoanRequest(1L, 1L, null, null));

        assertThat(response.status()).isEqualTo(LoanStatus.PENDING);
        assertThat(response.bookTitle()).isEqualTo("Il Nome della Rosa");
        assertThat(response.memberId()).isEqualTo(1L);
        assertThat(response.memberName()).isEqualTo("Mario Rossi");
        assertThat(response.checkoutDate()).isEqualTo(TODAY);
        assertThat(response.dueDate()).isEqualTo(TODAY.plusDays(14));
        assertThat(book.getStatus()).isEqualTo(BookStatus.CHECKED_OUT);
        verify(bookRepository).save(book);
    }

    @Test
    void checkOut_dateEsplicite_vengonoRispettate() {
        Book book = book(1L, BookStatus.AVAILABLE, "Dune");
        Member member = member(1L, "Mario", "Rossi", true);
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));
        when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));

        LoanResponse response = loanService.save(
                new LoanRequest(1L, 1L, TODAY.minusDays(1), TODAY.plusDays(7)));

        assertThat(response.checkoutDate()).isEqualTo(TODAY.minusDays(1));
        assertThat(response.dueDate()).isEqualTo(TODAY.plusDays(7));
    }

    // AM4 (TAM4.3): senza dueDate, la scadenza segue la durata configurata
    // nelle impostazioni avanzate (qui 21 giorni, non il default 14).
    @Test
    void checkOut_senzaDueDate_usaLaDurataConfigurataDelleAvanzate() {
        Book book = book(1L, BookStatus.AVAILABLE, "Dune");
        Member member = member(1L, "Mario", "Rossi", true);
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));
        when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));
        when(loanPeriodProvider.loanDays()).thenReturn(21);

        LoanResponse response = loanService.save(new LoanRequest(1L, 1L, null, null));

        assertThat(response.dueDate()).isEqualTo(TODAY.plusDays(21));
    }

    @Test
    void checkOut_libroInesistente_lanciaResourceNotFound() {
        when(bookRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> loanService.save(new LoanRequest(99L, 1L, null, null)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Libro non trovato");
    }

    @Test
    void checkOut_iscrittoInesistente_lanciaResourceNotFound() {
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book(1L, BookStatus.AVAILABLE, "X")));
        when(memberRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> loanService.save(new LoanRequest(1L, 99L, null, null)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Iscritto non trovato");
    }

    @Test
    void checkOut_iscrittoInattivo_lanciaBusiness() {
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book(1L, BookStatus.AVAILABLE, "X")));
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member(1L, "Luca", "Verdi", false)));
        assertThatThrownBy(() -> loanService.save(new LoanRequest(1L, 1L, null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("non è attivo");
    }

    // FE7: il blocco non dipende più dallo stato binario, ma dal numero di
    // prestiti attivi rispetto alle copie
    @Test
    void checkOut_tutteLeCopieInPrestito_lanciaBusiness() {
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book(1L, BookStatus.CHECKED_OUT, "X")));
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member(1L, "Mario", "Rossi", true)));
        when(loanRepository.countByBookIdAndStatus(1L, LoanStatus.PENDING)).thenReturn(1L);
        assertThatThrownBy(() -> loanService.save(new LoanRequest(1L, 1L, null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("non ha copie disponibili");
    }

    // ---- AM8: enrichment della posizione del libro (locationName) ----------------

    @Test
    void findById_libroConPosizione_incluielocationNameNelResponse() {
        Loan loan = pendingLoan(1L, 1L, 1L, TODAY.plusDays(14));
        Book book = book(1L, BookStatus.CHECKED_OUT, "Dune");
        book.setLocationId(7L);
        Member member = member(1L, "Mario", "Rossi", true);
        Location location = new Location();
        location.setId(7L);
        location.setName("Scaffale 3");
        location.setCorridor("Corridoio A");
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));
        when(bookRepository.findAllById(List.of(1L))).thenReturn(List.of(book));
        when(memberRepository.findAllById(List.of(1L))).thenReturn(List.of(member));
        when(locationRepository.findAllById(List.of(7L))).thenReturn(List.of(location));

        LoanResponse response = loanService.findById(1L);

        assertThat(response.memberId()).isEqualTo(1L);
        assertThat(response.locationName()).isEqualTo("Corridoio A · Scaffale 3");
    }

    @Test
    void findById_libroSenzaPosizione_locationNameNull() {
        Loan loan = pendingLoan(1L, 1L, 1L, TODAY.plusDays(14));
        Book book = book(1L, BookStatus.CHECKED_OUT, "Dune");
        Member member = member(1L, "Mario", "Rossi", true);
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));
        when(bookRepository.findAllById(List.of(1L))).thenReturn(List.of(book));
        when(memberRepository.findAllById(List.of(1L))).thenReturn(List.of(member));

        LoanResponse response = loanService.findById(1L);

        assertThat(response.locationName()).isNull();
    }

    @Test
    void findAll_paginato_incluielocationNameNellaPagina() {
        Loan loan = pendingLoan(1L, 1L, 1L, TODAY);
        Book book = book(1L, BookStatus.CHECKED_OUT, "Dune");
        book.setLocationId(7L);
        Member member = member(1L, "Mario", "Rossi", true);
        Location location = new Location();
        location.setId(7L);
        location.setName("Scaffale 3");
        Pageable pageable = PageRequest.of(0, 10);
        when(loanRepository.findAll(pageable)).thenReturn(new PageImpl<>(List.of(loan), pageable, 1));
        when(bookRepository.findAllById(List.of(1L))).thenReturn(List.of(book));
        when(memberRepository.findAllById(List.of(1L))).thenReturn(List.of(member));
        when(locationRepository.findAllById(List.of(7L))).thenReturn(List.of(location));

        var page = loanService.findAll(null, null, null, 0, 10, null);

        assertThat(page.getContent().get(0).memberId()).isEqualTo(1L);
        assertThat(page.getContent().get(0).locationName()).isEqualTo("Scaffale 3");
    }

    @Test
    void returnLoan_prestitoPending_riportaLibroADisponibile() {
        Loan loan = pendingLoan(1L, 1L, 1L, TODAY.plusDays(14));
        Book book = book(1L, BookStatus.CHECKED_OUT, "Dune");
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));
        when(loanRepository.save(loan)).thenReturn(loan);
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));

        LoanResponse response = loanService.returnLoan(1L);

        assertThat(response.status()).isEqualTo(LoanStatus.RETURNED);
        assertThat(response.returnDate()).isEqualTo(TODAY);
        assertThat(book.getStatus()).isEqualTo(BookStatus.AVAILABLE);
        verify(bookRepository).save(book);
    }

    @Test
    void returnLoan_giaRestituito_lanciaBusiness() {
        Loan loan = pendingLoan(1L, 1L, 1L, TODAY);
        loan.setStatus(LoanStatus.RETURNED);
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));
        assertThatThrownBy(() -> loanService.returnLoan(1L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("non è in attesa");
    }

    @Test
    void returnLoan_inesistente_lanciaResourceNotFound() {
        when(loanRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> loanService.returnLoan(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Prestito non trovato");
    }

    @Test
    void overdue_prestitoScaduto_eTrue() {
        Loan loan = pendingLoan(1L, 1L, 1L, TODAY.minusDays(1));
        Book book = book(1L, BookStatus.CHECKED_OUT, "X");
        Member member = member(1L, "Mario", "Rossi", true);
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));
        when(bookRepository.findAllById(List.of(1L))).thenReturn(List.of(book));
        when(memberRepository.findAllById(List.of(1L))).thenReturn(List.of(member));

        LoanResponse response = loanService.findById(1L);

        assertThat(response.overdue()).isTrue();
    }

    @Test
    void overdue_prestitoNonScaduto_o_GiaRestituito_eFalse() {
        Loan notDue = pendingLoan(1L, 1L, 1L, TODAY.plusDays(30));
        when(loanRepository.findById(1L)).thenReturn(Optional.of(notDue));
        assertThat(loanService.findById(1L).overdue()).isFalse();

        Loan returned = pendingLoan(2L, 1L, 1L, TODAY.minusDays(30));
        returned.setStatus(LoanStatus.RETURNED);
        when(loanRepository.findById(2L)).thenReturn(Optional.of(returned));
        assertThat(loanService.findById(2L).overdue()).isFalse();
    }

    @Test
    void findByMemberId_ritornaPrestitiEnriched() {
        Loan loan = pendingLoan(1L, 1L, 1L, TODAY.plusDays(14));
        Book book = book(1L, BookStatus.CHECKED_OUT, "Dune");
        Member member = member(1L, "Mario", "Rossi", true);
        when(loanRepository.findAllByMemberId(1L)).thenReturn(List.of(loan));
        when(bookRepository.findAllById(List.of(1L))).thenReturn(List.of(book));
        when(memberRepository.findAllById(List.of(1L))).thenReturn(List.of(member));

        List<LoanResponse> result = loanService.findByMemberId(1L);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).bookTitle()).isEqualTo("Dune");
        assertThat(result.get(0).memberName()).isEqualTo("Mario Rossi");
    }

    @Test
    void findAll_overdueTrue_filtraSoloScaduti() {
        Loan due = pendingLoan(1L, 1L, 1L, TODAY.minusDays(1));
        Loan notDue = pendingLoan(2L, 2L, 1L, TODAY.plusDays(1));
        when(loanRepository.findAllByStatusAndDueDateBefore(eq(LoanStatus.PENDING), eq(TODAY)))
                .thenReturn(List.of(due, notDue));
        when(bookRepository.findAllById(anyList())).thenReturn(List.of());
        when(memberRepository.findAllById(anyList())).thenReturn(List.of());

        var page = loanService.findAll(null, true, null, 0, 1, null);

        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getContent().get(0).id()).isEqualTo(1L);
    }

    @Test
    void findAll_conStato_usaQueryPaginata() {
        Loan loan = pendingLoan(1L, 1L, 1L, TODAY);
        Pageable pageable = PageRequest.of(0, 10);
        when(loanRepository.findAllByStatus(LoanStatus.PENDING, pageable))
                .thenReturn(new PageImpl<>(List.of(loan), pageable, 1));
        when(bookRepository.findAllById(anyList())).thenReturn(List.of());
        when(memberRepository.findAllById(anyList())).thenReturn(List.of());

        var page = loanService.findAll(LoanStatus.PENDING, null, null, 0, 10, null);

        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getContent().get(0).status()).isEqualTo(LoanStatus.PENDING);
    }

    // ---- FE5 (S17): filtro q (cerca per libro o iscritto) ----------------------

    @Test
    void findAll_conQuerySuTitoloLibro_filtraConSpecification() {
        Loan loan = pendingLoan(1L, 1L, 1L, TODAY);
        Book book = book(1L, BookStatus.CHECKED_OUT, "Il Nome della Rosa");
        Pageable pageable = PageRequest.of(0, 10);
        when(bookRepository.findAllByTitleContainingIgnoreCase("rosa")).thenReturn(List.of(book));
        when(bookRepository.findAllByAuthorContainingIgnoreCase("rosa")).thenReturn(List.of());
        when(memberRepository.findAllByFirstNameContainingIgnoreCase("rosa")).thenReturn(List.of());
        when(memberRepository.findAllByLastNameContainingIgnoreCase("rosa")).thenReturn(List.of());
        when(loanRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(loan), pageable, 1));
        when(bookRepository.findAllById(anyList())).thenReturn(List.of());
        when(memberRepository.findAllById(anyList())).thenReturn(List.of());

        var page = loanService.findAll(null, null, "rosa", 0, 10, null);

        assertThat(page.getTotalElements()).isEqualTo(1);
        verify(loanRepository).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    void findAll_conQuerySuNomeIscritto_eStato_filtraConSpecification() {
        Loan loan = pendingLoan(1L, 1L, 1L, TODAY);
        Member member = member(1L, "Mario", "Rossi", true);
        Pageable pageable = PageRequest.of(0, 10);
        when(bookRepository.findAllByTitleContainingIgnoreCase("mario")).thenReturn(List.of());
        when(bookRepository.findAllByAuthorContainingIgnoreCase("mario")).thenReturn(List.of());
        when(memberRepository.findAllByFirstNameContainingIgnoreCase("mario")).thenReturn(List.of(member));
        when(memberRepository.findAllByLastNameContainingIgnoreCase("mario")).thenReturn(List.of());
        when(loanRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(loan), pageable, 1));
        when(bookRepository.findAllById(anyList())).thenReturn(List.of());
        when(memberRepository.findAllById(anyList())).thenReturn(List.of());

        var page = loanService.findAll(LoanStatus.PENDING, null, "mario", 0, 10, null);

        assertThat(page.getTotalElements()).isEqualTo(1);
        verify(loanRepository).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    void findAll_conQuerySenzaCorrispondenze_ritornaPaginaVuota() {
        when(bookRepository.findAllByTitleContainingIgnoreCase("inesistente")).thenReturn(List.of());
        when(bookRepository.findAllByAuthorContainingIgnoreCase("inesistente")).thenReturn(List.of());
        when(memberRepository.findAllByFirstNameContainingIgnoreCase("inesistente")).thenReturn(List.of());
        when(memberRepository.findAllByLastNameContainingIgnoreCase("inesistente")).thenReturn(List.of());

        var page = loanService.findAll(null, null, "inesistente", 0, 10, null);

        assertThat(page.getTotalElements()).isZero();
        assertThat(page.getContent()).isEmpty();
        verify(loanRepository, never()).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    void findAll_overdueConQuery_filtraInMemoria() {
        Loan dueMatching = pendingLoan(1L, 1L, 1L, TODAY.minusDays(1));
        Loan dueOther = pendingLoan(2L, 2L, 2L, TODAY.minusDays(2));
        when(loanRepository.findAllByStatusAndDueDateBefore(eq(LoanStatus.PENDING), eq(TODAY)))
                .thenReturn(List.of(dueMatching, dueOther));
        when(bookRepository.findAllByTitleContainingIgnoreCase("rosa")).thenReturn(List.of(book(1L, BookStatus.CHECKED_OUT, "X")));
        when(bookRepository.findAllByAuthorContainingIgnoreCase("rosa")).thenReturn(List.of());
        when(memberRepository.findAllByFirstNameContainingIgnoreCase("rosa")).thenReturn(List.of());
        when(memberRepository.findAllByLastNameContainingIgnoreCase("rosa")).thenReturn(List.of());
        when(bookRepository.findAllById(anyList())).thenReturn(List.of());
        when(memberRepository.findAllById(anyList())).thenReturn(List.of());

        var page = loanService.findAll(null, true, "rosa", 0, 10, null);

        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getContent().get(0).id()).isEqualTo(1L);
    }

    // ---- FE6 (TFE6.3): sort lato API -----------------------------------------

    @Test
    void findAll_overdueConSort_ordinaInMemoria() {
        Loan older = pendingLoan(1L, 1L, 1L, TODAY.minusDays(5));
        Loan newer = pendingLoan(2L, 2L, 2L, TODAY.minusDays(1));
        when(loanRepository.findAllByStatusAndDueDateBefore(eq(LoanStatus.PENDING), eq(TODAY)))
                .thenReturn(List.of(older, newer));

        var page = loanService.findAll(null, true, null, 0, 10, "dueDate,desc");

        assertThat(page.getContent()).hasSize(2);
        assertThat(page.getContent().get(0).id()).isEqualTo(2L);
        assertThat(page.getContent().get(1).id()).isEqualTo(1L);
    }

    @Test
    void findAll_conSort_costruiscePageableConSort() {
        Loan loan = pendingLoan(1L, 1L, 1L, TODAY);
        when(loanRepository.findAll(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(loan), PageRequest.of(0, 10), 1));

        var page = loanService.findAll(null, null, null, 0, 10, "dueDate,asc");

        assertThat(page.getTotalElements()).isEqualTo(1);
        verify(loanRepository).findAll(eq(PageRequest.of(0, 10, Sort.by(Sort.Direction.ASC, "dueDate"))));
    }

    @Test
    void findAll_conCampoNonOrdinabile_lanciaBusinessException() {
        assertThatThrownBy(() -> loanService.findAll(null, null, null, 0, 10, "bookTitle,asc"))
                .isInstanceOf(BusinessException.class);
    }

    // ---- FE7 (TFE7.4): prestito multi-copia ----------------------------------

    @Test
    void checkOut_copiaDisponibile_suDueCopie_statoRestaAVAILABLE() {
        Book book = book(1L, BookStatus.AVAILABLE, "X");
        book.setCopies(2);
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member(1L, "Mario", "Rossi", true)));
        when(loanRepository.countByBookIdAndStatus(1L, LoanStatus.PENDING)).thenReturn(0L);
        when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));

        loanService.save(new LoanRequest(1L, 1L, null, null));

        assertThat(book.getStatus()).isEqualTo(BookStatus.AVAILABLE);
    }

    @Test
    void checkOut_ultimaCopiaInPrestito_statoPasseACHECKED_OUT() {
        Book book = book(1L, BookStatus.AVAILABLE, "X");
        book.setCopies(2);
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member(1L, "Mario", "Rossi", true)));
        when(loanRepository.countByBookIdAndStatus(1L, LoanStatus.PENDING)).thenReturn(1L);
        when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));

        loanService.save(new LoanRequest(1L, 1L, null, null));

        assertThat(book.getStatus()).isEqualTo(BookStatus.CHECKED_OUT);
    }

    @Test
    void checkOut_unicaCopiaGiàInPrestito_lanciaBusiness() {
        // dati pre-FE7: copies null → letti come 1 (comportamento invariato)
        Book book = book(1L, BookStatus.CHECKED_OUT, "X");
        book.setCopies(null);
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member(1L, "Mario", "Rossi", true)));
        when(loanRepository.countByBookIdAndStatus(1L, LoanStatus.PENDING)).thenReturn(1L);
        assertThatThrownBy(() -> loanService.save(new LoanRequest(1L, 1L, null, null)))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void returnLoan_rilasciaUnaCopia_statoTornaADisponibile() {
        Loan loan = pendingLoan(1L, 1L, 1L, TODAY.plusDays(14));
        Book book = book(1L, BookStatus.CHECKED_OUT, "Dune");
        book.setCopies(2);
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));
        when(loanRepository.save(loan)).thenReturn(loan);
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        // dopo il return resta una copia in prestito
        when(loanRepository.countByBookIdAndStatus(1L, LoanStatus.PENDING)).thenReturn(1L);

        loanService.returnLoan(1L);

        assertThat(book.getStatus()).isEqualTo(BookStatus.AVAILABLE);
    }
}
