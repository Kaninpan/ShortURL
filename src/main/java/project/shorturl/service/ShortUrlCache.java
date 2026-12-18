package project.shorturl.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import project.shorturl.entity.ShortUrl;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class ShortUrlCache {

    private static final Logger logger = LoggerFactory.getLogger(ShortUrlCache.class);
    private static final String KEY_PREFIX = "url:";

    private final RedisTemplate<String, String> redis;
    private final Duration maximumTtl;

    public ShortUrlCache(
            RedisTemplate<String, String> shortUrlRedisTemplate,
            @Value("${shorturl.cache.ttl:PT1H}") Duration maximumTtl) {
        if (maximumTtl.isNegative() || maximumTtl.isZero()) {
            throw new IllegalArgumentException("shorturl.cache.ttl must be positive");
        }
        this.redis = shortUrlRedisTemplate;
        this.maximumTtl = maximumTtl;
    }

    public Optional<CacheEntry> get(String shortCode) {
        String key = key(shortCode);
        try {
            String value = redis.opsForValue().get(key);
            if (value == null) {
                return Optional.empty();
            }
            CacheEntry entry = decode(value);
            if (entry.isExpired(Instant.now())) {
                evictNow(key);
                return Optional.empty();
            }
            return Optional.of(entry);
        } catch (DataAccessException exception) {
            logger.warn("Redis cache unavailable; loading short URL from PostgreSQL");
            return Optional.empty();
        } catch (IllegalArgumentException | DateTimeParseException exception) {
            logger.warn("Ignoring malformed short URL cache entry");
            evictNow(key);
            return Optional.empty();
        }
    }

    public void put(ShortUrl url) {
        Instant now = Instant.now();
        Duration ttl = maximumTtl;
        if (url.getExpiresAt() != null) {
            Duration untilExpiration = Duration.between(now, url.getExpiresAt());
            if (untilExpiration.isNegative() || untilExpiration.isZero()) {
                return;
            }
            if (untilExpiration.compareTo(ttl) < 0) {
                ttl = untilExpiration;
            }
        }
        try {
            redis.opsForValue().set(key(url.getShortCode()), encode(url), ttl);
        } catch (DataAccessException exception) {
            logger.warn("Redis cache unavailable; short URL was not cached");
        }
    }

    public void evictAfterCommit(String... shortCodes) {
        evictAfterCommit(List.of(shortCodes));
    }

    public void evictAfterCommit(Collection<String> shortCodes) {
        if (shortCodes.isEmpty()) {
            return;
        }
        Runnable eviction = () -> shortCodes.forEach(shortCode -> evictNow(key(shortCode)));
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    eviction.run();
                }
            });
        } else {
            eviction.run();
        }
    }

    private void evictNow(String key) {
        try {
            redis.delete(key);
        } catch (DataAccessException exception) {
            logger.warn("Redis cache unavailable; cache invalidation will rely on TTL");
        }
    }

    private String encode(ShortUrl url) {
        String expiration = url.getExpiresAt() == null ? "" : url.getExpiresAt().toString();
        String originalUrl = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(url.getOriginalUrl().getBytes(StandardCharsets.UTF_8));
        return url.getId() + "|" + expiration + "|" + originalUrl;
    }

    private CacheEntry decode(String value) {
        String[] parts = value.split("\\|", 3);
        if (parts.length != 3) {
            throw new IllegalArgumentException("Invalid short URL cache entry");
        }
        UUID id = UUID.fromString(parts[0]);
        Instant expiresAt = parts[1].isEmpty() ? null : Instant.parse(parts[1]);
        String originalUrl = new String(Base64.getUrlDecoder().decode(parts[2]), StandardCharsets.UTF_8);
        return new CacheEntry(id, originalUrl, expiresAt);
    }

    private String key(String shortCode) {
        return KEY_PREFIX + "{" + shortCode + "}";
    }

    public record CacheEntry(UUID id, String originalUrl, Instant expiresAt) {
        public boolean isExpired(Instant now) {
            return expiresAt != null && !expiresAt.isAfter(now);
        }
    }
}
