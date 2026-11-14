package com.example.library.service;

import com.example.library.dto.LoanRequest;
import com.example.library.dto.LoanResponse;
import com.example.library.exception.BusinessException;
import com.example.library.exception.ResourceNotFoundException;
import com.example.library.model.Loan;
import com.example.library.model.LoanStatus;
import com.example.library.repository.LoanRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Service
public class LoanService {

    private final LoanRepository loanRepository;

    // T1.3: constructor injection, nessun @Autowired sui campi
    public LoanService(LoanRepository loanRepository) {
        this.loanRepository = loanRepository;
    }

    public List<LoanResponse> findAll() {
        return loanRepository.findAll().stream().map(this::toResponse).toList();
    }

    public LoanResponse findById(Long id) {
        return loanRepository.findById(id).map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Prestito non trovato con ID " + id));
    }

    // T1.8: transazione sui metodi writer
    @Transactional
    public LoanResponse save(LoanRequest request) {
        // Verifica: il libro non deve avere già un prestito attivo
        Optional<Loan> existing = loanRepository.findActiveByBookId(request.bookId());
        if (existing.isPresent()) {
            throw new BusinessException(
                "Il libro con ID " + request.bookId() + " è già in prestito.");
        }
        Loan loan = new Loan(request.bookId(), request.bookTitle(), request.memberName(),
                              request.checkoutDate(), request.dueDate());
        return toResponse(loanRepository.save(loan));
    }

    @Transactional
    public LoanResponse returnLoan(Long id) {
        Loan loan = loanRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Prestito non trovato con ID " + id));
        if (loan.getStatus() != LoanStatus.PENDING) {
            throw new BusinessException("Il prestito non è in attesa di essere restituito.");
        }
        loan.setReturnDate(LocalDate.now());
        loan.setStatus(LoanStatus.RETURNED);
        return toResponse(loanRepository.save(loan));
    }

    public List<LoanResponse> findByMember(String memberName) {
        return loanRepository.findByMemberNameContaining(memberName)
                .stream().map(this::toResponse).toList();
    }

    private LoanResponse toResponse(Loan loan) {
        return new LoanResponse(loan.getId(), loan.getBookId(), loan.getBookTitle(), loan.getMemberName(),
                                loan.getCheckoutDate(), loan.getDueDate(), loan.getReturnDate(),
                                loan.getStatus());
    }
}
