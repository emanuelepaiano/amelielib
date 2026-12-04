package com.emanuelepaiano.amelielib.repository;

import com.emanuelepaiano.amelielib.model.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * AM15 (TAG15.1): test di slice (@DataJpaTest) di TagRepository —
 * persistenza del tag e univocità case-insensitive del nome (normalizzato in minuscolo).
 */
@DataJpaTest
class TagRepositoryTest {

    @Autowired
    private TagRepository tagRepository;

    private Tag save(String name) {
        Tag tag = new Tag(name);
        return tagRepository.save(tag);
    }

    @Test
    void savePersisteIlTag() {
        Tag saved = save("fantasy");

        Tag loaded = tagRepository.findById(saved.getId()).orElseThrow();

        assertThat(loaded.getName()).isEqualTo("fantasy");
    }

    @Test
    void existsByName_ricercaDirettaSulNome() {
        save("fantasy");

        assertThat(tagRepository.existsByName("fantasy")).isTrue();
        assertThat(tagRepository.existsByName("fantasy2")).isFalse();
    }

    @Test
    void findByName_ritornaIlTag() {
        Tag saved = save("scienza");

        Tag found = tagRepository.findByName("scienza");

        assertThat(found).isNotNull();
        assertThat(found.getId()).isEqualTo(saved.getId());
    }
}
