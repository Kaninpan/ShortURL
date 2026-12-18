package project.shorturl.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import project.shorturl.entity.User;
import project.shorturl.repository.EmailVerificationTokenRepository;
import project.shorturl.repository.PasswordResetTokenRepository;
import project.shorturl.repository.RefreshTokenRepository;
import project.shorturl.repository.ShortUrlRepository;
import project.shorturl.repository.UrlClickRepository;
import project.shorturl.repository.UserRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTests {

    @Mock
    private UserRepository users;

    @Mock
    private RefreshTokenRepository refreshTokens;

    @Mock
    private ShortUrlRepository urls;

    @Mock
    private UrlClickRepository clicks;

    @Mock
    private EmailVerificationTokenRepository verificationTokens;

    @Mock
    private PasswordResetTokenRepository resetTokens;

    @Mock
    private ShortUrlCache cache;

    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private UserService service;

    @BeforeEach
    void setUp() {
        service = new UserService(
                users, passwordEncoder, refreshTokens, urls, clicks, verificationTokens, resetTokens, cache);
    }

    @Test
    void registerNormalizesEmailAndStoresOnlyPasswordHash() {
        when(users.existsByEmailIgnoreCase("user@example.com")).thenReturn(false);
        when(users.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        User user = service.register(" User@Example.com ", "StrongPass1!");

        assertEquals("user@example.com", user.getEmail());
        assertNotEquals("StrongPass1!", user.getPasswordHash());
        assertEquals("USER", user.getRole());
        assertEquals("PENDING_VERIFICATION", user.getStatus());
    }

    @Test
    void registerRejectsWeakPasswords() {
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.register("user@example.com", "weakpassword"));

        assertEquals(400, exception.getStatusCode().value());
        verifyNoInteractions(users);
    }

    @Test
    void registerRejectsDuplicateEmail() {
        when(users.existsByEmailIgnoreCase("user@example.com")).thenReturn(true);

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.register("user@example.com", "StrongPass1!"));

        assertEquals(409, exception.getStatusCode().value());
        verify(users, never()).save(any(User.class));
    }
}
