package project.shorturl.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import project.shorturl.entity.ShortUrl;

import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ShortUrlCacheTests {

    private RedisTemplate<String, String> redis;
    private ValueOperations<String, String> values;
    private ShortUrlCache cache;

    @BeforeEach
    void setUp() {
        redis = mock();
        values = mock();
        when(redis.opsForValue()).thenReturn(values);
        cache = new ShortUrlCache(redis, Duration.ofHours(1));
    }

    @Test
    void cacheTtlIsCappedByTheShortUrlsExpiration() {
        ShortUrl url = mock(ShortUrl.class);
        when(url.getShortCode()).thenReturn("abc123");
        when(url.getId()).thenReturn(UUID.randomUUID());
        when(url.getOriginalUrl()).thenReturn("https://example.com");
        when(url.getExpiresAt()).thenReturn(Instant.now().plusSeconds(60));

        cache.put(url);

        ArgumentCaptor<Duration> ttl = ArgumentCaptor.forClass(Duration.class);
        verify(values).set(eq("url:{abc123}"), anyString(), ttl.capture());
        assertTrue(ttl.getValue().compareTo(Duration.ofSeconds(60)) < 0);
    }

    @Test
    void expiredCacheEntriesAreDiscarded() {
        String expiredValue = UUID.randomUUID() + "|" + Instant.now().minusSeconds(1)
                + "|" + Base64.getUrlEncoder().withoutPadding()
                .encodeToString("https://example.com".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        when(values.get("url:{abc123}")).thenReturn(expiredValue);

        assertTrue(cache.get("abc123").isEmpty());

        verify(redis).delete("url:{abc123}");
    }

    @Test
    void cacheMissesWhenRedisIsUnavailableSoTheCallerCanUsePostgres() {
        when(values.get("url:{abc123}"))
                .thenThrow(new DataAccessResourceFailureException("Redis is unavailable"));

        assertTrue(cache.get("abc123").isEmpty());
    }
}
