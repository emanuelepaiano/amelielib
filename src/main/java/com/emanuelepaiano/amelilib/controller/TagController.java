package com.emanuelepaiano.amelielib.controller;

import com.emanuelepaiano.amelielib.dto.TagRequest;
import com.emanuelepaiano.amelielib.dto.TagResponse;
import com.emanuelepaiano.amelielib.service.TagService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

// AM15: CRUD dei tag (etichette) applicabili ai libri — disponibile a entrambi i ruoli
@Tag(name = "Tag", description = "CRUD dei tag (etichette) applicabili ai libri")
@RestController
@RequestMapping("/api/tags")
public class TagController {

    private final TagService tagService;

    // T1.3: constructor injection, nessun @Autowired sui campi
    public TagController(TagService tagService) {
        this.tagService = tagService;
    }

    // GET /api/tags?q=&page=&size= - elenco (paginato) di tag, arricchito con bookCount
    @Operation(summary = "Elenco tag (paginato)", description = "Filtro q: sottoset case-insensitive sul nome. Ogni tag è arricchito con bookCount (numero di libri che lo hanno). Parametri di pagina: page (default 0), size (default 10).")
    @GetMapping
    public ResponseEntity<Page<TagResponse>> getAllTags(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(tagService.findAll(q, page, size));
    }

    // GET /api/tags/{id} - singolo tag per ID
    @Operation(summary = "Tag per ID")
    @GetMapping("/{id}")
    public ResponseEntity<TagResponse> getTagById(@PathVariable Long id) {
        return ResponseEntity.ok(tagService.findById(id));
    }

    // POST /api/tags - crea un nuovo tag
    @Operation(summary = "Crea un tag", description = "name è obbligatoria (max 50 caratteri); il nome è normalizzato in minuscolo. 400 se un tag con lo stesso nome (case-insensitive) esiste già.")
    @PostMapping
    public ResponseEntity<TagResponse> createTag(@Valid @RequestBody TagRequest tag) {
        TagResponse saved = tagService.save(tag);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    // PUT /api/tags/{id} - rinomina un tag esistente
    @Operation(summary = "Rinomina un tag", description = "404 se il tag non esiste; 400 se il nuovo nome è già usato da un altro tag (case-insensitive).")
    @PutMapping("/{id}")
    public ResponseEntity<TagResponse> updateTag(@PathVariable Long id,
                                                 @Valid @RequestBody TagRequest tag) {
        return ResponseEntity.ok(tagService.update(id, tag));
    }

    // DELETE /api/tags/{id} - elimina un tag e le sue associazioni
    @Operation(summary = "Elimina un tag", description = "204; rimuove il tag e le sue associazioni (righe di join) dai libri che lo usano. 404 se il tag non esiste.")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteTag(@PathVariable Long id) {
        tagService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
