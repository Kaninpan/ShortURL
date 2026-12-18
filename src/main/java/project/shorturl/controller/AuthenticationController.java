package project.shorturl.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import project.shorturl.service.AccountEmailService;
import project.shorturl.service.AuthenticationService;
import project.shorturl.security.CaptchaService;
import project.shorturl.service.RateLimitService;

@RestController
@RequestMapping("/api/auth")
public class AuthenticationController {

    private final AuthenticationService authentication;
    private final AccountEmailService accountEmails;
    private final CaptchaService captcha;
    private final RateLimitService rateLimits;

    public AuthenticationController(
            AuthenticationService authentication,
            AccountEmailService accountEmails,
            CaptchaService captcha,
            RateLimitService rateLimits) {
        this.authentication = authentication;
        this.accountEmails = accountEmails;
        this.captcha = captcha;
        this.rateLimits = rateLimits;
    }

    @PostMapping("/login")
    public AuthenticationService.TokenResponse login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest) {
        rateLimits.checkLogin(httpRequest.getRemoteAddr(), request.email());
        return authentication.login(request.email(), request.password());
    }

    @PostMapping("/refresh")
    public AuthenticationService.TokenResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return authentication.refresh(request.refreshToken());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody RefreshRequest request) {
        authentication.logout(request.refreshToken());
    }

    @PostMapping("/forgot-password")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public UserController.MessageResponse forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request,
            HttpServletRequest httpRequest) {
        rateLimits.checkEmailRequest(httpRequest.getRemoteAddr(), request.email());
        captcha.verify(request.captchaId(), request.captchaProof());
        accountEmails.requestPasswordReset(request.email());
        return new UserController.MessageResponse(
                "If an account exists for that email, reset instructions will be sent.");
    }

    @PostMapping("/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        accountEmails.resetPassword(request.token(), request.newPassword());
    }

    public record LoginRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(max = 72) String password) {
    }

    public record RefreshRequest(
            @NotBlank @Size(max = 128) String refreshToken) {
    }

    public record ForgotPasswordRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank String captchaId,
            @NotBlank @Pattern(regexp = "[0-9]{1,12}") String captchaProof) {
    }

    public record ResetPasswordRequest(
            @NotBlank @Size(max = 128) String token,
            @NotBlank
            @Pattern(regexp = "(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).{8,72}")
            String newPassword) {
    }
}
