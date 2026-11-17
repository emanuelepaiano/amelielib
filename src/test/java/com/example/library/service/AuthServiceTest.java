package com.example.library.service;

import com.example.library.exception.UnauthorizedException;
import com.example.library.model.Role;
import com.example.library.model.User;
import com.example.library.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/**
 * FE9 (TFE9.3): unit test (Mockito) di AuthService — login valido/errato,
 * invalidazione del token al logout, validazione dei token.
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private AuthService authService;

    private User admin() {
        String salt = PasswordHasher.randomSalt();
        return new User("admin", salt, PasswordHasher.hash("admin", salt), Role.ADMIN);
    }

    @Test
    void login_conCredenzialiCorrette_emetteTokenValido() {
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(admin()));

        AuthService.LoginResult result = authService.login("admin", "admin");

        assertThat(result.token()).isNotBlank();
        assertThat(result.username()).isEqualTo("admin");
        assertThat(result.role()).isEqualTo(Role.ADMIN);
        assertThat(result.expiresAt()).isAfter(LocalDateTime.now());
        assertThat(authService.validate(result.token()).map(AuthService.AuthenticatedUser::username))
                .contains("admin");
    }

    @Test
    void login_conPasswordErrata_lanciaUnauthorized() {
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(admin()));

        assertThatThrownBy(() -> authService.login("admin", "sbagliata"))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Credenziali non valide");
    }

    @Test
    void login_conUtenteInesistente_lanciaUnauthorized() {
        when(userRepository.findByUsername("nobody")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login("nobody", "x"))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Credenziali non valide");
    }

    @Test
    void logout_invalidaIlTokenEmesso() {
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(admin()));

        String token = authService.login("admin", "admin").token();
        authService.logout(token);

        assertThat(authService.validate(token)).isEmpty();
    }

    @Test
    void logout_conTokenAssente_nonLancia() {
        authService.logout(null);
        // nessun effetto, nessun throw
    }

    @Test
    void validate_conTokenAssenteVuoTInesistente_restituisceVuoto() {
        assertThat(authService.validate(null)).isEmpty();
        assertThat(authService.validate("")).isEmpty();
        assertThat(authService.validate("  ")).isEmpty();
        assertThat(authService.validate("token-inesistente")).isEmpty();
    }
}
