package project.shorturl.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import project.shorturl.entity.User;
import project.shorturl.service.AccountEmailService;
import project.shorturl.service.UserService;
import project.shorturl.security.CaptchaService;
import project.shorturl.service.RateLimitService;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService users;
    private final AccountEmailService accountEmails;
    private final CaptchaService captcha;
    private final RateLimitService rateLimits;

    public UserController(
            UserService users,
            AccountEmailService accountEmails,
            CaptchaService captcha,
            RateLimitService rateLimits) {
        this.users = users;
        this.accountEmails = accountEmails;
        this.captcha = captcha;
        this.rateLimits = rateLimits;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest) {
        rateLimits.checkEmailRequest(httpRequest.getRemoteAddr(), request.email());
        captcha.verify(request.captchaId(), request.captchaProof());
        User user = users.register(request.email(), request.password());
        accountEmails.sendInitialVerification(user);
        return new UserResponse(user.getId(), user.getEmail(), user.getCreatedAt());
    }

    @GetMapping("/verify-email")
    public VerificationResponse verifyEmail(@RequestParam String token) {
        boolean emailChanged = accountEmails.verifyEmail(token);
        return new VerificationResponse(
                emailChanged
                        ? "Your email address has been updated. Please sign in again."
                        : "Your email has been verified. You can now sign in.",
                emailChanged);
    }

    @PostMapping("/resend-verification")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public MessageResponse resendVerification(
            @Valid @RequestBody EmailRequest request,
            HttpServletRequest httpRequest) {
        rateLimits.checkEmailRequest(httpRequest.getRemoteAddr(), request.email());
        accountEmails.resendVerification(request.email());
        return new MessageResponse("If verification is needed, an email will be sent.");
    }

    @GetMapping("/me")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public ProfileResponse profile(@AuthenticationPrincipal Jwt principal) {
        User user = users.profile(userId(principal));
        return new ProfileResponse(user.getId(), user.getEmail(), user.getRole(),
                user.getStatus(), user.getCreatedAt());
    }

    @PutMapping("/me/email")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public MessageResponse requestEmailChange(
            @AuthenticationPrincipal Jwt principal,
            HttpServletRequest httpRequest,
            @Valid @RequestBody ChangeEmailRequest request) {
        rateLimits.checkEmailRequest(httpRequest.getRemoteAddr(), request.newEmail());
        accountEmails.requestEmailChange(userId(principal), request.newEmail());
        return new MessageResponse(
                "We have sent a verification link to your new email address. Please check your inbox.");
    }

    @PostMapping("/me/change-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public void changePassword(
            @AuthenticationPrincipal Jwt principal,
            @Valid @RequestBody ChangePasswordRequest request) {
        users.changePassword(userId(principal), request.currentPassword(), request.newPassword());
    }

    @PostMapping("/me/deactivate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public void deactivate(
            @AuthenticationPrincipal Jwt principal,
            @Valid @RequestBody PasswordRequest request) {
        users.deactivate(userId(principal), request.password());
    }

    @DeleteMapping("/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public void deleteAccount(
            @AuthenticationPrincipal Jwt principal,
            @Valid @RequestBody DeleteAccountRequest request) {
        users.deleteAccount(userId(principal), request.password(), request.confirmEmail());
    }

    @PostMapping("/reactivate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reactivate(@Valid @RequestBody ReactivateRequest request) {
        users.reactivate(request.email(), request.password());
    }

    public record RegisterRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank
            @Pattern(regexp = "(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).{8,72}")
            String password,
            @NotBlank String captchaId,
            @NotBlank @Pattern(regexp = "[0-9]{1,12}") String captchaProof) {
    }

    public record EmailRequest(@NotBlank @Email @Size(max = 255) String email) {
    }

    public record ChangeEmailRequest(@NotBlank @Email @Size(max = 255) String newEmail) {
    }

    public record ChangePasswordRequest(
            @NotBlank @Size(max = 72) String currentPassword,
            @NotBlank
            @Pattern(regexp = "(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).{8,72}")
            String newPassword) {
    }

    public record PasswordRequest(@NotBlank @Size(max = 72) String password) {
    }

    public record DeleteAccountRequest(
            @NotBlank @Size(max = 72) String password,
            @NotBlank @Email @Size(max = 255) String confirmEmail) {
    }

    public record ReactivateRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(max = 72) String password) {
    }

    public record UserResponse(UUID id, String email, Instant createdAt) {
    }

    public record ProfileResponse(UUID id, String email, String role, String status, Instant createdAt) {
    }

    public record MessageResponse(String message) {
    }

    public record VerificationResponse(String message, boolean emailChanged) {
    }

    private UUID userId(Jwt principal) {
        return UUID.fromString(principal.getClaimAsString("uid"));
    }
}
