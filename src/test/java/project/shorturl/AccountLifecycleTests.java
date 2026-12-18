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
import org.springframework.transaction.annotation.Transactional;
import project.shorturl.service.AuthenticationService;
import project.shorturl.repository.ShortUrlRepository;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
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

    @MockitoBean
    private JavaMailSender mailSender;

    @Test
    void verificationResendInvalidatesOldLinkAndEnforcesCooldown() throws Exception {
        String email = uniqueEmail();
        String originalToken = registerPending(email);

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
        assertEquals(originalToken, latestToken("/api/users/verify-email"));

        entityManager.flush();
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
        String replacementToken = latestToken("/api/users/verify-email");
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

        mockMvc.perform(put("/api/users/me/email")
                        .header(HttpHeaders.AUTHORIZATION, bearer(oldSession))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new ChangeEmailRequest(newEmail))))
                .andExpect(status().isAccepted());
        String verificationToken = latestToken("/api/users/verify-email");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new LoginRequest(newEmail, password))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users/verify-email").param("token", verificationToken))
                .andExpect(status().isOk());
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

        String existingResponse = mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new EmailRequest(email))))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        String missingResponse = mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new EmailRequest("missing-" + UUID.randomUUID() + "@example.com"))))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        assertEquals(existingResponse, missingResponse);

        String resetToken = latestToken("/reset-password");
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
                .andExpect(status().isOk());
    }

    private String registerPending(String email) throws Exception {
        mockMvc.perform(post("/api/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new RegisterRequest(email, "StrongPass1!"))))
                .andExpect(status().isCreated());
        return latestToken("/api/users/verify-email");
    }

    private AuthenticationService.TokenResponse login(String email, String password) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new LoginRequest(email, password))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readValue(response, AuthenticationService.TokenResponse.class);
    }

    private String latestToken(String path) {
        ArgumentCaptor<SimpleMailMessage> messages = ArgumentCaptor.forClass(SimpleMailMessage.class);
        org.mockito.Mockito.verify(mailSender, org.mockito.Mockito.atLeastOnce()).send(messages.capture());
        String body = messages.getAllValues().getLast().getText();
        String marker = path + "?token=";
        int start = body.lastIndexOf(marker);
        if (start >= 0) {
            return body.substring(start + marker.length()).lines().findFirst().orElseThrow().trim();
        }
        return body.lines().reduce((first, second) -> second).orElseThrow().trim();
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

    private record RegisterRequest(String email, String password) {
    }

    private record EmailRequest(String email) {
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
