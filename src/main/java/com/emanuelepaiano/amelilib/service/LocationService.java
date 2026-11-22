package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.dto.LocationRequest;
import com.emanuelepaiano.amelielib.dto.LocationResponse;
import com.emanuelepaiano.amelielib.exception.BusinessException;
import com.emanuelepaiano.amelielib.exception.ResourceNotFoundException;
import com.emanuelepaiano.amelielib.model.Location;
import com.emanuelepaiano.amelielib.repository.BookRepository;
import com.emanuelepaiano.amelielib.repository.LocationRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * AM7: gestione delle posizioni dei libri (scaffali/corridoi).
 * Delete guard (stesso pattern di libri/iscritti): 400 se ci sono libri posizionati.
 */
@Service
public class LocationService {

    private final LocationRepository locationRepository;
    private final BookRepository bookRepository;

    // T1.3: constructor injection, nessun @Autowired sui campi
    public LocationService(LocationRepository locationRepository, BookRepository bookRepository) {
        this.locationRepository = locationRepository;
        this.bookRepository = bookRepository;
    }

    // AM7: elenco paginato con filtro `q` (sottoset case-insensitive su nome o corridio)
    public Page<LocationResponse> findAll(String q, int page, int size) {
        Page<Location> locations = locationRepository.findAll(buildSpecification(q), PageRequest.of(page, size));
        return locations.map(this::toResponse);
    }

    private Specification<Location> buildSpecification(String q) {
        return (root, query, cb) -> {
            if (q == null || q.isBlank()) {
                return cb.conjunction();
            }
            String pattern = "%" + q.trim().toLowerCase() + "%";
            return cb.or(
                    cb.like(cb.lower(root.get("name")), pattern),
                    cb.like(cb.lower(root.get("corridor")), pattern));
        };
    }

    public LocationResponse findById(Long id) {
        return locationRepository.findById(id).map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Posizione non trovata con ID " + id));
    }

    // T1.8: transazione sui metodi writer
    @Transactional
    public LocationResponse save(LocationRequest request) {
        Location location = new Location();
        location.setName(request.name().trim());
        location.setCorridor(normalizeCorridor(request.corridor()));
        return toResponse(locationRepository.save(location));
    }

    @Transactional
    public LocationResponse update(Long id, LocationRequest request) {
        Location location = locationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Posizione non trovata con ID " + id));
        location.setName(request.name().trim());
        location.setCorridor(normalizeCorridor(request.corridor()));
        return toResponse(locationRepository.save(location));
    }

    // Guard: una posizione con libri posizionati non può essere eliminata
    @Transactional
    public void delete(Long id) {
        if (!locationRepository.existsById(id)) {
            throw new ResourceNotFoundException("Posizione non trovata con ID " + id);
        }
        if (bookRepository.countByLocationId(id) > 0) {
            throw new BusinessException(
                    "Impossibile eliminare la posizione con ID " + id + ": ci sono libri posizionati.");
        }
        locationRepository.deleteById(id);
    }

    private String normalizeCorridor(String corridor) {
        return corridor != null && !corridor.isBlank() ? corridor.trim() : null;
    }

    private LocationResponse toResponse(Location location) {
        return new LocationResponse(location.getId(), location.getName(), location.getCorridor(),
                location.displayName());
    }
}
