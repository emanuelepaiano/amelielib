package com.example.library.service;

import com.example.library.model.Loan;
import com.example.library.repository.LoanRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Service
public class LoanService {

    @Autowired
    private LoanRepository loanRepository;

    public List<Loan> findAll() {
        return loanRepository.findAll();
    }

    public Loan findById(Long id) {
        return loanRepository.findById(id).orElse(null);
    }

    public Loan save(Loan loan) {
        // Validate: check if book is already on loan
        Optional<Loan> existing = loanRepository.findActiveByBookId(loan.getBookId());
        if (existing.isPresent()) {
            throw new IllegalArgumentException(
                "Il libro con ID " + loan.getBookId() + " è già in prestito.");
        }
        return loanRepository.save(loan);
    }

    public Loan returnLoan(Long id) {
        Loan loan = loanRepository.findById(id).orElse(null);
        if (loan == null) {
            return null;
        }
        if (!"PENDING".equals(loan.getStatus())) {
            throw new IllegalArgumentException("Il prestito non è in attesa di essere restituito.");
        }
        loan.setReturnDate(LocalDate.now());
        loan.setStatus("RETURNED");
        return loanRepository.save(loan);
    }

    public List<Loan> findByMember(String memberName) {
        return loanRepository.findByMemberNameContaining(memberName);
    }
}
