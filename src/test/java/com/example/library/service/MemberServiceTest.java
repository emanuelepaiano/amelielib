package com.example.library.service;

import com.example.library.dto.MemberRequest;
import com.example.library.dto.MemberResponse;
import com.example.library.exception.BusinessException;
import com.example.library.exception.ResourceNotFoundException;
import com.example.library.model.Loan;
import com.example.library.model.LoanStatus;
import com.example.library.model.Member;
import com.example.library.repository.LoanRepository;
import com.example.library.repository.MemberRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T3.2: unit test (Mockito) di MemberService — default al save (B-22),
 * guard di delete con prestiti attivi (T2.5), findActive nel repository (T1.7).
 */
@ExtendWith(MockitoExtension.class)
class MemberServiceTest {

    @Mock
    private MemberRepository memberRepository;
    @Mock
    private LoanRepository loanRepository;

    @InjectMocks
    private MemberService memberService;

    private Member member(Long id, boolean active) {
        Member member = new Member();
        member.setId(id);
        member.setFirstName("Mario");
        member.setLastName("Rossi");
        member.setEmail("mario@example.com");
        member.setActive(active);
        return member;
    }

    private Loan loan(Long id, Long memberId, LoanStatus status) {
        Loan loan = new Loan(1L, memberId, LocalDate.now(), LocalDate.now().plusDays(14));
        loan.setId(id);
        loan.setStatus(status);
        return loan;
    }

    @Test
    void save_senzaOpzioni_applicaDefaultAttivoERegistroOggi() {
        when(memberRepository.save(any(Member.class))).thenAnswer(inv -> inv.getArgument(0));

        MemberResponse response = memberService.save(
                new MemberRequest("Mario", "Rossi", "mario@example.com", null,
                        null, null, null, null, null, null));

        assertThat(response.active()).isTrue();
        assertThat(response.registrationDate()).isEqualTo(LocalDate.now());
    }

    @Test
    void save_conOpzioniEsplicite_leRispetta() {
        when(memberRepository.save(any(Member.class))).thenAnswer(inv -> inv.getArgument(0));

        MemberResponse response = memberService.save(
                new MemberRequest("Luca", "Verdi", "luca@example.com", "333",
                        null, null, null, null, LocalDate.of(2020, 1, 1), false));

        assertThat(response.active()).isFalse();
        assertThat(response.registrationDate()).isEqualTo(LocalDate.of(2020, 1, 1));
    }

    // S48: indirizzo di domicilio opzionale al save
    @Test
    void save_conIndirizzo_salvaIcampi() {
        when(memberRepository.save(any(Member.class))).thenAnswer(inv -> inv.getArgument(0));

        MemberResponse response = memberService.save(
                new MemberRequest("Mario", "Rossi", "mario@example.com", "333",
                        "Via Roma 1", "00100", "Roma", "RM", null, null));

        assertThat(response.street()).isEqualTo("Via Roma 1");
        assertThat(response.zipCode()).isEqualTo("00100");
        assertThat(response.city()).isEqualTo("Roma");
        assertThat(response.province()).isEqualTo("RM");
    }

    @Test
    void delete_conPrestitiPending_lanciaBusiness() {
        when(memberRepository.existsById(1L)).thenReturn(true);
        when(loanRepository.findAllByMemberId(1L)).thenReturn(List.of(loan(1L, 1L, LoanStatus.PENDING)));

        assertThatThrownBy(() -> memberService.delete(1L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("prestiti in corso");
    }

    @Test
    void delete_conSoloPrestitiRestituiti_permiteEliminazione() {
        when(memberRepository.existsById(1L)).thenReturn(true);
        when(loanRepository.findAllByMemberId(1L)).thenReturn(List.of(loan(1L, 1L, LoanStatus.RETURNED)));

        memberService.delete(1L);

        verify(memberRepository).deleteById(1L);
    }

    @Test
    void delete_inesistente_lanciaResourceNotFound() {
        when(memberRepository.existsById(99L)).thenReturn(false);
        assertThatThrownBy(() -> memberService.delete(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void findActive_delegaAlRepository() {
        when(memberRepository.findAllByActive(true)).thenReturn(List.of(member(1L, true)));

        List<MemberResponse> result = memberService.findActive();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).active()).isTrue();
    }

    @Test
    void findById_inesistente_lanciaResourceNotFound() {
        when(memberRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> memberService.findById(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void update_aggiornaCampi() {
        Member member = member(1L, true);
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));
        when(memberRepository.save(member)).thenReturn(member);

        MemberResponse response = memberService.update(1L,
                new MemberRequest("Anna", "Neri", "anna@example.com", "444",
                        null, null, null, null, null, null));

        assertThat(response.firstName()).isEqualTo("Anna");
        assertThat(response.lastName()).isEqualTo("Neri");
        assertThat(response.email()).isEqualTo("anna@example.com");
        assertThat(response.phone()).isEqualTo("444");
    }

    // S48: l'update accetta l'indirizzo e il flag `active`
    @Test
    void update_conIndirizzoEActiveFalsa_disattivaLiscrittoESalvaIndirizzo() {
        Member member = member(1L, true);
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));
        when(memberRepository.save(member)).thenReturn(member);

        MemberResponse response = memberService.update(1L,
                new MemberRequest("Anna", "Neri", "anna@example.com", "444",
                        "Via Roma 1", "00100", "Roma", "RM", null, false));

        assertThat(response.active()).isFalse();
        assertThat(response.street()).isEqualTo("Via Roma 1");
        assertThat(response.city()).isEqualTo("Roma");
        assertThat(response.province()).isEqualTo("RM");
    }

    @Test
    void update_senzaActive_mantieneStatoCorrente() {
        Member member = member(1L, false);
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));
        when(memberRepository.save(member)).thenReturn(member);

        MemberResponse response = memberService.update(1L,
                new MemberRequest("Anna", "Neri", "anna@example.com", "444",
                        null, null, null, null, null, null));

        // `active` assente nel body → non viene modificato
        assertThat(response.active()).isFalse();
    }
}
