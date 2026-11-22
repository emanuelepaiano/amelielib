package com.emanuelepaiano.amelielib.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * FE9 (TFE9.3): unit test di PasswordHasher — salt, hash deterministico,
 * verifica password (positiva/negativa) e hash malformato.
 */
class PasswordHasherTest {

    @Test
    void randomSalt_generaHexDa32CaratteriUnivoco() {
        String salt = PasswordHasher.randomSalt();
        assertThat(salt).hasSize(32).matches("[0-9a-f]{32}");
        assertThat(PasswordHasher.randomSalt()).isNotEqualTo(salt);
    }

    @Test
    void hash_eDeterministico_perStessaPasswordESalt() {
        String salt = PasswordHasher.randomSalt();
        assertThat(PasswordHasher.hash("segreta", salt))
                .isEqualTo(PasswordHasher.hash("segreta", salt));
        assertThat(PasswordHasher.hash("segreta", PasswordHasher.randomSalt()))
                .isNotEqualTo(PasswordHasher.hash("segreta", salt));
    }

    @Test
    void matches_distinguePasswordCorrettaEDiversa() {
        String salt = PasswordHasher.randomSalt();
        String hash = PasswordHasher.hash("segreta", salt);
        assertThat(PasswordHasher.matches("segreta", salt, hash)).isTrue();
        assertThat(PasswordHasher.matches("altradiversa", salt, hash)).isFalse();
    }

    @Test
    void matches_conHashMalformato_restituisceFalse() {
        String salt = PasswordHasher.randomSalt();
        assertThat(PasswordHasher.matches("segreta", salt, "non-uno-hex")).isFalse();
        assertThat(PasswordHasher.matches("segreta", salt, "abc")).isFalse();
        assertThat(PasswordHasher.matches("segreta", salt, null)).isFalse();
    }
}
