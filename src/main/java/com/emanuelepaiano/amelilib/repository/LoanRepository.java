package com.emanuelepaiano.amelielib.repository;

import com.emanuelepaiano.amelielib.model.Loan;
import com.emanuelepaiano.amelielib.model.LoanStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface LoanRepository extends JpaRepository<Loan, Long>, JpaSpecificationExecutor<Loan> {
    // Prestito attivo (PENDING) sul libro indicato, se esiste
    @Query("SELECT l FROM Loan l WHERE l.bookId = :bookId " +
           "AND l.status = com.emanuelepaiano.amelielib.model.LoanStatus.PENDING")
    Optional<Loan> findActiveByBookId(Long bookId);

    // T2.1: prestiti di un iscritto (per il nuovo endpoint GET /api/members/{id}/loans)
    List<Loan> findAllByMemberId(Long memberId);

    // T2.1: prestiti di un insieme di iscritti (usato dall'alias deprecato per nome)
    List<Loan> findAllByMemberIdIn(Collection<Long> memberIds);

    // T2.4: prestiti in ritardo (PENDING con scadenza passata)
    List<Loan> findAllByStatusAndDueDateBefore(LoanStatus status, LocalDate dueDate);

    // FE7: prestiti attivi (PENDING) su un insieme di libri — conteggio copie disponibili in batch
    List<Loan> findAllByBookIdInAndStatus(Collection<Long> bookIds, LoanStatus status);

    // FE7: numero di prestiti attivi (PENDING) sul libro
    long countByBookIdAndStatus(Long bookId, LoanStatus status);

    // Fix S58: numero di prestiti (qualunque stato) sul libro — guard di delete
    long countByBookId(Long bookId);

    // Fix S58: numero di prestiti (qualunque stato) sull'iscritto — guard di delete
    long countByMemberId(Long memberId);

    // T2.6: pagina di prestiti filtrata per stato
    Page<Loan> findAllByStatus(LoanStatus status, Pageable pageable);
}
