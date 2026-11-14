package com.example.library.repository;

import com.example.library.model.Loan;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface LoanRepository extends JpaRepository<Loan, Long> {
    // Prestito attivo (PENDING) sul libro indicato, se esiste
    @Query("SELECT l FROM Loan l WHERE l.bookId = :bookId " +
           "AND l.status = com.example.library.model.LoanStatus.PENDING")
    Optional<Loan> findActiveByBookId(Long bookId);

    @Query("SELECT l FROM Loan l WHERE l.memberName LIKE CONCAT('%', :name, '%')")
    List<Loan> findByMemberNameContaining(String name);
}
