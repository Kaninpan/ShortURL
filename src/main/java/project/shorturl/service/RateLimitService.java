package project.shorturl.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

@Service
public class RateLimitService {

    private static final Logger logger = LoggerFactory.getLogger(RateLimitService.class);
    private static final DefaultRedisScript<Long> INCREMENT_WITH_TTL = new DefaultRedisScript<>("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then
                redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            return count
            """, Long.class);

    private final RedisTemplate<String, String> redis;
    private final int guestCreateLimit;
    private final Duration guestCreateWindow;
    private final int loginLimit;
    private final Duration loginWindow;
    private final int emailLimit;
    private final Duration emailWindow;

    public RateLimitService(
            RedisTemplate<String, String> shortUrlRedisTemplate,
            @Value("${shorturl.rate-limit.guest-create.max-attempts:20}") int guestCreateLimit,
            @Value("${shorturl.rate-limit.guest-create.window:PT1H}") Duration guestCreateWindow,
            @Value("${shorturl.rate-limit.login.max-attempts:10}") int loginLimit,
            @Value("${shorturl.rate-limit.login.window:PT15M}") Duration loginWindow,
            @Value("${shorturl.rate-limit.email.max-attempts:5}") int emailLimit,
            @Value("${shorturl.rate-limit.email.window:PT1H}") Duration emailWindow) {
        this.redis = shortUrlRedisTemplate;
        this.guestCreateLimit = guestCreateLimit;
        this.guestCreateWindow = guestCreateWindow;
        this.loginLimit = loginLimit;
        this.loginWindow = loginWindow;
        this.emailLimit = emailLimit;
        this.emailWindow = emailWindow;
    }

    public void checkGuestUrlCreation(String clientIp) {
        checkLimit("guest:create:ip", clientIp, guestCreateLimit, guestCreateWindow);
    }

    public void checkLogin(String clientIp, String email) {
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        checkLimit("login:ip", clientIp, loginLimit, loginWindow);
        checkLimit("login:email", normalizedEmail, loginLimit, loginWindow);
    }

    public void checkEmailRequest(String clientIp, String email) {
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        checkLimit("email:ip", clientIp, emailLimit, emailWindow);
        checkLimit("email:address", normalizedEmail, emailLimit, emailWindow);
    }

    private void checkLimit(String category, String identifier, int limit, Duration window) {
        if (limit < 1 || window.isNegative() || window.isZero() || window.toMillis() < 1) {
            throw new IllegalStateException("Rate limit configuration must use a positive limit and window");
        }
        String key = "rate:" + category + ":" + digest(identifier);
        try {
            Long count = redis.execute(INCREMENT_WITH_TTL, List.of(key), Long.toString(window.toMillis()));
            if (count != null && count > limit) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many requests; try again later");
            }
        } catch (DataAccessException exception) {
            logger.warn("Redis rate limiter unavailable; allowing request");
        }
    }

    private String digest(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
