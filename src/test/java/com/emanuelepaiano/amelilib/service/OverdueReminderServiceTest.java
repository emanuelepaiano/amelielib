package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.dto.AdvancedSettingsRequest;
import com.emanuelepaiano.amelielib.dto.SendNotificationRequest;
import com.emanuelepaiano.amelielib.dto.SendNotificationResponse;
import com.emanuelepaiano.amelielib.dto.SendNotificationResponse.SendDetail;
import com.emanuelepaiano.amelielib.dto.SendNotificationResponse.SendStatus;
import com.emanuelepaiano.amelielib.exception.MailNotConfiguredException;
import com.emanuelepaiano.amelielib.model.Loan;
import com.emanuelepaiano.amelielib.model.LoanStatus;
import com.emanuelepaiano.amelielib.model.OverdueReminderLog;
import com.emanuelepaiano.amelielib.repository.LoanRepository;
import com.emanuelepaiano.amelielib.repository.OverdueReminderLogRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.env.StandardEnvironment;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * OPS4 (TAG4.1): unit tests of the scheduled overdue-loan email reminder job:
 * skip when disabled or the mail service is not configured, overdue member
 * selection (distinct + sorted), per-member cooldown from
 * {@code overdue_reminder_log} (configurable interval), log row only for
 * actually SENT reminders (FAILED/NO_EMAIL retried on the next run), and the
 * defensive handling of a mail failure (the scheduler thread never dies).
 */
@ExtendWith(MockitoExtension.class)
class OverdueReminderServiceTest {

    @TempDir
    Path tempDir;

    @Mock
    private OverdueReminderLogRepository reminderLogRepository;
    @Mock
    private LoanRepository loanRepository;
    @Mock
    private NotificationService notificationService;

    private AdvancedSettingsService settings;
    private OverdueReminderService service;

    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-12-09T12:00:00Z"), ZoneOffset.UTC);
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 9, 12, 0);

    @BeforeEach
    void setUp() {
        settings = new AdvancedSettingsService(new ObjectMapper(),
                tempDir.resolve("amelilib-advanced.json").toString(), new StandardEnvironment());
        service = new OverdueReminderService(reminderLogRepository, loanRepository,
                notificationService, settings, CLOCK);
    }

    // OPS4: feature disabled (default) → the job does nothing
    @Test
    void jobDisabilitato_nessunInvio() {
        service.runOverdueReminders();

        verifyNoInteractions(notificationService);
        verify(reminderLogRepository, never()).save(any());
    }

    // OPS4: feature enabled but mail service not configured → skip (no error)
    @Test
    void jobConMailNonConfigurata_nessunInvio() {
        enableReminders(null);

        service.runOverdueReminders();

        verifyNoInteractions(notificationService);
        verify(reminderLogRepository, never()).save(any());
    }

    // OPS4: no overdue PENDING loans → nothing to do
    @Test
    void jobSenzaPrestitiScaduti_nessunInvio() {
        enableReminders(null);
        when(loanRepository.findAllByStatusAndDueDateBefore(any(), any()))
                .thenReturn(List.of());

        service.runOverdueReminders();

        verifyNoInteractions(notificationService);
    }

    // OPS4: overdue member → the overdue template is sent to the eligible
    // members and a log row is saved for the SENT reminder
    @Test
    void jobConIscrittoScaduto_inviaERegistraIlLog() {
        enableReminders(null);
        when(loanRepository.findAllByStatusAndDueDateBefore(any(), any()))
                .thenReturn(List.of(loan(1L, LocalDate.now().minusDays(3))));
        when(reminderLogRepository.existsByMemberIdAndSentAtAfter(anyLong(), any()))
                .thenReturn(false);
        when(notificationService.send(any(SendNotificationRequest.class)))
                .thenReturn(response(1, 0, 0,
                        detail(1L, "anna@example.com", SendStatus.SENT, null)));

        service.runOverdueReminders();

        ArgumentCaptor<SendNotificationRequest> request =
                ArgumentCaptor.forClass(SendNotificationRequest.class);
        verify(notificationService).send(request.capture());
        assertThat(request.getValue().templateId()).isEqualTo("overdue");
        assertThat(request.getValue().recipients().kind())
                .isEqualTo(SendNotificationRequest.RecipientKind.MEMBERS);
        assertThat(request.getValue().recipients().memberIds()).containsExactly(1L);

        ArgumentCaptor<OverdueReminderLog> logRow = ArgumentCaptor.forClass(OverdueReminderLog.class);
        verify(reminderLogRepository).save(logRow.capture());
        assertThat(logRow.getValue().getMemberId()).isEqualTo(1L);
        assertThat(logRow.getValue().getSentAt()).isEqualTo(NOW);
    }

    // OPS4: multiple loans of the same member → one recipient (distinct, sorted)
    @Test
    void jobConDuplicati_deduplicaEOrdinaGliIscritti() {
        enableReminders(null);
        when(loanRepository.findAllByStatusAndDueDateBefore(any(), any()))
                .thenReturn(List.of(
                        loan(2L, LocalDate.now().minusDays(1)),
                        loan(1L, LocalDate.now().minusDays(5)),
                        loan(2L, LocalDate.now().minusDays(2)),
                        loan(1L, LocalDate.now().minusDays(4))));
        when(reminderLogRepository.existsByMemberIdAndSentAtAfter(anyLong(), any()))
                .thenReturn(false);
        when(notificationService.send(any(SendNotificationRequest.class)))
                .thenReturn(response(2, 0, 0,
                        detail(1L, "a@example.com", SendStatus.SENT, null),
                        detail(2L, "b@example.com", SendStatus.SENT, null)));

        service.runOverdueReminders();

        ArgumentCaptor<SendNotificationRequest> request =
                ArgumentCaptor.forClass(SendNotificationRequest.class);
        verify(notificationService).send(request.capture());
        assertThat(request.getValue().recipients().memberIds()).containsExactly(1L, 2L);
        verify(reminderLogRepository, times(2)).save(any(OverdueReminderLog.class));
    }

    // OPS4: member already reminded within the interval → excluded (cooldown)
    @Test
    void jobConIscrittoInCooldown_escluso() {
        enableReminders(null);
        when(loanRepository.findAllByStatusAndDueDateBefore(any(), any()))
                .thenReturn(List.of(loan(1L, LocalDate.now().minusDays(3))));
        when(reminderLogRepository.existsByMemberIdAndSentAtAfter(anyLong(), any()))
                .thenReturn(true);

        service.runOverdueReminders();

        verifyNoInteractions(notificationService);
        verify(reminderLogRepository, never()).save(any());
    }

    // OPS4: the cooldown boundary uses the configured interval (default 7 days)
    @Test
    void jobConIntervalloDefault_usaSetteGiorni() {
        enableReminders(null);
        when(loanRepository.findAllByStatusAndDueDateBefore(any(), any()))
                .thenReturn(List.of(loan(1L, LocalDate.now().minusDays(3))));
        when(reminderLogRepository.existsByMemberIdAndSentAtAfter(anyLong(), any()))
                .thenReturn(false);
        when(notificationService.send(any(SendNotificationRequest.class)))
                .thenReturn(response(1, 0, 0,
                        detail(1L, "a@example.com", SendStatus.SENT, null)));

        service.runOverdueReminders();

        verify(reminderLogRepository)
                .existsByMemberIdAndSentAtAfter(1L, NOW.minusDays(7));
    }

    // OPS4: custom interval (3 days) → the cooldown boundary follows it
    @Test
    void jobConIntervalloPersonalizzato_usaGliGiorniConfigurati() {
        enableReminders(3);
        when(loanRepository.findAllByStatusAndDueDateBefore(any(), any()))
                .thenReturn(List.of(loan(1L, LocalDate.now().minusDays(3))));
        when(reminderLogRepository.existsByMemberIdAndSentAtAfter(anyLong(), any()))
                .thenReturn(false);
        when(notificationService.send(any(SendNotificationRequest.class)))
                .thenReturn(response(1, 0, 0,
                        detail(1L, "a@example.com", SendStatus.SENT, null)));

        service.runOverdueReminders();

        verify(reminderLogRepository)
                .existsByMemberIdAndSentAtAfter(1L, NOW.minusDays(3));
    }

    // OPS4: FAILED send → no log row (retried on the next run)
    @Test
    void jobConInvioFallito_nessunaRigaDiLog() {
        enableReminders(null);
        when(loanRepository.findAllByStatusAndDueDateBefore(any(), any()))
                .thenReturn(List.of(loan(1L, LocalDate.now().minusDays(3))));
        when(reminderLogRepository.existsByMemberIdAndSentAtAfter(anyLong(), any()))
                .thenReturn(false);
        when(notificationService.send(any(SendNotificationRequest.class)))
                .thenReturn(response(0, 1, 0,
                        detail(1L, "a@example.com", SendStatus.FAILED, "invio fallito")));

        service.runOverdueReminders();

        verify(reminderLogRepository, never()).save(any());
    }

    // OPS4: member without an email → skipped, no log row
    @Test
    void jobConIscrittoSenzaEmail_saltaESenzaLog() {
        enableReminders(null);
        when(loanRepository.findAllByStatusAndDueDateBefore(any(), any()))
                .thenReturn(List.of(loan(1L, LocalDate.now().minusDays(3))));
        when(reminderLogRepository.existsByMemberIdAndSentAtAfter(anyLong(), any()))
                .thenReturn(false);
        when(notificationService.send(any(SendNotificationRequest.class)))
                .thenReturn(response(0, 0, 1,
                        detail(1L, null, SendStatus.NO_EMAIL, null)));

        service.runOverdueReminders();

        verify(reminderLogRepository, never()).save(any());
    }

    // OPS4: mixed batch → only the SENT members are logged
    @Test
    void jobConBatchMisto_registraSoloGliInviati() {
        enableReminders(null);
        when(loanRepository.findAllByStatusAndDueDateBefore(any(), any()))
                .thenReturn(List.of(
                        loan(1L, LocalDate.now().minusDays(3)),
                        loan(2L, LocalDate.now().minusDays(3)),
                        loan(3L, LocalDate.now().minusDays(3))));
        when(reminderLogRepository.existsByMemberIdAndSentAtAfter(anyLong(), any()))
                .thenReturn(false);
        when(notificationService.send(any(SendNotificationRequest.class)))
                .thenReturn(response(1, 1, 1,
                        detail(1L, "a@example.com", SendStatus.SENT, null),
                        detail(2L, "b@example.com", SendStatus.FAILED, "invio fallito"),
                        detail(3L, null, SendStatus.NO_EMAIL, null)));

        service.runOverdueReminders();

        ArgumentCaptor<OverdueReminderLog> logRow = ArgumentCaptor.forClass(OverdueReminderLog.class);
        verify(reminderLogRepository).save(logRow.capture());
        assertThat(logRow.getValue().getMemberId()).isEqualTo(1L);
    }

    // OPS4: defensive — a MailNotConfiguredException from the send never
    // propagates (the scheduler thread must not die) and no log row is saved
    @Test
    void jobConEccezioneMailNonConfigurata_nonLancia() {
        enableReminders(null);
        when(loanRepository.findAllByStatusAndDueDateBefore(any(), any()))
                .thenReturn(List.of(loan(1L, LocalDate.now().minusDays(3))));
        when(reminderLogRepository.existsByMemberIdAndSentAtAfter(anyLong(), any()))
                .thenReturn(false);
        when(notificationService.send(any(SendNotificationRequest.class)))
                .thenThrow(new MailNotConfiguredException("servizio email non configurato"));

        assertThatCode(() -> service.runOverdueReminders()).doesNotThrowAnyException();
        verify(reminderLogRepository, never()).save(any());
    }

    private void enableReminders(Integer everyDays) {
        settings.save(new AdvancedSettingsRequest(14, null, null, null, null, null,
                null, null, null,
                "localhost", 2525, null, null, "noreply@example.com", null, false,
                true, everyDays));
    }

    private Loan loan(long memberId, LocalDate dueDate) {
        Loan loan = new Loan();
        loan.setMemberId(memberId);
        loan.setDueDate(dueDate);
        loan.setStatus(LoanStatus.PENDING);
        return loan;
    }

    private static SendNotificationResponse response(int sent, int failed, int skipped,
                                                     SendDetail... details) {
        return new SendNotificationResponse(sent, failed, skipped, List.of(details));
    }

    private static SendDetail detail(long memberId, String email, SendStatus status, String error) {
        return new SendDetail(memberId, email, status, error);
    }
}
