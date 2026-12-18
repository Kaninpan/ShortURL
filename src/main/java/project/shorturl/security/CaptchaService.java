package project.shorturl.security;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class CaptchaService {

    private static final int DIFFICULTY = 4;
    private static final int MAX_ACTIVE_CHALLENGES = 10_000;
    private static final Duration LIFETIME = Duration.ofMinutes(3);

    private final SecureRandom random = new SecureRandom();
    private final Map<UUID, Challenge> challenges = new ConcurrentHashMap<>();

    public ChallengeResponse createChallenge() {
        Instant now = Instant.now();
        challenges.entrySet().removeIf(entry -> !entry.getValue().expiresAt().isAfter(now));
        if (challenges.size() >= MAX_ACTIVE_CHALLENGES) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many CAPTCHA challenges");
        }

        byte[] randomBytes = new byte[24];
        random.nextBytes(randomBytes);
        UUID id = UUID.randomUUID();
        String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
        challenges.put(id, new Challenge(challenge, now.plus(LIFETIME)));
        return new ChallengeResponse(id.toString(), challenge, DIFFICULTY, LIFETIME.toSeconds());
    }

    public void verify(String rawId, String proof) {
        UUID id;
        try {
            id = UUID.fromString(rawId);
        } catch (IllegalArgumentException exception) {
            throw invalidChallenge();
        }

        Challenge challenge = challenges.remove(id);
        if (challenge == null || !challenge.expiresAt().isAfter(Instant.now()) || proof == null
                || !proof.matches("[0-9]{1,12}") || !hasRequiredWork(challenge.value(), proof)) {
            throw invalidChallenge();
        }
    }

    public static boolean hasRequiredWork(String challenge, String proof) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((challenge + ":" + proof).getBytes(StandardCharsets.UTF_8));
            for (int index = 0; index < DIFFICULTY / 2; index++) {
                if (digest[index] != 0) return false;
            }
            return DIFFICULTY % 2 == 0 || (digest[DIFFICULTY / 2] & 0xF0) == 0;
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private ResponseStatusException invalidChallenge() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "CAPTCHA verification failed or expired");
    }

    private record Challenge(String value, Instant expiresAt) {
    }

    public record ChallengeResponse(String id, String challenge, int difficulty, long expiresInSeconds) {
    }
}
