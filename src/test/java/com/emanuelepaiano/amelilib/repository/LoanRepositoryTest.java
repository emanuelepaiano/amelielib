package com.emanuelepaiano.amelielib.repository;

import com.emanuelepaiano.amelielib.model.Loan;
import com.emanuelepaiano.amelielib.model.LoanStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * T3.3: test di slice (@DataJpaTest) delle query di LoanRepository.
 */
@DataJpaTest
class LoanRepositoryTest {

    @Autowired
    private LoanRepository loanRepository;

    private static final LocalDate TODAY = LocalDate.now();

    private Loan saveLoan(Long bookId, Long memberId, LocalDate dueDate, LoanStatus status) {
        Loan loan = new Loan(bookId, memberId, TODAY, dueDate);
        loan.setStatus(status);
        return loanRepository.save(loan);
    }

    @Test
    void findActiveByBookId_restituisceSoloIlPrestitoPending() {
        saveLoan(1L, 1L, TODAY.plusDays(14), LoanStatus.RETURNED);
        Loan active = saveLoan(1L, 2L, TODAY.plusDays(14), LoanStatus.PENDING);

        assertThat(loanRepository.findActiveByBookId(1L)).contains(active);
    }

    @Test
    void findActiveByBookId_vuotoSeSoloPrestitiRestituiti() {
        saveLoan(1L, 1L, TODAY.plusDays(14), LoanStatus.RETURNED);

        assertThat(loanRepository.findActiveByBookId(1L)).isEmpty();
    }

    @Test
    void findActiveByBookId_vuotoPerLibroSenzaPrestiti() {
        saveLoan(2L, 1L, TODAY.plusDays(14), LoanStatus.PENDING);

        assertThat(loanRepository.findActiveByBookId(1L)).isEmpty();
    }

    @Test
    void findAllByMemberId_filtraPerIscritto() {
        saveLoan(1L, 1L, TODAY.plusDays(14), LoanStatus.PENDING);
        saveLoan(1L, 2L, TODAY.plusDays(14), LoanStatus.PENDING);
        saveLoan(2L, 1L, TODAY.plusDays(14), LoanStatus.PENDING);

        assertThat(loanRepository.findAllByMemberId(1L)).hasSize(2);
        assertThat(loanRepository.findAllByMemberId(2L)).hasSize(1);
    }

    @Test
    void findAllByMemberIdIn_filtraPerInsiemeDiIscritti() {
        saveLoan(1L, 1L, TODAY.plusDays(14), LoanStatus.PENDING);
        saveLoan(1L, 2L, TODAY.plusDays(14), LoanStatus.PENDING);
        saveLoan(1L, 3L, TODAY.plusDays(14), LoanStatus.PENDING);

        assertThat(loanRepository.findAllByMemberIdIn(List.of(1L, 3L))).hasSize(2);
    }

    @Test
    void findAllByStatusAndDueDateBefore_selezionaSoloGliScaduti() {
        Loan overdue = saveLoan(1L, 1L, TODAY.minusDays(1), LoanStatus.PENDING);
        saveLoan(2L, 1L, TODAY.plusDays(14), LoanStatus.PENDING);

        List<Loan> due = loanRepository.findAllByStatusAndDueDateBefore(LoanStatus.PENDING, TODAY);

        assertThat(due).containsExactly(overdue);
    }

    // ---- FE7 (TFE7.4): conteggio copie disponibili ----------------------------

    @Test
    void countByBookIdAndStatusContaSoloIPrestitiAttivi() {
        saveLoan(1L, 1L, TODAY.plusDays(14), LoanStatus.PENDING);
        saveLoan(1L, 2L, TODAY.plusDays(14), LoanStatus.PENDING);
        saveLoan(1L, 3L, TODAY.minusDays(1), LoanStatus.RETURNED);
        saveLoan(2L, 1L, TODAY.plusDays(14), LoanStatus.PENDING);

        assertThat(loanRepository.countByBookIdAndStatus(1L, LoanStatus.PENDING)).isEqualTo(2);
        assertThat(loanRepository.countByBookIdAndStatus(2L, LoanStatus.PENDING)).isEqualTo(1);
        assertThat(loanRepository.countByBookIdAndStatus(99L, LoanStatus.PENDING)).isZero();
    }

    @Test
    void findAllByBookIdInAndStatus_selezionaGliAttiviDiUnInsiemeDiLibri() {
        saveLoan(1L, 1L, TODAY.plusDays(14), LoanStatus.PENDING);
        saveLoan(1L, 2L, TODAY.minusDays(1), LoanStatus.RETURNED);
        saveLoan(2L, 1L, TODAY.plusDays(14), LoanStatus.PENDING);
        saveLoan(3L, 1L, TODAY.plusDays(14), LoanStatus.PENDING);

        List<Loan> active = loanRepository.findAllByBookIdInAndStatus(List.of(1L, 2L), LoanStatus.PENDING);

        assertThat(active).hasSize(2);
        assertThat(active).allMatch(loan -> loan.getStatus() == LoanStatus.PENDING);
    }

    // ---- Fix S58: conteggi per guard di delete (qualunque stato) --------------

    @Test
    void countByBookId_contaPrestitiDiQualsiasiStato() {
        saveLoan(1L, 1L, TODAY.plusDays(14), LoanStatus.PENDING);
        saveLoan(1L, 2L, TODAY.minusDays(1), LoanStatus.RETURNED);
        saveLoan(2L, 1L, TODAY.plusDays(14), LoanStatus.PENDING);

        assertThat(loanRepository.countByBookId(1L)).isEqualTo(2);
        assertThat(loanRepository.countByBookId(2L)).isEqualTo(1);
        assertThat(loanRepository.countByBookId(99L)).isZero();
    }

    @Test
    void countByMemberId_contaPrestitiDiQualsiasiStato() {
        saveLoan(1L, 1L, TODAY.plusDays(14), LoanStatus.PENDING);
        saveLoan(1L, 1L, TODAY.minusDays(1), LoanStatus.RETURNED);
        saveLoan(2L, 2L, TODAY.plusDays(14), LoanStatus.RETURNED);

        assertThat(loanRepository.countByMemberId(1L)).isEqualTo(2);
        assertThat(loanRepository.countByMemberId(2L)).isEqualTo(1);
        assertThat(loanRepository.countByMemberId(99L)).isZero();
    }

    @Test
    void findAllByStatus_ignoraGliAltriStati() {
        saveLoan(1L, 1L, TODAY.plusDays(14), LoanStatus.PENDING);
        saveLoan(2L, 1L, TODAY.minusDays(1), LoanStatus.RETURNED);

        Page<Loan> page = loanRepository.findAllByStatus(LoanStatus.PENDING, PageRequest.of(0, 10));

        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getContent().get(0).getStatus()).isEqualTo(LoanStatus.PENDING);
    }
}
