package project.shorturl.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;
import project.shorturl.entity.ShortUrl;
import project.shorturl.entity.User;
import project.shorturl.repository.ShortUrlRepository;
import project.shorturl.repository.UrlClickRepository;
import project.shorturl.repository.UserRepository;
import project.shorturl.messaging.UrlClickEventPublisher;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ShortUrlServiceTests {

    @Mock
    private ShortUrlRepository urls;

    @Mock
    private UserRepository users;

    @Mock
    private UrlClickRepository clicks;

    @Mock
    private ShortUrlCache cache;

    @Mock
    private UrlClickEventPublisher clickEvents;

    private ShortUrlService service;

    @BeforeEach
    void setUp() {
        service = new ShortUrlService(urls, users, clicks, cache, clickEvents, "http://localhost:8080");
    }

    @Test
    void createRejectsNonHttpUrls() {
        assertThrows(ResponseStatusException.class,
                () -> service.create(UUID.randomUUID(), "javascript:alert(1)", null, null));

        verifyNoInteractions(users, urls, clicks);
    }

    @Test
    void createAllowsGuestAndGeneratesShortCode() {
        when(urls.existsByShortCode(anyString())).thenReturn(false);
        when(urls.save(any(ShortUrl.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ShortUrl created = service.create(null, "https://example.com", null, null);

        assertNull(created.getUser());
        assertEquals(8, created.getShortCode().length());
        verifyNoInteractions(users);
    }

    @Test
    void createRejectsReservedAlias() {
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.create(null, "https://example.com", "api", null));

        assertEquals(400, exception.getStatusCode().value());
        verifyNoInteractions(users);
        verify(urls, never()).existsByShortCode(anyString());
    }

    @Test
    void createRejectsDestinationPointingToShortener() {
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.create(null, "http://localhost:8080/abc123", null, null));

        assertEquals(400, exception.getStatusCode().value());
        verifyNoInteractions(users, urls);
    }

    @Test
    void adminCanAccessUrlsOwnedByOtherUsers() {
        UUID urlId = UUID.randomUUID();
        ShortUrl url = new ShortUrl(new User("owner@example.com", "hash"),
                "https://example.com", "abc123", null);
        when(urls.findById(urlId)).thenReturn(Optional.of(url));

        assertEquals(url, service.get(UUID.randomUUID(), true, urlId));
        verify(urls).findById(urlId);
    }

    @Test
    void memberCannotAccessAnotherUsersUrl() {
        UUID userId = UUID.randomUUID();
        UUID urlId = UUID.randomUUID();
        when(urls.findByIdAndUser_Id(urlId, userId)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.get(userId, false, urlId));

        assertEquals(404, exception.getStatusCode().value());
    }

    @Test
    void adminCanDeleteUrlsAndTheirClickRecords() {
        UUID urlId = UUID.randomUUID();
        ShortUrl url = mock(ShortUrl.class);
        when(url.getId()).thenReturn(urlId);
        when(url.getShortCode()).thenReturn("abc123");
        when(urls.findById(urlId)).thenReturn(Optional.of(url));

        service.delete(UUID.randomUUID(), true, urlId);

        verify(clicks).deleteByUrl_Id(urlId);
        verify(urls).delete(url);
        verify(cache).evictAfterCommit("abc123");
    }

    @Test
    void updateInvalidatesBothThePreviousAndReplacementCodes() {
        UUID userId = UUID.randomUUID();
        UUID urlId = UUID.randomUUID();
        ShortUrl url = new ShortUrl(new User("owner@example.com", "hash"),
                "https://example.com", "abc123", null);
        when(urls.findByIdAndUser_Id(urlId, userId)).thenReturn(Optional.of(url));
        when(urls.existsByShortCode("new123")).thenReturn(false);

        service.update(userId, false, urlId, "https://updated.example", "new123", null);

        verify(cache).evictAfterCommit("abc123", "new123");
    }

    @Test
    void resolveRecordsClickAndReturnsDestination() {
        UUID urlId = UUID.randomUUID();
        ShortUrl url = mock(ShortUrl.class);
        when(url.getId()).thenReturn(urlId);
        when(url.getOriginalUrl()).thenReturn("https://example.com/path");
        when(urls.findByShortCode("abc123")).thenReturn(Optional.of(url));

        String destination = service.resolveAndRecordClick("abc123", "test-agent", "https://referrer.example");

        assertEquals("https://example.com/path", destination);
        verify(clickEvents).publish(urlId, "test-agent", "https://referrer.example");
        verify(clicks, never()).save(any());
        verify(cache).put(url);
    }

    @Test
    void resolveUsesCachedDestinationWithoutQueryingPostgresForTheUrl() {
        UUID urlId = UUID.randomUUID();
        ShortUrl urlReference = mock(ShortUrl.class);
        when(cache.get("abc123")).thenReturn(Optional.of(
                new ShortUrlCache.CacheEntry(urlId, "https://cached.example/path", null)));
        when(urlReference.getId()).thenReturn(urlId);
        when(urls.getReferenceById(urlId)).thenReturn(urlReference);

        String destination = service.resolveAndRecordClick("abc123", null, null);

        assertEquals("https://cached.example/path", destination);
        verify(urls, never()).findByShortCode("abc123");
        verify(clickEvents).publish(urlId, null, null);
    }

    @Test
    void resolveDoesNotRedirectAnExpiredCachedUrl() {
        when(cache.get("abc123")).thenReturn(Optional.of(
                new ShortUrlCache.CacheEntry(
                        UUID.randomUUID(), "https://expired.example", Instant.now().minusSeconds(1))));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.resolveAndRecordClick("abc123", null, null));

        assertEquals(410, exception.getStatusCode().value());
        verify(urls, never()).getReferenceById(any());
        verify(urls, never()).findByShortCode("abc123");
        verify(clicks, never()).save(any());
    }

    @Test
    void resolveRejectsExpiredUrlsWithoutRecordingClick() {
        ShortUrl url = new ShortUrl(new User("user@example.com", "hash"),
                "https://example.com", "abc123", Instant.now().minusSeconds(1));
        when(urls.findByShortCode("abc123")).thenReturn(Optional.of(url));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.resolveAndRecordClick("abc123", null, null));

        assertEquals(410, exception.getStatusCode().value());
        verify(clicks, never()).save(any());
    }
}
