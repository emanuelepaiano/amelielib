package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.dto.UserCreateRequest;
import com.emanuelepaiano.amelielib.dto.UserResponse;
import com.emanuelepaiano.amelielib.dto.UserUpdateRequest;
import com.emanuelepaiano.amelielib.exception.BusinessException;
import com.emanuelepaiano.amelielib.exception.ResourceNotFoundException;
import com.emanuelepaiano.amelielib.model.Role;
import com.emanuelepaiano.amelielib.model.User;
import com.emanuelepaiano.amelielib.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * AM2 (TAM2.4/TAM2.5): gestione utenti (solo Administrator: il guard
 * `/api/admin/**` è applicato dall'`AuthFilter`). La password è sempre
 * hashata con un salt nuovo; il cambio ruolo, il reset password e la
 * disattivazione invalidano i token in memoria dell'utente. Guard (TAM2.5):
 * auto-retrogradazione e retrogradazione/delezione dell'ultimo
 * Administrator → 400.
 */
@Service
public class UserService {

    private final UserRepository userRepository;
    private final AuthService authService;

    public UserService(UserRepository userRepository, AuthService authService) {
        this.userRepository = userRepository;
        this.authService = authService;
    }

    /** Elenco paginato degli utenti; `q` filtra per username (sottoset case-insensitive). */
    public Page<UserResponse> findAll(String q, int page, int size) {
        Specification<User> spec = usernameFilter(q);
        return userRepository.findAll(spec, PageRequest.of(page, size, Sort.by("id")))
                .map(this::toResponse);
    }

    /** Crea un utente; username già in uso → 400. */
    @Transactional
    public UserResponse create(UserCreateRequest request) {
        if (userRepository.findByUsername(request.username()).isPresent()) {
            throw new BusinessException("L'username \"" + request.username() + "\" è già in uso");
        }
        String salt = PasswordHasher.randomSalt();
        User user = new User(request.username(), salt,
                PasswordHasher.hash(request.password(), salt), request.role());
        return toResponse(userRepository.save(user));
    }

    /**
     * Aggiorna uno o più campi tra ruolo, password (reset) e stato attivo.
     * Utente assente → 404; nessun campo da aggiornare → 400.
     * TAM2.5: auto-retrogradazione → 400; retrogradazione dell'ultimo
     * Administrator → 400 (almeno un ADMIN deve restare sempre).
     */
    @Transactional
    public UserResponse update(Long id, UserUpdateRequest request, AuthService.AuthenticatedUser currentUser) {
        User user = requireUser(id);
        if (request.role() != null && request.role() == Role.OPERATOR && user.getRole() == Role.ADMIN) {
            // TAM2.5: un amministratore non può retrogradare sé stesso
            if (currentUser != null && currentUser.username().equals(user.getUsername())) {
                throw new BusinessException("Non puoi retrogradare il tuo ruolo");
            }
            // TAM2.5: l'ultimo Administrator non può essere retrogradato
            if (userRepository.countByRole(Role.ADMIN) == 1) {
                throw new BusinessException("L'ultimo Administrator non può essere retrogradato");
            }
        }
        boolean changed = false;
        if (request.role() != null && request.role() != user.getRole()) {
            user.setRole(request.role());
            changed = true;
        }
        if (request.password() != null) {
            String salt = PasswordHasher.randomSalt();
            user.setSalt(salt);
            user.setPasswordHash(PasswordHasher.hash(request.password(), salt));
            changed = true;
        }
        if (request.active() != null && request.active() != user.isActive()) {
            user.setActive(request.active());
            changed = true;
        }
        if (!changed) {
            throw new BusinessException("Nessun campo da aggiornare");
        }
        authService.invalidateTokensForUser(user.getUsername(), null);
        return toResponse(userRepository.save(user));
    }

    /**
     * Elimina l'utente e invalida i suoi token in memoria. Utente assente → 404.
     * TAM2.5: l'ultimo Administrator non può essere eliminato (400).
     */
    @Transactional
    public void delete(Long id) {
        User user = requireUser(id);
        if (user.getRole() == Role.ADMIN && userRepository.countByRole(Role.ADMIN) == 1) {
            throw new BusinessException("L'ultimo Administrator non può essere eliminato");
        }
        authService.invalidateTokensForUser(user.getUsername(), null);
        userRepository.delete(user);
    }

    private User requireUser(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Utente non trovato"));
    }

    private UserResponse toResponse(User user) {
        return new UserResponse(user.getId(), user.getUsername(), user.getRole(),
                user.isActive(), user.getCreatedAt());
    }

    private Specification<User> usernameFilter(String q) {
        return (root, query, cb) -> {
            if (q == null || q.isBlank()) {
                return cb.conjunction();
            }
            return cb.like(cb.lower(root.get("username")), "%" + q.toLowerCase() + "%");
        };
    }
}
