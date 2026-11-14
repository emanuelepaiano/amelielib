package com.example.library.service;

import com.example.library.dto.MemberRequest;
import com.example.library.dto.MemberResponse;
import com.example.library.exception.ResourceNotFoundException;
import com.example.library.model.Member;
import com.example.library.repository.MemberRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
public class MemberService {

    private final MemberRepository memberRepository;

    // T1.3: constructor injection, nessun @Autowired sui campi
    public MemberService(MemberRepository memberRepository) {
        this.memberRepository = memberRepository;
    }

    public List<MemberResponse> findAll() {
        return memberRepository.findAll().stream().map(this::toResponse).toList();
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
        // Default (B-22): senza valori espliciti l'iscritto nasce attivo e registrato oggi
        member.setRegistrationDate(request.registrationDate() != null
                ? request.registrationDate() : LocalDate.now());
        member.setActive(request.active() != null ? request.active() : true);
        return toResponse(memberRepository.save(member));
    }

    @Transactional
    public MemberResponse update(Long id, String firstName, String lastName,
                                 String email, String phone) {
        Member member = memberRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Iscritto non trovato con ID " + id));
        member.setFirstName(firstName);
        member.setLastName(lastName);
        member.setEmail(email);
        member.setPhone(phone);
        return toResponse(memberRepository.save(member));
    }

    @Transactional
    public void delete(Long id) {
        if (!memberRepository.existsById(id)) {
            throw new ResourceNotFoundException("Iscritto non trovato con ID " + id);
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
                                  member.getRegistrationDate(), member.isActive());
    }
}
