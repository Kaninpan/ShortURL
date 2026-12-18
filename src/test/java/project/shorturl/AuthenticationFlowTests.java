package project.shorturl;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.web.servlet.MockMvc;
import jakarta.persistence.EntityManager;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import project.shorturl.service.AuthenticationService;
import project.shorturl.security.CaptchaService;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import org.mockito.ArgumentCaptor;

import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringBootTest
@AutoConfigureMockMvc
class AuthenticationFlowTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    @MockitoBean
    private JavaMailSender mailSender;

    @Autowired
    private CaptchaService captcha;

    @Test
    void captchaChallengeCanBeRequestedWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/api/captcha/challenge"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.challenge").isNotEmpty())
                .andExpect(jsonPath("$.difficulty").value(4))
                .andExpect(jsonPath("$.expiresInSeconds").value(180));
    }

    @Test
    void usersCanAuthenticateRotateTokensAndOnlyAccessTheirOwnUrls() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        String ownerEmail = "owner-" + suffix + "@example.com";
        String otherEmail = "other-" + suffix + "@example.com";
        String password = "StrongPass1!";

        register(ownerEmail, password);
        register(otherEmail, password);
        mockMvc.perform(get("/api/urls"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(ownerEmail, "WrongPass1!"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest("missing-" + suffix + "@example.com", "WrongPass1!"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
        AuthenticationService.TokenResponse ownerTokens = login(ownerEmail, password);
        AuthenticationService.TokenResponse otherTokens = login(otherEmail, password);

        String createBody = objectMapper.writeValueAsString(
                new CreateUrlRequest("https://example.com/" + suffix, "link" + suffix, null));
        String createdJson = mockMvc.perform(post("/api/urls")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerTokens.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        UrlResponse url = objectMapper.readValue(createdJson, UrlResponse.class);

        mockMvc.perform(get("/api/urls/" + url.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerTokens.accessToken()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/urls/" + url.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherTokens.accessToken()))
                .andExpect(status().isNotFound());

        jdbcTemplate.update("UPDATE users SET role = 'ADMIN' WHERE email = ?", otherEmail);
        entityManager.clear();
        AuthenticationService.TokenResponse adminTokens = login(otherEmail, password);
        mockMvc.perform(get("/api/urls/" + url.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminTokens.accessToken()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/" + url.shortCode()))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION, url.originalUrl()));
        mockMvc.perform(get("/" + url.shortCode()))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION, url.originalUrl()));
        awaitClicks(url.id(), 2);
        mockMvc.perform(get("/api/urls/" + url.id() + "/stats")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerTokens.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalClicks").value(2));
        mockMvc.perform(put("/api/urls/" + url.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerTokens.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateUrlRequest("https://example.org/" + suffix, url.shortCode(), null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.originalUrl").value("https://example.org/" + suffix));

        AuthenticationService.TokenResponse rotated = refresh(ownerTokens.refreshToken());
        assertNotEquals(ownerTokens.refreshToken(), rotated.refreshToken());
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refreshBody(ownerTokens.refreshToken())))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(delete("/api/urls/" + url.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerTokens.accessToken()))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refreshBody(rotated.refreshToken())))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refreshBody(rotated.refreshToken())))
                .andExpect(status().isUnauthorized());
    }

    private void register(String email, String password) throws Exception {
        long previousMailCount = mailInvocationCount();
        CaptchaProof proof = captchaProof();
        mockMvc.perform(post("/api/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest(email, password, proof.id(), proof.proof()))))
                .andExpect(status().isCreated());
        String body = awaitMailAfter(previousMailCount).getText();
        int tokenStart = body.lastIndexOf("token=") + "token=".length();
        String token = body.substring(tokenStart).trim();
        mockMvc.perform(get("/api/users/verify-email").param("token", token))
                .andExpect(status().isOk());
    }

    private AuthenticationService.TokenResponse login(String email, String password) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, password))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readValue(response, AuthenticationService.TokenResponse.class);
    }

    private AuthenticationService.TokenResponse refresh(String refreshToken) throws Exception {
        String response = mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refreshBody(refreshToken)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readValue(response, AuthenticationService.TokenResponse.class);
    }

    private String refreshBody(String refreshToken) throws Exception {
        return objectMapper.writeValueAsString(new RefreshRequest(refreshToken));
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

    private long mailInvocationCount() {
        return org.mockito.Mockito.mockingDetails(mailSender).getInvocations().stream()
                .filter(invocation -> invocation.getMethod().getName().equals("send"))
                .count();
    }

    private SimpleMailMessage awaitMailAfter(long previousCount) throws InterruptedException {
        long deadline = System.nanoTime() + 5_000_000_000L;
        while (System.nanoTime() < deadline) {
            if (mailInvocationCount() > previousCount) {
                ArgumentCaptor<SimpleMailMessage> messages = ArgumentCaptor.forClass(SimpleMailMessage.class);
                verify(mailSender, atLeastOnce()).send(messages.capture());
                return messages.getAllValues().getLast();
            }
            Thread.sleep(20);
        }
        throw new AssertionError("Timed out waiting for the email consumer");
    }

    private void awaitClicks(UUID urlId, long expected) throws InterruptedException {
        long deadline = System.nanoTime() + 5_000_000_000L;
        long actual = 0;
        while (System.nanoTime() < deadline) {
            actual = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM url_clicks WHERE url_id = ?", Long.class, urlId);
            if (actual >= expected) {
                return;
            }
            Thread.sleep(20);
        }
        assertEquals(expected, actual);
    }

    private record CaptchaProof(String id, String proof) {
    }

    private record RegisterRequest(String email, String password, String captchaId, String captchaProof) {
    }

    private record LoginRequest(String email, String password) {
    }

    private record RefreshRequest(String refreshToken) {
    }

    private record CreateUrlRequest(String originalUrl, String shortCode, String expiresAt) {
    }

    private record UrlResponse(UUID id, String originalUrl, String shortCode, String shortUrl) {
    }
}
