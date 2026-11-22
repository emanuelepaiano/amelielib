package com.emanuelepaiano.amelielib.service;

import com.emanuelepaiano.amelielib.exception.BusinessException;
import com.emanuelepaiano.amelielib.exception.UnauthorizedException;
import com.emanuelepaiano.amelielib.model.Role;
import com.emanuelepaiano.amelielib.model.User;
import com.emanuelepaiano.amelielib.repository.UserRepository;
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

    // ---- AV1: avatar ----

    private String tokenDi(String username, String password) {
        when(userRepository.findByUsername(username)).thenReturn(Optional.of(adminCon(username, password)));
        return authService.login(username, password).token();
    }

    private User adminCon(String username, String password) {
        String salt = PasswordHasher.randomSalt();
        return new User(username, salt, PasswordHasher.hash(password, salt), Role.ADMIN);
    }

    @Test
    void saveAvatar_conDataUrlValida_salvaLAvatar() {
        User user = admin();
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(user));
        String token = authService.login("admin", "admin").token();
        String dataUrl = "data:image/png;base64,iVBORw0KGgo";

        authService.saveAvatar(token, dataUrl);

        assertThat(user.getAvatar()).isEqualTo(dataUrl);
    }

    @Test
    void saveAvatar_conTipoNonSupportato_400() {
        User user = admin();
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(user));
        String token = authService.login("admin", "admin").token();

        assertThatThrownBy(() -> authService.saveAvatar(token, "data:image/svg+xml;base64,PHN2Zz48L3N2Zz4="))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Avatar non valido");
    }

    @Test
    void saveAvatar_conBase64NonValido_400() {
        User user = admin();
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(user));
        String token = authService.login("admin", "admin").token();

        // payload che passa la regex ma non è base64 valido (padding non terminale)
        assertThatThrownBy(() -> authService.saveAvatar(token, "data:image/png;base64,A==B"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("dati base64 non validi");
    }

    @Test
    void saveAvatar_conImmagineOltre256KB_400() {
        User user = admin();
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(user));
        String token = authService.login("admin", "admin").token();
        // 350'000 caratteri base64 ≈ 262'500 byte decodificati > 256 KB
        String dataUrl = "data:image/png;base64," + "A".repeat(350_000);

        assertThatThrownBy(() -> authService.saveAvatar(token, dataUrl))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("256 KB");
    }

    @Test
    void saveAvatar_conTokenNonValido_401() {
        assertThatThrownBy(() -> authService.saveAvatar("token-inesistente", "data:image/png;base64,iVBORw0KGgo"))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("Non autenticato");
    }

    @Test
    void removeAvatar_puoiLAvatar() {
        User user = admin();
        user.setAvatar("data:image/png;base64,iVBORw0KGgo");
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(user));
        String token = authService.login("admin", "admin").token();

        authService.removeAvatar(token);

        assertThat(user.getAvatar()).isNull();
    }

    @Test
    void me_restituisceUsernameRuoloEAavatar() {
        User user = admin();
        user.setAvatar("data:image/png;base64,iVBORw0KGgo");
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(user));
        String token = authService.login("admin", "admin").token();

        var me = authService.me(token);

        assertThat(me.username()).isEqualTo("admin");
        assertThat(me.role()).isEqualTo(Role.ADMIN);
        assertThat(me.avatar()).isEqualTo("data:image/png;base64,iVBORw0KGgo");
    }
}
