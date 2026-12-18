package project.shorturl.service;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import project.shorturl.entity.RefreshToken;
import project.shorturl.entity.User;
import project.shorturl.repository.RefreshTokenRepository;
import project.shorturl.repository.UserRepository;
import project.shorturl.security.OpaqueTokenService;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

@Service
public class AuthenticationService {

    private static final Duration ACCESS_TOKEN_LIFETIME = Duration.ofMinutes(15);
    private static final Duration REFRESH_TOKEN_LIFETIME = Duration.ofDays(30);
    private static final String INVALID_CREDENTIALS = "Invalid email or password";

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final JwtEncoder jwtEncoder;
    private final PasswordEncoder passwordEncoder;
    private final OpaqueTokenService opaqueTokens;

    public AuthenticationService(
            UserRepository users,
            RefreshTokenRepository refreshTokens,
            JwtEncoder jwtEncoder,
            PasswordEncoder passwordEncoder,
            OpaqueTokenService opaqueTokens) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.jwtEncoder = jwtEncoder;
        this.passwordEncoder = passwordEncoder;
        this.opaqueTokens = opaqueTokens;
    }

    @Transactional
    public TokenResponse login(String email, String password) {
        User user = users.findByEmailIgnoreCase(email.trim().toLowerCase(Locale.ROOT))
                .filter(account -> "ACTIVE".equals(account.getStatus()))
                .orElseThrow(this::invalidCredentials);
        if (password.getBytes(StandardCharsets.UTF_8).length > 72
                || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw invalidCredentials();
        }
        return issueTokens(user);
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public TokenResponse refresh(String rawRefreshToken) {
        Instant now = Instant.now();
        RefreshToken current = refreshTokens.findByTokenHashForUpdate(opaqueTokens.hash(rawRefreshToken))
                .filter(token -> token.isUsableAt(now))
                .orElseThrow(this::invalidCredentials);
        if (!"ACTIVE".equals(current.getUser().getStatus())) {
            current.revoke(now);
            throw invalidCredentials();
        }

        current.revoke(now);
        return issueTokens(current.getUser());
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        refreshTokens.findByTokenHashForUpdate(opaqueTokens.hash(rawRefreshToken))
                .ifPresent(token -> token.revoke(Instant.now()));
    }

    private TokenResponse issueTokens(User user) {
        Instant issuedAt = Instant.now();
        Instant expiresAt = issuedAt.plus(ACCESS_TOKEN_LIFETIME);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("shorturl")
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .subject(user.getEmail())
                .claim("uid", user.getId().toString())
                .claim("role", user.getRole())
                .claim("ver", user.getAuthVersion())
                .build();
        JwsHeader headers = JwsHeader.with(MacAlgorithm.HS256).build();
        String accessToken = jwtEncoder.encode(JwtEncoderParameters.from(headers, claims)).getTokenValue();

        String rawRefreshToken = opaqueTokens.generate();
        refreshTokens.save(new RefreshToken(
                user,
                opaqueTokens.hash(rawRefreshToken),
                issuedAt.plus(REFRESH_TOKEN_LIFETIME)));
        return new TokenResponse(accessToken, rawRefreshToken, "Bearer", ACCESS_TOKEN_LIFETIME.toSeconds());
    }

    private ResponseStatusException invalidCredentials() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, INVALID_CREDENTIALS);
    }

    public record TokenResponse(
            String accessToken,
            String refreshToken,
            String tokenType,
            long expiresIn) {
    }
}
