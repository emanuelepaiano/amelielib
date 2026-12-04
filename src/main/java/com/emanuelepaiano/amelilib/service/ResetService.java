package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.dto.ResetResponse;
import com.emanuelepaiano.amelielib.model.Role;
import com.emanuelepaiano.amelielib.model.User;
import com.emanuelepaiano.amelielib.repository.BookRepository;
import com.emanuelepaiano.amelielib.repository.LoanRepository;
import com.emanuelepaiano.amelielib.repository.MemberRepository;
import com.emanuelepaiano.amelielib.repository.TagRepository;
import com.emanuelepaiano.amelielib.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * AM11 (TAM11.1): reset completo dei dati di business (solo Administrator,
 * guard {@code /api/admin/**} applicato dall'`AuthFilter`). Elimina in ordine
 * {@code loans → tags → books → members → users} e ricrea subito l'utente
 * {@code admin}/{@code admin} (nuovo salt/hash, stessa logica del
 * `DataSeeder`). La configurazione conservata in file fuori dal database
 * di business ({@code data/amelilib-settings.json},
 * {@code data/amelilib-advanced.json}) non viene toccata. Tutti i token in
 * memoria vengono invalidati: dopo il reset si accede solo con la nuova
 * sessione di {@code admin}.
 *
 * <p>AM15: i tag vengono eliminati prima dei libri — prima le righe della
 * tabella di giunzione {@code book_tag} (il bulk delete di Hibernate non le
 * pulisce), poi le righe della tabella {@code tag}.
 */
@Service
public class ResetService {

    private final LoanRepository loanRepository;
    private final BookRepository bookRepository;
    private final MemberRepository memberRepository;
    private final UserRepository userRepository;
    private final TagRepository tagRepository;
    private final AuthService authService;

    public ResetService(LoanRepository loanRepository, BookRepository bookRepository,
                        MemberRepository memberRepository, UserRepository userRepository,
                        TagRepository tagRepository, AuthService authService) {
        this.loanRepository = loanRepository;
        this.bookRepository = bookRepository;
        this.memberRepository = memberRepository;
        this.userRepository = userRepository;
        this.tagRepository = tagRepository;
        this.authService = authService;
    }

    /** Reset atomico: elimina i dati di business e ricrea {@code admin}/{@code admin}. */
    @Transactional
    public ResetResponse reset() {
        long loans = loanRepository.count();
        long books = bookRepository.count();
        long members = memberRepository.count();
        long users = userRepository.count();
        long tags = tagRepository.count();
        // Ordine di eliminazione: loans → tags → books → members → users
        loanRepository.deleteAllInBatch();
        // AM15: prima le righe di giunzione book_tag (il bulk delete non le pulisce),
        // poi le righe della tabella tag
        tagRepository.deleteJoinRows();
        tagRepository.deleteAllInBatch();
        bookRepository.deleteAllInBatch();
        memberRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
        // Ricrea l'utente di default, subito loggabile (stessa logica del DataSeeder)
        String salt = PasswordHasher.randomSalt();
        User admin = new User("admin", salt, PasswordHasher.hash("admin", salt), Role.ADMIN);
        userRepository.save(admin);
        // Tutti i token in memoria restano riferiti a utenti eliminati: invalida tutto
        authService.clearTokens();
        return new ResetResponse(loans, books, members, users, tags);
    }
}
