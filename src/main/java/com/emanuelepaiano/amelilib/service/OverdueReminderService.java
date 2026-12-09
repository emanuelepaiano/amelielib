package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.dto.SendNotificationRequest;
import com.emanuelepaiano.amelielib.dto.SendNotificationResponse;
import com.emanuelepaiano.amelielib.exception.MailNotConfiguredException;
import com.emanuelepaiano.amelielib.model.Loan;
import com.emanuelepaiano.amelielib.model.LoanStatus;
import com.emanuelepaiano.amelielib.model.OverdueReminderLog;
import com.emanuelepaiano.amelielib.repository.LoanRepository;
import com.emanuelepaiano.amelielib.repository.OverdueReminderLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * OPS4 (TAG4.1): scheduled email reminders for overdue loans.
 * Runs hourly: for every member with at least one overdue PENDING loan it
 * sends the NS2 {@code overdue} template at most once per configured
 * interval ({@code overdueRemindersEveryDays} advanced setting, default 7
 * days). The per-member cooldown is tracked in {@code overdue_reminder_log}
 * (one row per actually SENT reminder, so a FAILED send is retried on the
 * next run). The job skips silently (log only) when the feature is
 * disabled or the mail service is not configured; per-member mail failures
 * (NS2 pattern) never abort the batch.
 */
@Service
public class OverdueReminderService {

    /** OPS4: id of the NS2 template used for the reminders. */
    public static final String OVERDUE_TEMPLATE_ID = "overdue";

    private static final Logger log = LoggerFactory.getLogger(OverdueReminderService.class);

    private final OverdueReminderLogRepository reminderLogRepository;
    private final LoanRepository loanRepository;
    private final NotificationService notificationService;
    private final AdvancedSettingsService advancedSettingsService;
    private final Clock clock;

    public OverdueReminderService(OverdueReminderLogRepository reminderLogRepository,
                                 LoanRepository loanRepository,
                                 NotificationService notificationService,
                                 AdvancedSettingsService advancedSettingsService,
                                 Clock clock) {
        this.reminderLogRepository = reminderLogRepository;
        this.loanRepository = loanRepository;
        this.notificationService = notificationService;
        this.advancedSettingsService = advancedSettingsService;
        this.clock = clock;
    }

    /**
     * OPS4 (TAG4.1): one pass of the scheduled job (hourly). Skips silently
     * when the feature is disabled or the mail service is not configured.
     */
    @Scheduled(cron = "0 0 * * * *")
    public void runOverdueReminders() {
        if (!advancedSettingsService.overdueRemindersEnabled()) {
            return;
        }
        if (!advancedSettingsService.mailConfig().configured()) {
            log.info("Overdue reminders skipped: mail service not configured");
            return;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate today = LocalDate.now(clock);
        List<Long> overdueMemberIds = loanRepository
                .findAllByStatusAndDueDateBefore(LoanStatus.PENDING, today)
                .stream()
                .map(Loan::getMemberId)
                .distinct()
                .sorted()
                .toList();
        if (overdueMemberIds.isEmpty()) {
            return;
        }
        LocalDateTime cooldownBefore =
                now.minusDays(advancedSettingsService.overdueRemindersEveryDays());
        List<Long> eligible = overdueMemberIds.stream()
                .filter(memberId ->
                        !reminderLogRepository.existsByMemberIdAndSentAtAfter(memberId, cooldownBefore))
                .toList();
        if (eligible.isEmpty()) {
            return;
        }
        try {
            SendNotificationResponse response = notificationService.send(
                    new SendNotificationRequest(
                            OVERDUE_TEMPLATE_ID,
                            new SendNotificationRequest.Recipients(
                                    SendNotificationRequest.RecipientKind.MEMBERS, eligible),
                            null, null));
            for (SendNotificationResponse.SendDetail detail : response.details()) {
                if (detail.status() == SendNotificationResponse.SendStatus.SENT) {
                    reminderLogRepository.save(new OverdueReminderLog(detail.memberId(), now));
                }
            }
            log.info("Overdue reminders: sent={}, failed={}, skipped={}",
                    response.sent(), response.failed(), response.skipped());
        } catch (MailNotConfiguredException e) {
            // Defensive: the configuration is checked above; the scheduler
            // thread must never die because of a mail failure.
            log.info("Overdue reminders skipped: {}", e.getMessage());
        }
    }
}
