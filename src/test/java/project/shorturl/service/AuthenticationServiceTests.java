package project.shorturl.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.web.server.ResponseStatusException;
import project.shorturl.entity.RefreshToken;
import project.shorturl.entity.User;
import project.shorturl.repository.RefreshTokenRepository;
import project.shorturl.repository.UserRepository;
import project.shorturl.security.OpaqueTokenService;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthenticationServiceTests {

    @Mock
    private UserRepository users;

    @Mock
    private RefreshTokenRepository refreshTokens;

    @Mock
    private JwtEncoder jwtEncoder;

    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private AuthenticationService service;

    @BeforeEach
    void setUp() {
        service = new AuthenticationService(
                users, refreshTokens, jwtEncoder, passwordEncoder, new OpaqueTokenService());
    }

    @Test
    void loginIssuesAccessAndOpaqueRefreshTokens() {
        User user = mockUser();
        when(users.findByEmailIgnoreCase("user@example.com")).thenReturn(Optional.of(user));
        when(user.getPasswordHash()).thenReturn(passwordEncoder.encode("StrongPass1!"));
        stubJwtEncoder();

        AuthenticationService.TokenResponse response = service.login("USER@example.com", "StrongPass1!");

        assertEquals("signed-access-token", response.accessToken());
        assertEquals("Bearer", response.tokenType());
        assertEquals(900, response.expiresIn());
        assertNotNull(response.refreshToken());

        ArgumentCaptor<RefreshToken> token = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokens).save(token.capture());
        assertNotEquals(response.refreshToken(), token.getValue().getTokenHash());
    }

    @Test
    void loginUsesSameErrorForUnknownUsersAndWrongPasswords() {
        when(users.findByEmailIgnoreCase("user@example.com")).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.login("user@example.com", "wrong"));

        assertEquals(401, exception.getStatusCode().value());
        verify(refreshTokens, never()).save(any());
    }

    @Test
    void refreshRevokesOldTokenAndIssuesAnotherToken() {
        String oldToken = "opaque-refresh-token";
        User user = mockUser();
        RefreshToken current = new RefreshToken(user, "stored-hash", Instant.now().plusSeconds(3600));
        when(refreshTokens.findByTokenHashForUpdate(anyString())).thenReturn(Optional.of(current));
        stubJwtEncoder();

        AuthenticationService.TokenResponse response = service.refresh(oldToken);

        assertNotNull(current.getRevokedAt());
        assertNotEquals(oldToken, response.refreshToken());
        verify(refreshTokens).save(any(RefreshToken.class));
    }

    @Test
    void logoutRevokesTheMatchingRefreshToken() {
        RefreshToken token = new RefreshToken(mock(User.class), "stored-hash", Instant.now().plusSeconds(3600));
        when(refreshTokens.findByTokenHashForUpdate(anyString())).thenReturn(Optional.of(token));

        service.logout("opaque-refresh-token");

        assertNotNull(token.getRevokedAt());
    }

    private User mockUser() {
        User user = mock(User.class);
        when(user.getId()).thenReturn(UUID.randomUUID());
        when(user.getEmail()).thenReturn("user@example.com");
        when(user.getRole()).thenReturn("USER");
        when(user.getStatus()).thenReturn("ACTIVE");
        return user;
    }

    private void stubJwtEncoder() {
        when(jwtEncoder.encode(any(JwtEncoderParameters.class))).thenReturn(
                Jwt.withTokenValue("signed-access-token")
                        .header("alg", "HS256")
                        .claim("sub", "user@example.com")
                        .build());
    }
}
