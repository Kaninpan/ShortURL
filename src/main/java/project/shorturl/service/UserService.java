package project.shorturl.service;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import project.shorturl.entity.User;
import project.shorturl.repository.UserRepository;
import project.shorturl.repository.RefreshTokenRepository;
import project.shorturl.repository.ShortUrlRepository;
import project.shorturl.repository.UrlClickRepository;
import project.shorturl.repository.EmailVerificationTokenRepository;
import project.shorturl.repository.PasswordResetTokenRepository;

import java.util.Locale;
import java.util.UUID;

@Service
public class UserService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenRepository refreshTokens;
    private final ShortUrlRepository urls;
    private final UrlClickRepository clicks;
    private final EmailVerificationTokenRepository verificationTokens;
    private final PasswordResetTokenRepository resetTokens;
    private final ShortUrlCache cache;

    public UserService(
            UserRepository users,
            PasswordEncoder passwordEncoder,
            RefreshTokenRepository refreshTokens,
            ShortUrlRepository urls,
            UrlClickRepository clicks,
            EmailVerificationTokenRepository verificationTokens,
            PasswordResetTokenRepository resetTokens,
            ShortUrlCache cache) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokens = refreshTokens;
        this.urls = urls;
        this.clicks = clicks;
        this.verificationTokens = verificationTokens;
        this.resetTokens = resetTokens;
        this.cache = cache;
    }

    @Transactional
    public User register(String email, String password) {
        PasswordPolicy.validate(password);
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
        }
        return users.save(new User(normalizedEmail, passwordEncoder.encode(password)));
    }

    @Transactional(readOnly = true)
    public User profile(UUID userId) {
        return findUser(userId);
    }

    @Transactional
    public void changePassword(UUID userId, String currentPassword, String newPassword) {
        User user = findUser(userId);
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Current password is incorrect");
        }
        PasswordPolicy.validate(newPassword);
        user.changePasswordHash(passwordEncoder.encode(newPassword));
        user.incrementAuthVersion();
        refreshTokens.revokeAllForUser(userId, java.time.Instant.now());
    }

    @Transactional
    public void deactivate(UUID userId, String currentPassword) {
        User user = findUser(userId);
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Current password is incorrect");
        }
        if (!"ACTIVE".equals(user.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Account is not active");
        }
        user.deactivate();
        refreshTokens.revokeAllForUser(userId, java.time.Instant.now());
    }

    @Transactional
    public void reactivate(String email, String password) {
        User user = users.findByEmailIgnoreCase(email.trim().toLowerCase(Locale.ROOT))
                .filter(account -> "INACTIVE".equals(account.getStatus()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }
        user.reactivate();
    }

    @Transactional
    public void deleteAccount(UUID userId, String password, String confirmationEmail) {
        User user = findUser(userId);
        if (!passwordEncoder.matches(password, user.getPasswordHash())
                || !user.getEmail().equalsIgnoreCase(confirmationEmail.trim())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account confirmation failed");
        }
        var ownedUrls = urls.findAllByUser_IdOrderByCreatedAtDesc(userId);
        ownedUrls
                .forEach(url -> clicks.deleteByUrl_Id(url.getId()));
        cache.evictAfterCommit(ownedUrls.stream().map(url -> url.getShortCode()).toList());
        urls.deleteAllByUser_Id(userId);
        refreshTokens.deleteAllByUser_Id(userId);
        verificationTokens.deleteAllByUser_Id(userId);
        resetTokens.deleteAllByUser_Id(userId);
        users.delete(user);
    }

    private User findUser(UUID userId) {
        return users.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }
}
