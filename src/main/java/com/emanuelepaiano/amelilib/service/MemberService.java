package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.dto.MemberRequest;
import com.emanuelepaiano.amelielib.dto.MemberResponse;
import com.emanuelepaiano.amelielib.exception.BusinessException;
import com.emanuelepaiano.amelielib.exception.ResourceNotFoundException;
import com.emanuelepaiano.amelielib.model.Member;
import com.emanuelepaiano.amelielib.repository.LoanRepository;
import com.emanuelepaiano.amelielib.repository.MemberRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
public class MemberService {

    private final MemberRepository memberRepository;
    private final LoanRepository loanRepository;

    // T1.3: constructor injection, nessun @Autowired sui campi
    public MemberService(MemberRepository memberRepository, LoanRepository loanRepository) {
        this.memberRepository = memberRepository;
        this.loanRepository = loanRepository;
    }

    // FE6 (TFE6.1): campi ordinabili lato API (whitelist; campo non ordinabile → 400)
    private static final Set<String> SORTABLE = Set.of("firstName", "lastName", "registrationDate", "active");

    // T2.6: ricerca con filtri (firstName/lastName contiene, active) e paginazione; FE6: ordine via `sort`
    public Page<MemberResponse> findAll(String firstName, String lastName, Boolean active,
                                        int page, int size, String sort) {
        Specification<Member> spec = buildSpecification(firstName, lastName, active);
        Page<Member> members = memberRepository.findAll(spec,
                PageRequest.of(page, size, SortSpec.parse(sort, SORTABLE)));
        return members.map(this::toResponse);
    }

    private Specification<Member> buildSpecification(String firstName, String lastName, Boolean active) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (firstName != null && !firstName.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("firstName")),
                        "%" + firstName.trim().toLowerCase() + "%"));
            }
            if (lastName != null && !lastName.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("lastName")),
                        "%" + lastName.trim().toLowerCase() + "%"));
            }
            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            return predicates.isEmpty() ? cb.conjunction()
                    : cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    public MemberResponse findById(Long id) {
        return memberRepository.findById(id).map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Iscritto non trovato con ID " + id));
    }

    // T1.8: transazione sui metodi writer
    @Transactional
    public MemberResponse save(MemberRequest request) {
        Member member = new Member();
        member.setFirstName(request.firstName());
        member.setLastName(request.lastName());
        member.setEmail(request.email());
        member.setPhone(request.phone());
        // S48: indirizzo di domicilio opzionale
        member.setStreet(request.street());
        member.setZipCode(request.zipCode());
        member.setCity(request.city());
        member.setProvince(request.province());
        // Default (B-22): senza valori espliciti l'iscritto nasce attivo e registrato oggi
        member.setRegistrationDate(request.registrationDate() != null
                ? request.registrationDate() : LocalDate.now());
        member.setActive(request.active() != null ? request.active() : true);
        return toResponse(memberRepository.save(member));
    }

    // S48: l'aggiornamento accetta l'intero DTO — indirizzo opzionale e
    // flag `active` modificabile (assente → mantiene il valore corrente)
    @Transactional
    public MemberResponse update(Long id, MemberRequest request) {
        Member member = memberRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Iscritto non trovato con ID " + id));
        member.setFirstName(request.firstName());
        member.setLastName(request.lastName());
        member.setEmail(request.email());
        member.setPhone(request.phone());
        member.setStreet(request.street());
        member.setZipCode(request.zipCode());
        member.setCity(request.city());
        member.setProvince(request.province());
        if (request.active() != null) {
            member.setActive(request.active());
        }
        return toResponse(memberRepository.save(member));
    }

    // T2.5: un iscritto con prestiti attivi (PENDING) non può essere eliminato;
    // Fix S58: blocco esteso a TUTTI i prestiti (anche RETURNED) — altrimenti la
    // deletion lascia prestiti orfani (memberId assente) che rompono l'import
    // dei backup (AM5).
    @Transactional
    public void delete(Long id) {
        if (!memberRepository.existsById(id)) {
            throw new ResourceNotFoundException("Iscritto non trovato con ID " + id);
        }
        if (loanRepository.countByMemberId(id) > 0) {
            throw new BusinessException(
                    "Impossibile eliminare l'iscritto con ID " + id + ": ha prestiti associati.");
        }
        memberRepository.deleteById(id);
    }

    // T1.7 (B-13): la selezione avviene nel database, non in memoria
    public List<MemberResponse> findActive() {
        return memberRepository.findAllByActive(true).stream()
                .map(this::toResponse)
                .toList();
    }

    private MemberResponse toResponse(Member member) {
        return new MemberResponse(member.getId(), member.getFirstName(), member.getLastName(),
                                  member.getEmail(), member.getPhone(),
                                  member.getStreet(), member.getZipCode(),
                                  member.getCity(), member.getProvince(),
                                  member.getRegistrationDate(), member.isActive());
    }
}
