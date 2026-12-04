package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.dto.TagRequest;
import com.emanuelepaiano.amelielib.dto.TagResponse;
import com.emanuelepaiano.amelielib.exception.BusinessException;
import com.emanuelepaiano.amelielib.exception.ResourceNotFoundException;
import com.emanuelepaiano.amelielib.model.Book;
import com.emanuelepaiano.amelielib.model.Tag;
import com.emanuelepaiano.amelielib.repository.BookRepository;
import com.emanuelepaiano.amelielib.repository.TagRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * AM15: gestione dei tag (etichette) applicabili ai libri.
 * Il nome è normalizzato in minuscolo e unico (case-insensitive):
 * create/update → 400 se il nome è già usato; delete → 204 e rimuove
 * le associazioni (righe di join) dai libri che usano il tag.
 */
@Service
public class TagService {

    private final TagRepository tagRepository;
    private final BookRepository bookRepository;

    // T1.3: constructor injection, nessun @Autowired sui campi
    public TagService(TagRepository tagRepository, BookRepository bookRepository) {
        this.tagRepository = tagRepository;
        this.bookRepository = bookRepository;
    }

    // AM15: elenco paginato con filtro `q` (sottoset case-insensitive sul nome),
    // arricchito con `bookCount` (numero di libri che hanno il tag)
    public Page<TagResponse> findAll(String q, int page, int size) {
        Page<Tag> tags = tagRepository.findAll(buildSpecification(q), PageRequest.of(page, size));
        Map<Long, Long> counts = bookCounts(
                tags.getContent().stream().map(Tag::getId).toList());
        return tags.map(tag -> new TagResponse(tag.getId(), tag.getName(),
                counts.getOrDefault(tag.getId(), 0L)));
    }

    private Specification<Tag> buildSpecification(String q) {
        return (root, query, cb) -> {
            if (q == null || q.isBlank()) {
                return cb.conjunction();
            }
            String pattern = "%" + q.trim().toLowerCase() + "%";
            return cb.like(cb.lower(root.get("name")), pattern);
        };
    }

    // AM15: conteggio libri per tag (una sola query batch per la pagina)
    private Map<Long, Long> bookCounts(List<Long> tagIds) {
        if (tagIds.isEmpty()) {
            return Map.of();
        }
        return bookRepository.countBooksByTagIds(tagIds).stream()
                .collect(Collectors.toMap(row -> (Long) row[0], row -> (Long) row[1]));
    }

    public TagResponse findById(Long id) {
        Tag tag = tagRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Tag non trovato con ID " + id));
        return toResponse(tag);
    }

    // T1.8: transazione sui metodi writer
    @Transactional
    public TagResponse save(TagRequest request) {
        String name = normalizeName(request.name());
        if (tagRepository.existsByName(name)) {
            throw new BusinessException("Il tag \"" + name + "\" esiste già.");
        }
        Tag tag = new Tag(name);
        return toResponse(tagRepository.save(tag));
    }

    @Transactional
    public TagResponse update(Long id, TagRequest request) {
        Tag tag = tagRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Tag non trovato con ID " + id));
        String name = normalizeName(request.name());
        if (!name.equals(tag.getName()) && tagRepository.existsByName(name)) {
            throw new BusinessException("Il tag \"" + name + "\" esiste già.");
        }
        tag.setName(name);
        return toResponse(tagRepository.save(tag));
    }

    // AM15: elimina il tag e le sue associazioni (righe di join) dai libri che lo usano
    @Transactional
    public void delete(Long id) {
        Tag tag = tagRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Tag non trovato con ID " + id));
        for (Book book : bookRepository.findByTagsId(id)) {
            book.getTags().removeIf(t -> t.getId() != null && t.getId().equals(id));
        }
        tagRepository.delete(tag);
    }

    // AM15: normalizza il nome in minuscolo (univocità case-insensitive)
    private String normalizeName(String name) {
        return name.trim().toLowerCase();
    }

    private TagResponse toResponse(Tag tag) {
        return new TagResponse(tag.getId(), tag.getName(),
                bookRepository.countByTagsId(tag.getId()));
    }
}
