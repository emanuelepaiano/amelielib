package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.dto.PreviewResponse;
import com.emanuelepaiano.amelielib.dto.SendNotificationRequest;
import com.emanuelepaiano.amelielib.dto.SendNotificationResponse;
import com.emanuelepaiano.amelielib.exception.BusinessException;
import com.emanuelepaiano.amelielib.exception.MailNotConfiguredException;
import com.emanuelepaiano.amelielib.exception.MailSendException;
import com.emanuelepaiano.amelielib.exception.ResourceNotFoundException;
import com.emanuelepaiano.amelielib.model.Loan;
import com.emanuelepaiano.amelielib.model.LoanStatus;
import com.emanuelepaiano.amelielib.model.Member;
import com.emanuelepaiano.amelielib.repository.LoanRepository;
import com.emanuelepaiano.amelielib.repository.MemberRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * NS2: email notification business logic.
 * `preview` renders the template for a member without sending anything
 * (TNS2.2); `send` renders the template for the selected recipients and
 * sends one email per member (TNS2.3).
 */
@Service
public class NotificationService {

    private final TemplateService templateService;
    private final MemberRepository memberRepository;
    private final LoanRepository loanRepository;
    private final TemplateRenderer renderer;
    private final MailService mailService;
    private final AdvancedSettingsService advancedSettingsService;

    public NotificationService(TemplateService templateService, MemberRepository memberRepository,
                              LoanRepository loanRepository, TemplateRenderer renderer,
                              MailService mailService, AdvancedSettingsService advancedSettingsService) {
        this.templateService = templateService;
        this.memberRepository = memberRepository;
        this.loanRepository = loanRepository;
        this.renderer = renderer;
        this.mailService = mailService;
        this.advancedSettingsService = advancedSettingsService;
    }

    /**
     * NS2 (TNS2.2): renders the template for the given member without
     * sending anything.
     *
     * @throws ResourceNotFoundException if the template id or the member id
     *                                   is unknown (404)
     */
    public PreviewResponse preview(String templateId, Long memberId) {
        TemplateService.Template template = templateService.get(templateId);
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Iscritto non trovato con ID " + memberId));
        TemplateRenderer.RenderedEmail rendered = renderer.render(template, member);
        return new PreviewResponse(rendered.subject(), rendered.body());
    }

    /**
     * NS2 (TNS2.3): sends the template to the selected recipients.
     * `subject`/`body` in the request override the template's values
     * (still rendered with the placeholders per member). Members without
     * an email are skipped (NO_EMAIL); a per-member transport failure is
     * reported as FAILED without aborting the batch.
     *
     * @throws MailNotConfiguredException if the mail service is not
     *                                    configured (503, before any send)
     * @throws ResourceNotFoundException  if the template id is unknown, or
     *                                    (kind=MEMBERS) any member id is
     *                                    unknown (404)
     * @throws BusinessException          if kind=MEMBERS and the member id
     *                                    list is empty (400)
     */
    public SendNotificationResponse send(SendNotificationRequest request) {
        TemplateService.Template template = templateService.get(request.templateId());
        if (!advancedSettingsService.mailConfig().configured()) {
            throw new MailNotConfiguredException(
                    "Servizio email non configurato: imposta host e mittente nelle impostazioni avanzate");
        }
        List<Member> recipients = resolveRecipients(request.recipients());
        TemplateService.Template effective = new TemplateService.Template(
                template.id(),
                notBlank(request.subject()) ? request.subject() : template.subject(),
                notBlank(request.body()) ? request.body() : template.body());

        List<SendNotificationResponse.SendDetail> details = new ArrayList<>();
        int sent = 0;
        int failed = 0;
        int skipped = 0;
        for (Member member : recipients) {
            if (!notBlank(member.getEmail())) {
                skipped++;
                details.add(new SendNotificationResponse.SendDetail(
                        member.getId(), null, SendNotificationResponse.SendStatus.NO_EMAIL, null));
                continue;
            }
            TemplateRenderer.RenderedEmail rendered = renderer.render(effective, member);
            try {
                mailService.send(member.getEmail(), rendered.subject(), rendered.body());
                sent++;
                details.add(new SendNotificationResponse.SendDetail(
                        member.getId(), member.getEmail(), SendNotificationResponse.SendStatus.SENT, null));
            } catch (MailSendException e) {
                failed++;
                details.add(new SendNotificationResponse.SendDetail(
                        member.getId(), member.getEmail(), SendNotificationResponse.SendStatus.FAILED, e.getMessage()));
            }
        }
        return new SendNotificationResponse(sent, failed, skipped, details);
    }

    /**
     * Resolves the recipients of the send:
     * `OVERDUE` → all members with at least one overdue PENDING loan
     * (same rule as GET /api/loans?overdue=true);
     * `MEMBERS` → the explicit ids (404 if any is unknown, 400 if the list
     * is empty). The requested order is preserved for MEMBERS.
     */
    private List<Member> resolveRecipients(SendNotificationRequest.Recipients recipients) {
        if (recipients.kind() == SendNotificationRequest.RecipientKind.OVERDUE) {
            List<Long> memberIds = loanRepository
                    .findAllByStatusAndDueDateBefore(LoanStatus.PENDING, LocalDate.now())
                    .stream()
                    .map(Loan::getMemberId)
                    .distinct()
                    .sorted()
                    .toList();
            return memberRepository.findAllById(memberIds);
        }
        if (recipients.memberIds() == null || recipients.memberIds().isEmpty()) {
            throw new BusinessException("memberIds è richiesto quando kind è MEMBERS");
        }
        List<Long> ids = recipients.memberIds().stream().distinct().toList();
        List<Member> members = memberRepository.findAllById(ids);
        if (members.size() != ids.size()) {
            Set<Long> found = members.stream().map(Member::getId).collect(Collectors.toSet());
            List<Long> missing = ids.stream().filter(id -> !found.contains(id)).sorted().toList();
            throw new ResourceNotFoundException("Iscritti non trovati con ID " + missing);
        }
        Map<Long, Member> byId = members.stream().collect(Collectors.toMap(Member::getId, m -> m));
        return ids.stream().map(byId::get).toList();
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
