package com.emanuelepaiano.amelielib.controller;

import com.emanuelepaiano.amelielib.dto.PreviewRequest;
import com.emanuelepaiano.amelielib.dto.PreviewResponse;
import com.emanuelepaiano.amelielib.dto.SendNotificationRequest;
import com.emanuelepaiano.amelielib.dto.SendNotificationResponse;
import com.emanuelepaiano.amelielib.dto.TemplateResponse;
import com.emanuelepaiano.amelielib.dto.TemplateUpdateRequest;
import com.emanuelepaiano.amelielib.service.NotificationService;
import com.emanuelepaiano.amelielib.service.TemplateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * NS2: email notification endpoints (templates, preview, send).
 * ADMIN only — the role guard is applied by {@code AuthFilter} on
 * {@code /api/notifications/**}.
 */
@RestController
@RequestMapping("/api/notifications")
@Tag(name = "Notifiche email", description = "Notifiche email (NS2)")
public class EmailNotificationController {

    private final TemplateService templateService;
    private final NotificationService notificationService;

    public EmailNotificationController(TemplateService templateService,
                                       NotificationService notificationService) {
        this.templateService = templateService;
        this.notificationService = notificationService;
    }

    @GetMapping("/templates")
    @Operation(summary = "Elenca i template email",
            description = "Restituisce i template email (id, subject, body). "
                    + "Al primo accesso il file viene seminato con i due default `overdue` e `generic`. "
                    + "Solo ADMIN.")
    public List<TemplateResponse> listTemplates() {
        return templateService.list();
    }

    @PutMapping("/templates/{id}")
    @Operation(summary = "Personalizza un template",
            description = "body: subject (obbligatorio, max 200 caratteri) + body (obbligatorio, max 4000 caratteri). "
                    + "Personalizza subject e body del template con l'id indicato (l'id è immutabile). "
                    + "404 se l'id è sconosciuto. Solo ADMIN.")
    public TemplateResponse updateTemplate(@PathVariable String id,
                                           @Valid @RequestBody TemplateUpdateRequest request) {
        return templateService.update(id, request.subject(), request.body());
    }

    @PostMapping("/preview")
    @Operation(summary = "Anteprima di una notifica",
            description = "body: templateId (obbligatorio) + memberId (obbligatorio). "
                    + "Rende il template per l'iscritto indicato (sostituzione dei {{placeholder}}) "
                    + "senza inviare nulla. 404 se il template o l'iscritto sono sconosciuti. Solo ADMIN.")
    public PreviewResponse preview(@Valid @RequestBody PreviewRequest request) {
        return notificationService.preview(request.templateId(), request.memberId());
    }

    @PostMapping("/send")
    @Operation(summary = "Invia una notifica email",
            description = "body: templateId (obbligatorio) + recipients {kind: OVERDUE|MEMBERS, memberIds: [...]} (obbligatorio) "
                    + "+ subject/body opzionali (override del template, renderizzati con i {{placeholder}} per iscritto). "
                    + "kind=OVERDUE → tutti gli iscritti con almeno un prestito PENDING scaduto; "
                    + "kind=MEMBERS → gli iscritti indicati (404 se sconosciuti, 400 se la lista è vuota). "
                    + "Iscritti senza email → skipped (NO_EMAIL); un errore di trasporto per iscritto → FAILED senza interrompere il batch. "
                    + "Risposta: {sent, failed, skipped, details: [{memberId, email, status: SENT|FAILED|NO_EMAIL, error?}]}. "
                    + "503 se il servizio email non è configurato. Solo ADMIN.")
    public SendNotificationResponse send(@Valid @RequestBody SendNotificationRequest request) {
        return notificationService.send(request);
    }
}
