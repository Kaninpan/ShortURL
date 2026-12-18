package project.shorturl.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import project.shorturl.entity.EmailVerificationToken;
import project.shorturl.entity.PasswordResetToken;
import project.shorturl.entity.User;
import project.shorturl.repository.EmailVerificationTokenRepository;
import project.shorturl.repository.PasswordResetTokenRepository;
import project.shorturl.repository.RefreshTokenRepository;
import project.shorturl.repository.UserRepository;
import project.shorturl.security.OpaqueTokenService;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Service
public class AccountEmailService {

    private static final Logger logger = LoggerFactory.getLogger(AccountEmailService.class);
    private static final Duration VERIFICATION_LIFETIME = Duration.ofHours(24);
    private static final Duration PASSWORD_RESET_LIFETIME = Duration.ofMinutes(30);
    private static final Duration SEND_COOLDOWN = Duration.ofMinutes(1);

    private final UserRepository users;
    private final EmailVerificationTokenRepository verificationTokens;
    private final PasswordResetTokenRepository resetTokens;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final OpaqueTokenService opaqueTokens;
    private final AccountEmailSender emailSender;
    private final String frontendUrl;

    public AccountEmailService(
            UserRepository users,
            EmailVerificationTokenRepository verificationTokens,
            PasswordResetTokenRepository resetTokens,
            RefreshTokenRepository refreshTokens,
            PasswordEncoder passwordEncoder,
            OpaqueTokenService opaqueTokens,
            AccountEmailSender emailSender,
            @Value("${shorturl.frontend-url}") String frontendUrl) {
        this.users = users;
        this.verificationTokens = verificationTokens;
        this.resetTokens = resetTokens;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.opaqueTokens = opaqueTokens;
        this.emailSender = emailSender;
        this.frontendUrl = frontendUrl.replaceAll("/+$", "");
    }

    @Transactional
    public void sendInitialVerification(User user) {
        issueVerificationToken(user, null);
    }

    @Transactional
    public void resendVerification(String email) {
        users.findByEmailIgnoreCase(normalizeEmail(email)).ifPresent(user -> {
            EmailVerificationToken latest = verificationTokens
                    .findFirstByUser_IdOrderByCreatedAtDesc(user.getId())
                    .orElse(null);
            boolean pendingChange = latest != null
                    && latest.getTargetEmail() != null
                    && latest.getUsedAt() == null;
            boolean pendingRegistration = "PENDING_VERIFICATION".equals(user.getStatus());
            if ((!pendingChange && !pendingRegistration)
                    || (latest != null && isWithinCooldown(latest.getCreatedAt()))) {
                return;
            }
            issueVerificationToken(user, pendingChange ? latest.getTargetEmail() : null);
        });
    }

    @Transactional
    public boolean verifyEmail(String rawToken) {
        Instant now = Instant.now();
        EmailVerificationToken token = verificationTokens.findByTokenHashForUpdate(opaqueTokens.hash(rawToken))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.GONE, "Verification token is invalid, expired, or already used"));
        User user = token.getUser();
        boolean emailChange = token.getTargetEmail() != null;
        if (token.getUsedAt() != null && isAlreadyVerified(token, user)) {
            return emailChange;
        }
        if (!token.isUsableAt(now)) {
            throw new ResponseStatusException(
                    HttpStatus.GONE, "Verification token is invalid, expired, or already used");
        }

        if (!emailChange) {
            if (!"PENDING_VERIFICATION".equals(user.getStatus())) {
                throw new ResponseStatusException(HttpStatus.GONE, "Verification token is no longer valid");
            }
            user.verifyEmail();
        } else {
            String targetEmail = normalizeEmail(token.getTargetEmail());
            if (users.existsByEmailIgnoreCase(targetEmail)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
            }
            user.changeEmail(targetEmail);
            user.incrementAuthVersion();
            refreshTokens.revokeAllForUser(user.getId(), now);
        }

        token.markUsed(now);
        verificationTokens.save(token);
        invalidateOtherVerificationTokens(user.getId(), now);
        return emailChange;
    }

    private boolean isAlreadyVerified(EmailVerificationToken token, User user) {
        if (token.getTargetEmail() == null) {
            return !"PENDING_VERIFICATION".equals(user.getStatus());
        }
        return token.getTargetEmail().equalsIgnoreCase(user.getEmail());
    }

    @Transactional
    public void requestEmailChange(UUID userId, String newEmail) {
        User user = users.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (!"ACTIVE".equals(user.getStatus())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account is not active");
        }
        String normalizedEmail = normalizeEmail(newEmail);
        if (normalizedEmail.equalsIgnoreCase(user.getEmail())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email is already current");
        }
        if (users.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
        }
        verificationTokens.findFirstByUser_IdOrderByCreatedAtDesc(userId)
                .filter(token -> token.getTargetEmail() != null && token.getUsedAt() == null)
                .filter(token -> isWithinCooldown(token.getCreatedAt()))
                .ifPresent(token -> {
                    throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                            "Please wait before requesting another verification email");
                });
        issueVerificationToken(user, normalizedEmail);
    }

    @Transactional
    public void requestPasswordReset(String email) {
        users.findByEmailIgnoreCase(normalizeEmail(email))
                .filter(user -> "ACTIVE".equals(user.getStatus()))
                .ifPresent(user -> {
                    Instant now = Instant.now();
                    PasswordResetToken latest = resetTokens
                            .findFirstByUser_IdOrderByCreatedAtDesc(user.getId())
                            .orElse(null);
                    if (latest != null && isWithinCooldown(latest.getCreatedAt())) {
                        return;
                    }
                    invalidateResetTokens(user.getId(), now);
                    String rawToken = opaqueTokens.generate();
                    resetTokens.save(new PasswordResetToken(
                            user,
                            opaqueTokens.hash(rawToken),
                            now.plus(PASSWORD_RESET_LIFETIME)));
                    try {
                        emailSender.sendPasswordReset(user.getEmail(), rawToken);
                    } catch (MailException exception) {
                        logger.error("Failed to send password reset email for account {}", user.getId(), exception);
                    }
                });
    }

    @Transactional
    public void resetPassword(String rawToken, String newPassword) {
        PasswordPolicy.validate(newPassword);
        Instant now = Instant.now();
        PasswordResetToken token = resetTokens.findByTokenHashForUpdate(opaqueTokens.hash(rawToken))
                .filter(value -> value.isUsableAt(now))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.GONE, "Password reset token is invalid, expired, or already used"));
        User user = token.getUser();
        if (!"ACTIVE".equals(user.getStatus())) {
            throw new ResponseStatusException(HttpStatus.GONE, "Password reset token is no longer valid");
        }

        token.markUsed(now);
        resetTokens.save(token);
        invalidateResetTokens(user.getId(), now);
        user.changePasswordHash(passwordEncoder.encode(newPassword));
        user.incrementAuthVersion();
        refreshTokens.revokeAllForUser(user.getId(), now);
    }

    private void issueVerificationToken(User user, String targetEmail) {
        Instant now = Instant.now();
        invalidateOtherVerificationTokens(user.getId(), now);
        String rawToken = opaqueTokens.generate();
        verificationTokens.save(new EmailVerificationToken(
                user,
                opaqueTokens.hash(rawToken),
                now.plus(VERIFICATION_LIFETIME),
                targetEmail));
        if (targetEmail == null) {
            emailSender.sendVerification(user.getEmail(), rawToken);
        } else {
            emailSender.sendEmailChangeVerification(targetEmail, rawToken);
        }
    }

    private void invalidateOtherVerificationTokens(UUID userId, Instant now) {
        var activeTokens = verificationTokens.findAllByUser_IdAndUsedAtIsNull(userId);
        activeTokens.forEach(token -> token.markUsed(now));
        verificationTokens.saveAll(activeTokens);
    }

    private void invalidateResetTokens(UUID userId, Instant now) {
        var activeTokens = resetTokens.findAllByUser_IdAndUsedAtIsNull(userId);
        activeTokens.forEach(token -> token.markUsed(now));
        resetTokens.saveAll(activeTokens);
    }

    private boolean isWithinCooldown(Instant createdAt) {
        return createdAt != null && createdAt.isAfter(Instant.now().minus(SEND_COOLDOWN));
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
