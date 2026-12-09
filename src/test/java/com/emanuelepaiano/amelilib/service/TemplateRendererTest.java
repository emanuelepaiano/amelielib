package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.dto.AdvancedSettingsRequest;
import com.emanuelepaiano.amelielib.model.Book;
import com.emanuelepaiano.amelielib.model.BookStatus;
import com.emanuelepaiano.amelielib.model.Loan;
import com.emanuelepaiano.amelielib.model.LoanStatus;
import com.emanuelepaiano.amelielib.model.Member;
import com.emanuelepaiano.amelielib.repository.BookRepository;
import com.emanuelepaiano.amelielib.repository.LoanRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.env.StandardEnvironment;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * NS2 (TNS2.2): unit tests (Mockito) of {@link TemplateRenderer} — known
 * placeholders replaced, unknown placeholders left as-is, known placeholder
 * with a null value left as-is, overdue books list, app identity from the
 * advanced settings (real service on a temp file, MailServiceTest pattern).
 */
@ExtendWith(MockitoExtension.class)
class TemplateRendererTest {

    @TempDir
    Path tempDir;

    @Mock
    private LoanRepository loanRepository;
    @Mock
    private BookRepository bookRepository;

    private AdvancedSettingsService advancedSettingsService;
    private TemplateRenderer renderer;

    private static final LocalDate TODAY = LocalDate.now();
    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ITALIAN);

    @BeforeEach
    void setUp() {
        advancedSettingsService = new AdvancedSettingsService(new ObjectMapper(),
                tempDir.resolve("amelilib-advanced.json").toString(), new StandardEnvironment());
        renderer = new TemplateRenderer(loanRepository, bookRepository, advancedSettingsService);
        lenient().when(loanRepository.findAllByStatusAndDueDateBefore(LoanStatus.PENDING, TODAY))
                .thenReturn(List.of());
        lenient().when(bookRepository.findAllById(anyList())).thenReturn(List.of());
    }

    private Member member(Long id, String firstName, String lastName, String email) {
        Member member = new Member(firstName, lastName, email, "3331234567", TODAY);
        member.setId(id);
        return member;
    }

    private Book book(Long id, String title) {
        Book book = new Book(title, "Autore", "isbn-" + id, TODAY, "Fantasy", BookStatus.CHECKED_OUT);
        book.setId(id);
        return book;
    }

    private Loan overdueLoan(Long bookId, Long memberId, LocalDate dueDate) {
        return new Loan(bookId, memberId, dueDate.minusDays(30), dueDate);
    }

    // TNS2.2: all known placeholders are replaced with the member's data
    @Test
    void renderConTuttiIPlaceholders_sostituisceITutti() {
        Member member = member(1L, "Maria", "Rossi", "maria@example.com");
        when(loanRepository.findAllByStatusAndDueDateBefore(LoanStatus.PENDING, TODAY))
                .thenReturn(List.of(overdueLoan(10L, 1L, TODAY.minusDays(3))));
        when(bookRepository.findAllById(anyList())).thenReturn(List.of(book(10L, "Il Signore degli Anelli")));

        TemplateRenderer.RenderedEmail rendered = renderer.render(
                new TemplateService.Template("overdue",
                        "Prestiti in ritardo — {{appName}}",
                        "Gentile {{firstName}} {{lastName}} <{{email}}>,\n"
                                + "{{loanCount}} in ritardo:\n{{overdueBooks}}\n"
                                + "{{appName}} — {{appTagline}}\n{{date}}"),
                member);

        assertThat(rendered.subject()).isEqualTo("Prestiti in ritardo — Amelielib");
        assertThat(rendered.body())
                .contains("Gentile Maria Rossi <maria@example.com>,")
                .contains("1 in ritardo:")
                .contains("- Il Signore degli Anelli (scadenza " + TODAY.minusDays(3).format(DATE_FORMAT) + ")")
                .contains("Amelielib — la libreria di amelie")
                .contains(TODAY.format(DATE_FORMAT));
    }

    // TNS2.2: unknown placeholders are left as-is
    @Test
    void renderConPlaceholderSconosciuto_loLasciaInvariato() {
        Member member = member(1L, "Maria", "Rossi", "maria@example.com");

        TemplateRenderer.RenderedEmail rendered = renderer.render(
                new TemplateService.Template("generic", "Ciao {{unknownThing}}",
                        "Ciao {{firstName}}, {{unknownThing}} e {{firstName}}"),
                member);

        assertThat(rendered.subject()).isEqualTo("Ciao {{unknownThing}}");
        assertThat(rendered.body()).isEqualTo("Ciao Maria, {{unknownThing}} e Maria");
    }

    // TNS2.2: known placeholder with a null value (no email) is left as-is
    @Test
    void renderSenzaEmail_lasciaIlPlaceholderEmail() {
        Member member = member(1L, "Maria", "Rossi", null);

        TemplateRenderer.RenderedEmail rendered = renderer.render(
                new TemplateService.Template("generic", "A {{email}}", "Contatta {{email}}"),
                member);

        assertThat(rendered.subject()).isEqualTo("A {{email}}");
        assertThat(rendered.body()).isEqualTo("Contatta {{email}}");
    }

    // TNS2.2: no overdue loans → loanCount 0 and empty overdueBooks
    @Test
    void renderSenzaPrestitiScaduti_zeroEListaVuota() {
        Member member = member(1L, "Maria", "Rossi", "maria@example.com");

        TemplateRenderer.RenderedEmail rendered = renderer.render(
                new TemplateService.Template("overdue", "{{loanCount}}", "{{overdueBooks}}"),
                member);

        assertThat(rendered.subject()).isEqualTo("0");
        assertThat(rendered.body()).isEmpty();
    }

    // TNS2.2: only the member's own overdue loans are counted (other members' excluded)
    @Test
    void overdueLoans_filtraPerIscritto() {
        Member member = member(1L, "Maria", "Rossi", "maria@example.com");
        when(loanRepository.findAllByStatusAndDueDateBefore(LoanStatus.PENDING, TODAY))
                .thenReturn(List.of(
                        overdueLoan(10L, 1L, TODAY.minusDays(3)),
                        overdueLoan(11L, 1L, TODAY.minusDays(1)),
                        overdueLoan(12L, 2L, TODAY.minusDays(5))));
        when(bookRepository.findAllById(anyList()))
                .thenReturn(List.of(book(10L, "Libro A"), book(11L, "Libro B")));

        assertThat(renderer.overdueLoans(1L)).hasSize(2);

        TemplateRenderer.RenderedEmail rendered = renderer.render(
                new TemplateService.Template("overdue", "{{loanCount}}", "{{overdueBooks}}"),
                member);

        assertThat(rendered.subject()).isEqualTo("2");
        assertThat(rendered.body())
                .contains("Libro A")
                .contains("Libro B")
                .doesNotContain("Libro C");
    }

    // TNS2.2: app identity from the advanced settings (custom name/tagline)
    @Test
    void renderConIdentitaPersonalizzata_usaLeImpostazioni() {
        advancedSettingsService.save(new AdvancedSettingsRequest(
                14, ",", "Biblioteca Rossi", "il nostro punto di lettura",
                null, null, null, null, null,
                null, null, null, null, null, null, null, null, null));
        Member member = member(1L, "Maria", "Rossi", "maria@example.com");

        TemplateRenderer.RenderedEmail rendered = renderer.render(
                new TemplateService.Template("generic", "{{appName}}", "{{appTagline}}"),
                member);

        assertThat(rendered.subject()).isEqualTo("Biblioteca Rossi");
        assertThat(rendered.body()).isEqualTo("il nostro punto di lettura");
    }

    // TNS2.2: a loan whose book was deleted renders the title as "?"
    @Test
    void renderConLibroAssente_titoloDomanda() {
        Member member = member(1L, "Maria", "Rossi", "maria@example.com");
        when(loanRepository.findAllByStatusAndDueDateBefore(LoanStatus.PENDING, TODAY))
                .thenReturn(List.of(overdueLoan(99L, 1L, TODAY.minusDays(3))));
        when(bookRepository.findAllById(anyList())).thenReturn(List.of());

        TemplateRenderer.RenderedEmail rendered = renderer.render(
                new TemplateService.Template("overdue", "s", "{{overdueBooks}}"),
                member);

        assertThat(rendered.body()).contains("- ?");
    }
}
