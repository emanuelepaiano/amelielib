package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.dto.TemplateResponse;
import com.emanuelepaiano.amelielib.exception.BusinessException;
import com.emanuelepaiano.amelielib.exception.ResourceNotFoundException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * NS2 (TNS2.1): unit tests of {@link TemplateService} — seeding on first
 * read, list/get/update, 404 on unknown id, corrupt file → defaults.
 */
class TemplateServiceTest {

    @TempDir
    Path tempDir;

    private Path file;
    private TemplateService service;

    @BeforeEach
    void setUp() {
        file = tempDir.resolve("amelilib-templates.json");
        service = new TemplateService(new ObjectMapper(), file.toString());
    }

    // TNS2.1: file absent → seeded with the two defaults (overdue + generic)
    @Test
    void listFileAssente_seminaIDefault() {
        List<TemplateResponse> templates = service.list();

        assertThat(templates).extracting(TemplateResponse::id)
                .containsExactly(TemplateService.TEMPLATE_OVERDUE, TemplateService.TEMPLATE_GENERIC);
        assertThat(templates.get(0).subject()).contains("{{appName}}");
        assertThat(templates.get(0).body()).contains("{{overdueBooks}}");
        assertThat(Files.isRegularFile(file)).isTrue();
    }

    // TNS2.1: get by id returns the template
    @Test
    void getConIdNoto_restituisceIlTemplate() {
        TemplateService.Template template = service.get(TemplateService.TEMPLATE_GENERIC);

        assertThat(template.id()).isEqualTo("generic");
        assertThat(template.subject()).isNotBlank();
        assertThat(template.body()).isNotBlank();
    }

    // TNS2.1: unknown id → ResourceNotFoundException (404)
    @Test
    void getConIdSconosciuto_lanciaResourceNotFound() {
        assertThatThrownBy(() -> service.get("unknown"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("unknown");
    }

    // TNS2.1: update changes subject and body and persists them
    @Test
    void updateModificaESalva() {
        service.update(TemplateService.TEMPLATE_OVERDUE, "Nuovo oggetto", "Nuovo corpo {{firstName}}");

        TemplateService.Template updated = service.get(TemplateService.TEMPLATE_OVERDUE);
        assertThat(updated.id()).isEqualTo(TemplateService.TEMPLATE_OVERDUE);
        assertThat(updated.subject()).isEqualTo("Nuovo oggetto");
        assertThat(updated.body()).isEqualTo("Nuovo corpo {{firstName}}");

        // persisted: a fresh service instance reads the same values from the file
        TemplateService fresh = new TemplateService(new ObjectMapper(), file.toString());
        assertThat(fresh.get(TemplateService.TEMPLATE_OVERDUE).subject()).isEqualTo("Nuovo oggetto");
        assertThat(fresh.get(TemplateService.TEMPLATE_GENERIC).subject()).isNotEqualTo("Nuovo oggetto");
    }

    // TNS2.1: update with an unknown id → ResourceNotFoundException (404)
    @Test
    void updateConIdSconosciuto_lanciaResourceNotFound() {
        assertThatThrownBy(() -> service.update("unknown", "s", "b"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("unknown");
    }

    // TNS2.1: corrupt file → defaults (no crash)
    @Test
    void fileCorrotto_usaIDefault() throws IOException {
        Files.writeString(file, "{not valid json");

        List<TemplateResponse> templates = service.list();

        assertThat(templates).extracting(TemplateResponse::id)
                .containsExactly(TemplateService.TEMPLATE_OVERDUE, TemplateService.TEMPLATE_GENERIC);
    }

    // TNS2.1: write failure → BusinessException (400)
    @Test
    void writeImpossibile_lanciaBusinessException() throws IOException {
        // a regular file where the parent directory must be makes the write fail
        Path fileAsDir = tempDir.resolve("file-as-dir");
        Files.writeString(fileAsDir, "x");
        TemplateService broken = new TemplateService(new ObjectMapper(), fileAsDir.resolve("x").toString());

        assertThatThrownBy(() -> broken.list())
                .isInstanceOf(BusinessException.class);
    }
}
