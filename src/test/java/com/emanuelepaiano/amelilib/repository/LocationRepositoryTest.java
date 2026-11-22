package com.emanuelepaiano.amelielib.repository;

import com.emanuelepaiano.amelielib.model.Location;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * AM7 (TAM7.3): test di slice (@DataJpaTest) di LocationRepository —
 * persistenza della posizione e display composto "corridio · nome".
 */
@DataJpaTest
class LocationRepositoryTest {

    @Autowired
    private LocationRepository locationRepository;

    private Location save(String name, String corridor) {
        Location location = new Location();
        location.setName(name);
        location.setCorridor(corridor);
        return locationRepository.save(location);
    }

    @Test
    void savePersisteLaPosizione() {
        Location saved = save("Scaffale 3", "Corridoio A");

        Location loaded = locationRepository.findById(saved.getId()).orElseThrow();

        assertThat(loaded.getName()).isEqualTo("Scaffale 3");
        assertThat(loaded.getCorridor()).isEqualTo("Corridoio A");
    }

    @Test
    void displayComposto_includeCorridioENome() {
        Location saved = save("Scaffale 3", "Corridoio A");

        assertThat(saved.displayName()).isEqualTo("Corridoio A · Scaffale 3");
    }

    @Test
    void displaySenzaCorridio_èSoloIlNome() {
        Location saved = save("Area generale", null);

        assertThat(saved.displayName()).isEqualTo("Area generale");
    }
}
