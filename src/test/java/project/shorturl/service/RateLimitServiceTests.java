package project.shorturl.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RateLimitServiceTests {

    private RedisTemplate<String, String> redis;
    private RateLimitService service;

    @BeforeEach
    void setUp() {
        redis = mock();
        service = new RateLimitService(
                redis,
                2,
                Duration.ofHours(1),
                2,
                Duration.ofMinutes(15),
                2,
                Duration.ofHours(1));
    }

    @Test
    void rejectsRequestsOnceTheRedisCounterExceedsTheConfiguredLimit() {
        when(redis.execute(any(), anyList(), anyString())).thenReturn(3L);

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.checkGuestUrlCreation("127.0.0.1"));

        assertEquals(429, exception.getStatusCode().value());
    }

    @Test
    void allowsRequestsWhenRedisIsUnavailable() {
        when(redis.execute(any(), anyList(), anyString()))
                .thenThrow(new DataAccessResourceFailureException("Redis is unavailable"));

        assertDoesNotThrow(() -> service.checkGuestUrlCreation("127.0.0.1"));
    }
}
