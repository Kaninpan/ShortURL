package project.shorturl;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import project.shorturl.service.AuthenticationService;
import project.shorturl.repository.ShortUrlRepository;
import project.shorturl.security.CaptchaService;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringBootTest
@AutoConfigureMockMvc
class AccountLifecycleTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private ShortUrlRepository urls;

    @Autowired
    private CaptchaService captcha;

    @MockitoBean
    private JavaMailSender mailSender;

    @Test
    void verificationResendInvalidatesOldLinkAndEnforcesCooldown() throws Exception {
        String email = uniqueEmail();
        String originalToken = registerPending(email);
        long mailCountBeforeResend = mailInvocationCount();

        String resendMessage = mockMvc.perform(post("/api/users/resend-verification")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new EmailRequest(email))))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        assertEquals(resendMessage, mockMvc.perform(post("/api/users/resend-verification")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new EmailRequest("missing@example.com"))))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString());
        assertEquals(originalToken, tokenFrom(latestMailNow(), "/verify-email"));

        jdbcTemplate.update("""
                UPDATE email_verification_tokens
                SET created_at = NOW() - INTERVAL '2 minutes'
                WHERE user_id = (SELECT id FROM users WHERE email = ?)
                """, email);
        entityManager.clear();

        mockMvc.perform(post("/api/users/resend-verification")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new EmailRequest(email))))
                .andExpect(status().isAccepted());
        String replacementToken = tokenFrom(awaitMailAfter(mailCountBeforeResend), "/verify-email");
        assertNotEquals(originalToken, replacementToken);
        mockMvc.perform(get("/api/users/verify-email").param("token", originalToken))
                .andExpect(status().isGone());
        mockMvc.perform(get("/api/users/verify-email").param("token", replacementToken))
                .andExpect(status().isOk());
    }

    @Test
    void emailChangeAppliesOnlyAfterVerificationAndInvalidatesSessions() throws Exception {
        String oldEmail = uniqueEmail();
        String password = "StrongPass1!";
        verifyNewAccount(oldEmail, password);
        AuthenticationService.TokenResponse oldSession = login(oldEmail, password);
        String newEmail = "changed-" + UUID.randomUUID().toString().replace("-", "") + "@example.com";

        long previousMailCount = mailInvocationCount();
        mockMvc.perform(put("/api/users/me/email")
                        .header(HttpHeaders.AUTHORIZATION, bearer(oldSession))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new ChangeEmailRequest(newEmail))))
                .andExpect(status().isAccepted());
        SimpleMailMessage changeEmailMessage = awaitMailAfter(previousMailCount);
        assertTrue(changeEmailMessage.getSubject().contains("Confirm your ShortURL email change"));
        assertTrue(changeEmailMessage.getText().contains("อีเมลของคุณจะเปลี่ยนหลังจากยืนยันแล้วเท่านั้น"));
        assertTrue(changeEmailMessage.getText().contains("Your email address will change only after confirmation."));
        assertTrue(changeEmailMessage.getText().contains("http://localhost:5173/verify-email?token="));
        String verificationToken = tokenFrom(changeEmailMessage, "/verify-email");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new LoginRequest(newEmail, password))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users/verify-email").param("token", verificationToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailChanged").value(true))
                .andExpect(jsonPath("$.message").value(
                        "Your email address has been updated. Please sign in again."));
        mockMvc.perform(get("/api/users/verify-email").param("token", verificationToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailChanged").value(true));
        mockMvc.perform(get("/api/users/me")
                        .header(HttpHeaders.AUTHORIZATION, bearer(oldSession)))
                .andExpect(status().isUnauthorized());
        login(newEmail, password);
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new LoginRequest(oldEmail, password))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void passwordResetUsesGenericForgotResponseAndInvalidatesOldTokens() throws Exception {
        String email = uniqueEmail();
        String password = "StrongPass1!";
        verifyNewAccount(email, password);
        AuthenticationService.TokenResponse oldSession = login(email, password);

        long previousMailCount = mailInvocationCount();
        String existingResponse = mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(forgotPasswordRequest(email))))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        String missingResponse = mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(forgotPasswordRequest(
                                "missing-" + UUID.randomUUID() + "@example.com"))))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        assertEquals(existingResponse, missingResponse);

        SimpleMailMessage resetMessage = awaitMailAfter(previousMailCount);
        assertTrue(resetMessage.getSubject().contains("Reset your ShortURL password"));
        assertTrue(resetMessage.getText().contains("กรุณาเปิดลิงก์ด้านล่างภายใน 30 นาที"));
        assertTrue(resetMessage.getText().contains("Please use the link below within 30 minutes"));
        assertTrue(resetMessage.getText().contains("http://localhost:5173/reset-password?token="));
        String resetToken = tokenFrom(resetMessage, "/reset-password");
        String newPassword = "ChangedPass2!";
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new ResetPasswordRequest(resetToken, newPassword))))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/users/me")
                        .header(HttpHeaders.AUTHORIZATION, bearer(oldSession)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new RefreshRequest(oldSession.refreshToken()))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new ResetPasswordRequest(resetToken, "AnotherPass3!"))))
                .andExpect(status().isGone());
        login(email, newPassword);
    }

    @Test
    void accountCanChangePasswordDeactivateReactivateAndDeleteItsData() throws Exception {
        String email = uniqueEmail();
        String password = "StrongPass1!";
        verifyNewAccount(email, password);
        AuthenticationService.TokenResponse session = login(email, password);

        mockMvc.perform(get("/api/users/me")
                        .header(HttpHeaders.AUTHORIZATION, bearer(session)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/users/me/change-password")
                        .header(HttpHeaders.AUTHORIZATION, bearer(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new ChangePasswordRequest("wrong", "ChangedPass2!"))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/users/me/change-password")
                        .header(HttpHeaders.AUTHORIZATION, bearer(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new ChangePasswordRequest(password, "ChangedPass2!"))))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/users/me")
                        .header(HttpHeaders.AUTHORIZATION, bearer(session)))
                .andExpect(status().isUnauthorized());

        AuthenticationService.TokenResponse changedSession = login(email, "ChangedPass2!");
        mockMvc.perform(post("/api/users/me/deactivate")
                        .header(HttpHeaders.AUTHORIZATION, bearer(changedSession))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new PasswordRequest("ChangedPass2!"))))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new LoginRequest(email, "ChangedPass2!"))))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/users/reactivate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new LoginRequest(email, "ChangedPass2!"))))
                .andExpect(status().isNoContent());
        AuthenticationService.TokenResponse activeSession = login(email, "ChangedPass2!");
        String shortCode = "delete" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        mockMvc.perform(post("/api/urls")
                        .header(HttpHeaders.AUTHORIZATION, bearer(activeSession))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CreateUrlRequest("https://example.com/delete", shortCode))))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/" + shortCode)).andExpect(status().isFound());
        awaitClicks(shortCode, 1);

        mockMvc.perform(delete("/api/users/me")
                        .header(HttpHeaders.AUTHORIZATION, bearer(activeSession))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new DeleteAccountRequest("ChangedPass2!", "wrong@example.com"))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/users/me")
                        .header(HttpHeaders.AUTHORIZATION, bearer(activeSession))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new DeleteAccountRequest("ChangedPass2!", email))))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/users/me")
                        .header(HttpHeaders.AUTHORIZATION, bearer(activeSession)))
                .andExpect(status().isUnauthorized());
        assertEquals(0, urls.countByShortCode(shortCode));
    }

    private void verifyNewAccount(String email, String password) throws Exception {
        String token = registerPending(email);
        mockMvc.perform(get("/api/users/verify-email").param("token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailChanged").value(false))
                .andExpect(jsonPath("$.message").value("Your email has been verified. You can now sign in."));
        mockMvc.perform(get("/api/users/verify-email").param("token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailChanged").value(false));
    }

    private String registerPending(String email) throws Exception {
        long previousMailCount = mailInvocationCount();
        mockMvc.perform(post("/api/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(registerRequest(email, "StrongPass1!"))))
                .andExpect(status().isCreated());
        SimpleMailMessage verificationMessage = awaitMailAfter(previousMailCount);
        assertTrue(verificationMessage.getSubject().contains("Verify your ShortURL account"));
        assertTrue(verificationMessage.getText().contains("กรุณายืนยันอีเมลภายใน 24 ชั่วโมง"));
        assertTrue(verificationMessage.getText().contains("please verify your email within 24 hours"));
        assertTrue(verificationMessage.getText().contains("http://localhost:5173/verify-email?token="));
        return tokenFrom(verificationMessage, "/verify-email");
    }

    private AuthenticationService.TokenResponse login(String email, String password) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new LoginRequest(email, password))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readValue(response, AuthenticationService.TokenResponse.class);
    }

    private String tokenFrom(SimpleMailMessage message, String path) {
        String body = message.getText();
        String marker = path + "?token=";
        int start = body.lastIndexOf(marker);
        if (start >= 0) {
            return body.substring(start + marker.length()).lines().findFirst().orElseThrow().trim();
        }
        return body.lines().reduce((first, second) -> second).orElseThrow().trim();
    }

    private long mailInvocationCount() {
        return org.mockito.Mockito.mockingDetails(mailSender).getInvocations().stream()
                .filter(invocation -> invocation.getMethod().getName().equals("send"))
                .count();
    }

    private SimpleMailMessage latestMailNow() {
        ArgumentCaptor<SimpleMailMessage> messages = ArgumentCaptor.forClass(SimpleMailMessage.class);
        org.mockito.Mockito.verify(mailSender, org.mockito.Mockito.atLeastOnce()).send(messages.capture());
        return messages.getAllValues().getLast();
    }

    private SimpleMailMessage awaitMailAfter(long previousCount) throws InterruptedException {
        long deadline = System.nanoTime() + 5_000_000_000L;
        while (System.nanoTime() < deadline) {
            if (mailInvocationCount() > previousCount) {
                ArgumentCaptor<SimpleMailMessage> messages = ArgumentCaptor.forClass(SimpleMailMessage.class);
                org.mockito.Mockito.verify(mailSender, org.mockito.Mockito.atLeastOnce()).send(messages.capture());
                return messages.getAllValues().getLast();
            }
            Thread.sleep(20);
        }
        throw new AssertionError("Timed out waiting for the email consumer");
    }

    private void awaitClicks(String shortCode, long expected) throws InterruptedException {
        long deadline = System.nanoTime() + 5_000_000_000L;
        long actual = 0;
        while (System.nanoTime() < deadline) {
            actual = jdbcTemplate.queryForObject("""
                    SELECT COUNT(*)
                    FROM url_clicks
                    WHERE url_id = (SELECT id FROM urls WHERE short_code = ?)
                    """, Long.class, shortCode);
            if (actual >= expected) {
                return;
            }
            Thread.sleep(20);
        }
        assertEquals(expected, actual);
    }

    private RegisterRequest registerRequest(String email, String password) {
        CaptchaProof proof = captchaProof();
        return new RegisterRequest(email, password, proof.id(), proof.proof());
    }

    private ForgotPasswordRequest forgotPasswordRequest(String email) {
        CaptchaProof proof = captchaProof();
        return new ForgotPasswordRequest(email, proof.id(), proof.proof());
    }

    private CaptchaProof captchaProof() {
        CaptchaService.ChallengeResponse challenge = captcha.createChallenge();
        for (long nonce = 0; nonce < Long.MAX_VALUE; nonce++) {
            String proof = Long.toString(nonce);
            if (CaptchaService.hasRequiredWork(challenge.challenge(), proof)) {
                return new CaptchaProof(challenge.id(), proof);
            }
        }
        throw new IllegalStateException("Could not solve test CAPTCHA challenge");
    }

    private String bearer(AuthenticationService.TokenResponse response) {
        return "Bearer " + response.accessToken();
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private String uniqueEmail() {
        return "account-" + UUID.randomUUID().toString().replace("-", "") + "@example.com";
    }

    private record CaptchaProof(String id, String proof) {
    }

    private record RegisterRequest(String email, String password, String captchaId, String captchaProof) {
    }

    private record EmailRequest(String email) {
    }

    private record ForgotPasswordRequest(String email, String captchaId, String captchaProof) {
    }

    private record ChangeEmailRequest(String newEmail) {
    }

    private record LoginRequest(String email, String password) {
    }

    private record RefreshRequest(String refreshToken) {
    }

    private record ResetPasswordRequest(String token, String newPassword) {
    }

    private record ChangePasswordRequest(String currentPassword, String newPassword) {
    }

    private record PasswordRequest(String password) {
    }

    private record DeleteAccountRequest(String password, String confirmEmail) {
    }

    private record CreateUrlRequest(String originalUrl, String shortCode) {
    }
}
