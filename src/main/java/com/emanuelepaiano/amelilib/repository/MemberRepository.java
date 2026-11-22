package com.emanuelepaiano.amelielib.repository;

import com.emanuelepaiano.amelielib.model.Member;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MemberRepository extends JpaRepository<Member, Long>, JpaSpecificationExecutor<Member> {
    // T1.7: la selezione degli iscritti attivi avviene a livello di query (B-13)
    List<Member> findAllByActive(boolean active);

    // Ricerca per nome (sottoset, case-insensitive) — usata dal filtro q di /api/loans
    List<Member> findAllByFirstNameContainingIgnoreCase(String firstName);

    // Ricerca per cognome (sottoset, case-insensitive) — usata dal filtro q di /api/loans
    List<Member> findAllByLastNameContainingIgnoreCase(String lastName);
}
