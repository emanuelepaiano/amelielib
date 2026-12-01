package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.dto.TemplateResponse;
import com.emanuelepaiano.amelielib.exception.BusinessException;
import com.emanuelepaiano.amelielib.exception.ResourceNotFoundException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * NS2 (TNS2.1): email templates stored outside the business database, in a
 * JSON file ({@code data/amelilib-templates.json} by default, path
 * overridable via the property {@code amelilib.templates-file}).
 * Templates are plain text with {@code {{placeholders}}} (see
 * {@link TemplateRenderer}). On first read the file is seeded with two
 * defaults: {@link #TEMPLATE_OVERDUE} (overdue loans) and
 * {@link #TEMPLATE_GENERIC} (free message). The template {@code id} is
 * immutable; only subject and body are customizable.
 * File absent → defaults (seeded); file corrupt → defaults.
 */
@Service
public class TemplateService {

    /** ID of the default template for overdue loans. */
    public static final String TEMPLATE_OVERDUE = "overdue";

    /** ID of the default template for free messages. */
    public static final String TEMPLATE_GENERIC = "generic";

    private static final Logger log = LoggerFactory.getLogger(TemplateService.class);

    private final ObjectMapper objectMapper;
    private final String filePath;

    public TemplateService(ObjectMapper objectMapper,
                           @Value("${amelilib.templates-file:data/amelilib-templates.json}") String filePath) {
        this.objectMapper = objectMapper;
        this.filePath = filePath;
    }

    /** All templates (the file is seeded with the defaults if absent). */
    public List<TemplateResponse> list() {
        return load().stream()
                .map(t -> new TemplateResponse(t.id(), t.subject(), t.body()))
                .toList();
    }

    /**
     * Template with the given id (the internal record, used by the renderer).
     *
     * @throws ResourceNotFoundException if the id is unknown (404)
     */
    public Template get(String id) {
        return load().stream()
                .filter(t -> t.id().equals(id))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Template not found with ID " + id));
    }

    /**
     * Customizes the subject and body of a template (the id is immutable).
     *
     * @throws ResourceNotFoundException if the id is unknown (404)
     */
    public TemplateResponse update(String id, String subject, String body) {
        List<Template> templates = load();
        if (templates.stream().noneMatch(t -> t.id().equals(id))) {
            throw new ResourceNotFoundException("Template not found with ID " + id);
        }
        List<Template> updated = templates.stream()
                .map(t -> t.id().equals(id) ? new Template(t.id(), subject, body) : t)
                .toList();
        write(updated);
        return new TemplateResponse(id, subject, body);
    }

    /** Loads the templates from the file; file absent → defaults (seeded), corrupt → defaults. */
    private List<Template> load() {
        Path path = Path.of(filePath);
        if (!Files.isRegularFile(path)) {
            List<Template> defaults = defaults();
            write(defaults);
            return defaults;
        }
        try {
            return objectMapper.readValue(path.toFile(), new TypeReference<List<Template>>() {});
        } catch (IOException e) {
            log.warn("Cannot read {} — using the default templates: {}", filePath, e.getMessage());
            return defaults();
        }
    }

    private void write(List<Template> templates) {
        Path path = Path.of(filePath);
        try {
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(path.toFile(), templates);
        } catch (IOException e) {
            log.error("Cannot save {}: {}", filePath, e.getMessage());
            throw new BusinessException("Cannot save the email templates");
        }
    }

    /** Default templates (seeded on first read). */
    private static List<Template> defaults() {
        return List.of(
                new Template(TEMPLATE_OVERDUE,
                        "Prestiti in ritardo — {{appName}}",
                        "Gentile {{firstName}} {{lastName}},\n\n"
                                + "hai {{loanCount}} prestiti in ritardo:\n\n"
                                + "{{overdueBooks}}\n\n"
                                + "Ti chiediamo di restituirli il prima possibile.\n\n"
                                + "{{appName}} — {{appTagline}}\n"
                                + "{{date}}"),
                new Template(TEMPLATE_GENERIC,
                        "Messaggio da {{appName}}",
                        "Gentile {{firstName}} {{lastName}},\n\n"
                                + "{{appName}} — {{appTagline}}\n"
                                + "{{date}}"));
    }

    /** Record serialized in the JSON file. */
    public record Template(String id, String subject, String body) {}
}
