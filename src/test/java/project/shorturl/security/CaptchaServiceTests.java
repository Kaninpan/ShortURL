package project.shorturl.security;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CaptchaServiceTests {

    private final CaptchaService captcha = new CaptchaService();

    @Test
    void challengeRequiresProofAndCanOnlyBeUsedOnce() {
        CaptchaService.ChallengeResponse challenge = captcha.createChallenge();
        String proof = solve(challenge.challenge());

        captcha.verify(challenge.id(), proof);
        assertThrows(ResponseStatusException.class, () -> captcha.verify(challenge.id(), proof));
    }

    @Test
    void invalidProofConsumesChallenge() {
        CaptchaService.ChallengeResponse challenge = captcha.createChallenge();

        assertThrows(ResponseStatusException.class, () -> captcha.verify(challenge.id(), "0"));
        assertThrows(ResponseStatusException.class, () -> captcha.verify(challenge.id(), solve(challenge.challenge())));
    }

    private String solve(String challenge) {
        for (long nonce = 0; nonce < Long.MAX_VALUE; nonce++) {
            String proof = Long.toString(nonce);
            if (CaptchaService.hasRequiredWork(challenge, proof)) return proof;
        }
        throw new IllegalStateException("Could not solve CAPTCHA challenge");
    }
}
