package com.emanuelepaiano.amelielib.controller;

import com.emanuelepaiano.amelielib.dto.NotificationTestRequest;
import com.emanuelepaiano.amelielib.service.AdvancedSettingsService;
import com.emanuelepaiano.amelielib.service.MailService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * NS1 (TNS1.2): endpoint di test per il servizio email. Solo ADMIN
 * (il guard dei ruoli è applicato dal {@code AuthFilter} su
 * {@code /api/admin/**}). Errori: 503 servizio email non configurato,
 * 502 errore di trasporto SMTP.
 */
@RestController
@RequestMapping("/api/admin/notifications")
@Tag(name = "Notifiche", description = "Notifiche email (NS1)")
public class NotificationController {

    private final MailService mailService;
    private final AdvancedSettingsService advancedSettingsService;

    public NotificationController(MailService mailService,
                                  AdvancedSettingsService advancedSettingsService) {
        this.mailService = mailService;
        this.advancedSettingsService = advancedSettingsService;
    }

    @PostMapping("/test")
    @Operation(summary = "Invia un'email di test",
            description = "body: to (indirizzo email del destinatario, obbligatorio). "
                    + "Invia un'email di test per verificare la configurazione SMTP. "
                    + "503 se il servizio email non è configurato (Impostazioni → Avanzate), "
                    + "502 su errore di trasporto SMTP. Solo ADMIN.")
    public Map<String, String> sendTestEmail(@Valid @RequestBody NotificationTestRequest request) {
        String appName = advancedSettingsService.appName();
        String subject = "Test email da " + appName;
        String body = "Questa è un'email di test inviata da " + appName
                + " per verificare che la configurazione SMTP funzioni correttamente.";
        mailService.send(request.to(), subject, body);
        return Map.of("status", "sent", "to", request.to());
    }
}
