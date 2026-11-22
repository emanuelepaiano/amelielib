package com.emanuelepaiano.amelielib.repository;

import com.emanuelepaiano.amelielib.model.Member;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * T3.3: test di slice (@DataJpaTest) di MemberRepository — findAllByActive (T1.7).
 */
@DataJpaTest
class MemberRepositoryTest {

    @Autowired
    private MemberRepository memberRepository;

    private Member saveMember(String firstName, String lastName, boolean active) {
        Member member = new Member();
        member.setFirstName(firstName);
        member.setLastName(lastName);
        member.setEmail(firstName.toLowerCase() + "@example.com");
        member.setActive(active);
        return memberRepository.save(member);
    }

    @Test
    void findAllByActive_restituisceSoloGliAttivi() {
        Member active = saveMember("Mario", "Rossi", true);
        saveMember("Luca", "Verdi", false);
        Member active2 = saveMember("Anna", "Neri", true);

        List<Member> result = memberRepository.findAllByActive(true);

        assertThat(result).containsExactlyInAnyOrder(active, active2);
    }

    @Test
    void findAllByActive_conFalse_restituisceSoloGliInattivi() {
        saveMember("Mario", "Rossi", true);
        Member inactive = saveMember("Luca", "Verdi", false);

        assertThat(memberRepository.findAllByActive(false)).containsExactly(inactive);
    }

    @Test
    void findAllByFirstNameContainingIgnoreCase_cercaSottosetInsensibileAlCase() {
        Member match = saveMember("Mario", "Rossi", true);
        saveMember("Luca", "Verdi", false);

        assertThat(memberRepository.findAllByFirstNameContainingIgnoreCase("MA")).containsExactly(match);
    }

    @Test
    void findAllByLastNameContainingIgnoreCase_cercaSottosetInsensibileAlCase() {
        Member match = saveMember("Anna", "Neri", true);
        saveMember("Luca", "Verdi", false);

        assertThat(memberRepository.findAllByLastNameContainingIgnoreCase("neri")).containsExactly(match);
    }
}
