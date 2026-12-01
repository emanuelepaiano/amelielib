package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.model.Book;
import com.emanuelepaiano.amelielib.model.Loan;
import com.emanuelepaiano.amelielib.model.LoanStatus;
import com.emanuelepaiano.amelielib.model.Member;
import com.emanuelepaiano.amelielib.repository.BookRepository;
import com.emanuelepaiano.amelielib.repository.LoanRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * NS2 (TNS2.2): rendering engine for the email templates.
 * Replaces the known {@code {{placeholders}}} of a template with the data of
 * the given member (name, email, app identity, today's date, overdue loans);
 * unknown placeholders are left as-is.
 *
 * <p>Available placeholders:
 * <ul>
 *   <li>{@code {{firstName}}}, {@code {{lastName}}}, {@code {{email}}} — the member;</li>
 *   <li>{@code {{appName}}}, {@code {{appTagline}}} — the app identity (advanced settings);</li>
 *   <li>{@code {{date}}} — today's date (dd/MM/yyyy);</li>
 *   <li>{@code {{loanCount}}} — the number of the member's overdue loans;</li>
 *   <li>{@code {{overdueBooks}}} — the member's overdue books, one per line
 *       (title + due date).</li>
 * </ul>
 * A known placeholder whose value is {@code null} (e.g. a member without
 * email) is left as-is, like an unknown one.
 */
@Service
public class TemplateRenderer {

    /** A {@code {{placeholder}}} token (inner text without braces). */
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{\\s*([^{}]+?)\\s*\\}\\}");

    /** Date format used for {@code {{date}}} and the overdue due dates. */
    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ITALIAN);

    private final LoanRepository loanRepository;
    private final BookRepository bookRepository;
    private final AdvancedSettingsService advancedSettingsService;

    public TemplateRenderer(LoanRepository loanRepository, BookRepository bookRepository,
                           AdvancedSettingsService advancedSettingsService) {
        this.loanRepository = loanRepository;
        this.bookRepository = bookRepository;
        this.advancedSettingsService = advancedSettingsService;
    }

    /**
     * Renders the subject and body of the template for the given member.
     *
     * @param template the template to render (subject + body with placeholders)
     * @param member   the member the email is addressed to
     * @return the rendered subject and body (no mail is sent here)
     */
    public RenderedEmail render(TemplateService.Template template, Member member) {
        List<Loan> overdue = overdueLoans(member.getId());
        Map<String, String> values = new HashMap<>();
        values.put("firstName", member.getFirstName());
        values.put("lastName", member.getLastName());
        values.put("email", member.getEmail());
        values.put("appName", advancedSettingsService.appName());
        values.put("appTagline", advancedSettingsService.appTagline());
        values.put("date", LocalDate.now().format(DATE_FORMAT));
        values.put("loanCount", String.valueOf(overdue.size()));
        values.put("overdueBooks", overdueBooks(overdue));
        return new RenderedEmail(substitute(template.subject(), values),
                substitute(template.body(), values));
    }

    /**
     * The member's overdue loans: PENDING with a due date in the past
     * (same rule as the {@code overdue} filter of {@code GET /api/loans}).
     */
    public List<Loan> overdueLoans(Long memberId) {
        return loanRepository.findAllByStatusAndDueDateBefore(LoanStatus.PENDING, LocalDate.now())
                .stream()
                .filter(loan -> memberId.equals(loan.getMemberId()))
                .toList();
    }

    /**
     * The {@code {{overdueBooks}}} value: one line per overdue loan
     * ({@code - <title> (scadenza dd/MM/yyyy)}), empty if there are none.
     */
    private String overdueBooks(List<Loan> overdue) {
        if (overdue.isEmpty()) {
            return "";
        }
        List<Long> bookIds = overdue.stream().map(Loan::getBookId).distinct().toList();
        Map<Long, String> titles = bookRepository.findAllById(bookIds).stream()
                .collect(Collectors.toMap(Book::getId, Book::getTitle));
        return overdue.stream()
                .map(loan -> "- " + titles.getOrDefault(loan.getBookId(), "?")
                        + " (scadenza " + loan.getDueDate().format(DATE_FORMAT) + ")")
                .collect(Collectors.joining("\n"));
    }

    /**
     * Replaces the known placeholders with their values; a known placeholder
     * with a {@code null} value and any unknown placeholder are left as-is.
     */
    private String substitute(String text, Map<String, String> values) {
        if (text == null) {
            return "";
        }
        Matcher matcher = PLACEHOLDER.matcher(text);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            String value = values.get(matcher.group(1));
            matcher.appendReplacement(result,
                    Matcher.quoteReplacement(value != null ? value : matcher.group()));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    /** The rendered subject and body of a template. */
    public record RenderedEmail(String subject, String body) {}
}
