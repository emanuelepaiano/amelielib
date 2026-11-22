package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.dto.LocationRequest;
import com.emanuelepaiano.amelielib.dto.LocationResponse;
import com.emanuelepaiano.amelielib.exception.BusinessException;
import com.emanuelepaiano.amelielib.exception.ResourceNotFoundException;
import com.emanuelepaiano.amelielib.model.Location;
import com.emanuelepaiano.amelielib.repository.BookRepository;
import com.emanuelepaiano.amelielib.repository.LocationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AM7 (TAM7.3): unit test (Mockito) di LocationService — guard di delete
 * (400 se ci sono libri posizionati), mappatura DTO e display composto.
 */
@ExtendWith(MockitoExtension.class)
class LocationServiceTest {

    @Mock
    private LocationRepository locationRepository;
    @Mock
    private BookRepository bookRepository;

    @InjectMocks
    private LocationService locationService;

    @Test
    void delete_conLibriPosizionati_lanciaBusiness() {
        when(locationRepository.existsById(1L)).thenReturn(true);
        when(bookRepository.countByLocationId(1L)).thenReturn(2L);

        assertThatThrownBy(() -> locationService.delete(1L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("ci sono libri posizionati");
    }

    @Test
    void delete_inesistente_lanciaResourceNotFound() {
        when(locationRepository.existsById(99L)).thenReturn(false);

        assertThatThrownBy(() -> locationService.delete(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Posizione non trovata");
    }

    @Test
    void delete_senzaLibriPosizionati_eliminaLaPosizione() {
        when(locationRepository.existsById(1L)).thenReturn(true);
        when(bookRepository.countByLocationId(1L)).thenReturn(0L);

        locationService.delete(1L);

        verify(locationRepository).deleteById(1L);
    }

    @Test
    void save_mappaIcampiEIlDisplayComposto() {
        when(locationRepository.save(any(Location.class))).thenAnswer(inv -> {
            Location location = inv.getArgument(0);
            location.setId(4L);
            return location;
        });

        LocationResponse response = locationService.save(new LocationRequest(" Scaffale 3 ", " Corridoio A "));

        assertThat(response.id()).isEqualTo(4L);
        assertThat(response.name()).isEqualTo("Scaffale 3");
        assertThat(response.corridor()).isEqualTo("Corridoio A");
        assertThat(response.display()).isEqualTo("Corridoio A · Scaffale 3");
    }

    @Test
    void save_senzaCorridio_ilDisplayÈSoloIlNome() {
        when(locationRepository.save(any(Location.class))).thenAnswer(inv -> {
            Location location = inv.getArgument(0);
            location.setId(5L);
            return location;
        });

        LocationResponse response = locationService.save(new LocationRequest("Area generale", null));

        assertThat(response.display()).isEqualTo("Area generale");
    }

    @Test
    void update_inesistente_lanciaResourceNotFound() {
        when(locationRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> locationService.update(99L, new LocationRequest("X", null)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Posizione non trovata");
    }

    @Test
    void update_mappaIcampi() {
        Location location = new Location();
        location.setId(1L);
        location.setName("Vecchio");
        when(locationRepository.findById(1L)).thenReturn(Optional.of(location));
        when(locationRepository.save(location)).thenReturn(location);

        LocationResponse response = locationService.update(1L, new LocationRequest("Nuovo", "Corridoio B"));

        assertThat(location.getName()).isEqualTo("Nuovo");
        assertThat(location.getCorridor()).isEqualTo("Corridoio B");
        assertThat(response.display()).isEqualTo("Corridoio B · Nuovo");
    }
}
