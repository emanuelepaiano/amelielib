package com.emanuelepaiano.amelielib.controller;

import com.emanuelepaiano.amelielib.dto.LocationRequest;
import com.emanuelepaiano.amelielib.dto.LocationResponse;
import com.emanuelepaiano.amelielib.service.LocationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

// AM7: CRUD delle posizioni dei libri (scaffali/corridoi) — disponibile a entrambi i ruoli
@Tag(name = "Posizioni", description = "CRUD delle posizioni dei libri (scaffali/corridoi)")
@RestController
@RequestMapping("/api/locations")
public class LocationController {

    private final LocationService locationService;

    // T1.3: constructor injection, nessun @Autowired sui campi
    public LocationController(LocationService locationService) {
        this.locationService = locationService;
    }

    // GET /api/locations?q=&page=&size= - elenco (paginato) di posizioni
    @Operation(summary = "Elenco posizioni (paginato)", description = "Filtro q: sottoset case-insensitive su nome o corridio. Parametri di pagina: page (default 0), size (default 10).")
    @GetMapping
    public ResponseEntity<Page<LocationResponse>> getAllLocations(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(locationService.findAll(q, page, size));
    }

    // GET /api/locations/{id} - singola posizione per ID
    @Operation(summary = "Posizione per ID")
    @GetMapping("/{id}")
    public ResponseEntity<LocationResponse> getLocationById(@PathVariable Long id) {
        return ResponseEntity.ok(locationService.findById(id));
    }

    // POST /api/locations - crea una nuova posizione
    @Operation(summary = "Crea una posizione", description = "name è obbligatoria (es. \"Scaffale 3\"); corridor opzionale (es. \"Corridoio A\").")
    @PostMapping
    public ResponseEntity<LocationResponse> createLocation(@Valid @RequestBody LocationRequest location) {
        LocationResponse saved = locationService.save(location);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    // PUT /api/locations/{id} - aggiorna una posizione esistente
    @Operation(summary = "Aggiorna una posizione")
    @PutMapping("/{id}")
    public ResponseEntity<LocationResponse> updateLocation(@PathVariable Long id,
                                                           @Valid @RequestBody LocationRequest location) {
        return ResponseEntity.ok(locationService.update(id, location));
    }

    // DELETE /api/locations/{id} - elimina una posizione (400 se ci sono libri posizionati)
    @Operation(summary = "Elimina una posizione", description = "400 se ci sono libri posizionati sulla posizione.")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteLocation(@PathVariable Long id) {
        locationService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
