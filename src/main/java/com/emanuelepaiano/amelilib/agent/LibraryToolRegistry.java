package com.emanuelepaiano.amelielib.agent;

import com.emanuelepaiano.amelielib.exception.MailNotConfiguredException;
import com.emanuelepaiano.amelielib.exception.MailSendException;
import com.emanuelepaiano.amelielib.mcp.LibraryMcpTools;
import com.emanuelepaiano.amelielib.model.Role;
import com.emanuelepaiano.amelielib.service.AuthService.AuthenticatedUser;
import com.emanuelepaiano.amelielib.service.MailService;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * AG3 (TAG3.1): espone i tool MCP (AG1) all'assistente — zero duplicazione:
 * riusa le definizioni e gli handler di {@link LibraryMcpTools#specifications()}.
 * Gli handler MCP ignorano l'exchange, quindi l'esecuzione senza sessione
 * MCP ({@code apply(null, ...)}) è equivalente a quella del server.
 * AG5 (TAG5.1/TAG5.2): aggiunge il tool {@code send_email} (solo ADMIN),
 * che invia email di notifica in testo libero via {@link MailService} (NS1);
 * il tool non è esposto via MCP (operazione riservata agli Administrator).
 */
@Component
public class LibraryToolRegistry {

    /** AG5: nome del tool di invio email (solo assistente, solo ADMIN). */
    public static final String SEND_EMAIL_TOOL = "send_email";

    /** AG5: lunghezza massima dell'oggetto dell'email. */
    public static final int MAX_SUBJECT_LENGTH = 200;

    /** AG5: lunghezza massima del corpo dell'email. */
    public static final int MAX_BODY_LENGTH = 4000;

    /** AG5: validazione leggera dell'indirizzo email del destinatario. */
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final LibraryMcpTools tools;
    private final MailService mailService;

    public LibraryToolRegistry(LibraryMcpTools tools, MailService mailService) {
        this.tools = tools;
        this.mailService = mailService;
    }

    /**
     * AG5 (TAG5.2): definizioni tool nel formato OpenAI (parametro {@code tools}
     * del provider). Il tool {@code send_email} è incluso solo per il ruolo
     * ADMIN: per gli altri ruoli non compare nella spec (il modello non può
     * nemmeno richiederlo).
     */
    public List<ToolSpec> specs(AuthenticatedUser user) {
        List<ToolSpec> specs = tools.specifications().stream()
                .map(spec -> new ToolSpec(
                        spec.tool().name(),
                        spec.tool().description(),
                        spec.tool().inputSchema()))
                .toList();
        if (user != null && user.role() == Role.ADMIN) {
            List<ToolSpec> withEmail = new ArrayList<>(specs);
            withEmail.add(sendEmailSpec());
            return withEmail;
        }
        return specs;
    }

    /**
     * Esegue un tool per nome (stessi handler del server MCP AG1).
     * Restituisce il risultato come testo (JSON o messaggio d'errore);
     * tool sconosciuto → testo d'errore che il modello può auto-correggere.
     * AG5 (TAG5.2): {@code send_email} è eseguito solo per il ruolo ADMIN,
     * gli altri ruoli ricevono un errore che il modello può comunicare.
     */
    public String execute(String name, Map<String, Object> args, AuthenticatedUser user) {
        if (SEND_EMAIL_TOOL.equals(name)) {
            if (user == null || user.role() != Role.ADMIN) {
                return "Errore: l'invio di email è riservato agli Administrator";
            }
            return executeSendEmail(args);
        }
        Optional<McpServerFeatures.SyncToolSpecification> spec = tools.specifications().stream()
                .filter(s -> s.tool().name().equals(name))
                .findFirst();
        if (spec.isEmpty()) {
            return "Errore: tool sconosciuto: " + name;
        }
        McpSchema.CallToolResult result = spec.get().callHandler()
                .apply(null, new McpSchema.CallToolRequest(name, args == null ? Map.of() : args));
        StringBuilder sb = new StringBuilder();
        for (McpSchema.Content c : result.content()) {
            if (c instanceof McpSchema.TextContent text) {
                if (sb.length() > 0) {
                    sb.append('\n');
                }
                sb.append(text.text());
            }
        }
        String text = sb.toString();
        return Boolean.TRUE.equals(result.isError()) ? "Errore: " + text : text;
    }

    /**
     * AG5 (TAG5.1): valida gli argomenti e invia l'email via
     * {@link MailService#send(String, String, String)}. Gli errori del
     * servizio email (503 non configurato, 502 trasporto) diventano testo
     * d'errore del tool, così il modello può riferirli all'utente.
     */
    private String executeSendEmail(Map<String, Object> args) {
        String to = str(args, "to");
        String subject = str(args, "subject");
        String body = str(args, "body");
        if (to == null || to.isBlank() || !EMAIL_PATTERN.matcher(to.trim()).matches()) {
            return "Errore: 'to' deve essere un indirizzo email valido";
        }
        if (subject == null || subject.isBlank()) {
            return "Errore: 'subject' è obbligatorio";
        }
        if (subject.length() > MAX_SUBJECT_LENGTH) {
            return "Errore: 'subject' deve avere al massimo " + MAX_SUBJECT_LENGTH + " caratteri";
        }
        if (body == null || body.isBlank()) {
            return "Errore: 'body' è obbligatorio";
        }
        if (body.length() > MAX_BODY_LENGTH) {
            return "Errore: 'body' deve avere al massimo " + MAX_BODY_LENGTH + " caratteri";
        }
        try {
            mailService.send(to.trim(), subject, body);
            return "Email inviata a " + to.trim();
        } catch (MailNotConfiguredException e) {
            return "Errore: servizio email non configurato (503): " + e.getMessage();
        } catch (MailSendException e) {
            return "Errore: invio email fallito (502): " + e.getMessage();
        }
    }

    /** AG5: spec OpenAI del tool send_email. */
    private static ToolSpec sendEmailSpec() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("to", Map.of("type", "string",
                "description", "Destinatario: indirizzo email valido"));
        properties.put("subject", Map.of("type", "string",
                "description", "Oggetto dell'email (max " + MAX_SUBJECT_LENGTH + " caratteri)"));
        properties.put("body", Map.of("type", "string",
                "description", "Corpo del messaggio in testo libero (max " + MAX_BODY_LENGTH + " caratteri)"));
        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put("type", "object");
        parameters.put("properties", properties);
        parameters.put("required", List.of("to", "subject", "body"));
        return new ToolSpec(SEND_EMAIL_TOOL,
                "Invia un'email di notifica a un destinatario (solo Administrator). "
                        + "Componi tu subject e body in base alla richiesta dell'utente.",
                parameters);
    }

    private static String str(Map<String, Object> args, String key) {
        Object v = args == null ? null : args.get(key);
        return v == null ? null : v.toString();
    }
}
