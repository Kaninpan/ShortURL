package project.shorturl.service;

import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import project.shorturl.entity.ShortUrl;
import project.shorturl.entity.User;
import project.shorturl.repository.ShortUrlRepository;
import project.shorturl.repository.UrlClickRepository;
import project.shorturl.repository.UserRepository;
import project.shorturl.messaging.UrlClickEventPublisher;

import java.net.URI;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class ShortUrlService {

    private static final String CODE_CHARACTERS = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final int GENERATED_CODE_LENGTH = 8;
    private static final Set<String> RESERVED_CODES = Set.of(
            "api", "actuator", "error", "favicon.ico", "swagger-ui", "webjars", "login", "logout");

    private final ShortUrlRepository urls;
    private final UserRepository users;
    private final UrlClickRepository clicks;
    private final ShortUrlCache cache;
    private final UrlClickEventPublisher clickEvents;
    private final String baseUrl;
    private final String publicHost;
    private final SecureRandom random = new SecureRandom();

    public ShortUrlService(
            ShortUrlRepository urls,
            UserRepository users,
            UrlClickRepository clicks,
            ShortUrlCache cache,
            UrlClickEventPublisher clickEvents,
            @Value("${shorturl.base-url:http://localhost:8080}") String baseUrl) {
        this.urls = urls;
        this.users = users;
        this.clicks = clicks;
        this.cache = cache;
        this.clickEvents = clickEvents;
        URI baseUri = URI.create(baseUrl);
        if (baseUri.getHost() == null
                || !("http".equalsIgnoreCase(baseUri.getScheme()) || "https".equalsIgnoreCase(baseUri.getScheme()))
                || (baseUri.getPath() != null && !baseUri.getPath().isEmpty() && !"/".equals(baseUri.getPath()))
                || baseUri.getRawQuery() != null
                || baseUri.getRawFragment() != null
                || baseUri.getUserInfo() != null) {
            throw new IllegalArgumentException("shorturl.base-url must contain only an HTTP or HTTPS origin");
        }
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.publicHost = normalizeHost(baseUri.getHost());
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    @Transactional
    public ShortUrl create(UUID userId, String originalUrl, String requestedCode, Instant expiresAt) {
        String validatedUrl = validateUrl(originalUrl, expiresAt);

        User user = userId == null ? null : users.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        String shortCode = requestedCode == null || requestedCode.isBlank()
                ? generateUniqueCode()
                : requestedCode.trim();
        if (RESERVED_CODES.contains(shortCode.toLowerCase(Locale.ROOT))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Short code is reserved");
        }
        if (urls.existsByShortCode(shortCode)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Short code is already in use");
        }
        return urls.save(new ShortUrl(user, validatedUrl, shortCode, expiresAt));
    }

    @Transactional(readOnly = true)
    public List<ShortUrl> listForUser(UUID userId, boolean admin) {
        return admin
                ? urls.findAllByOrderByCreatedAtDesc()
                : urls.findAllByUser_IdOrderByCreatedAtDesc(userId);
    }

    @Transactional(readOnly = true)
    public ShortUrl get(UUID userId, boolean admin, UUID urlId) {
        return findAccessible(userId, admin, urlId);
    }

    @Transactional
    public ShortUrl update(
            UUID userId,
            boolean admin,
            UUID urlId,
            String originalUrl,
            String requestedCode,
            Instant expiresAt) {
        ShortUrl url = findAccessible(userId, admin, urlId);
        String validatedUrl = validateUrl(originalUrl, expiresAt);
        String shortCode = requestedCode == null || requestedCode.isBlank()
                ? url.getShortCode()
                : requestedCode.trim();
        validateShortCode(shortCode, url.getShortCode());
        String oldShortCode = url.getShortCode();
        url.update(validatedUrl, shortCode, expiresAt);
        cache.evictAfterCommit(oldShortCode, shortCode);
        return url;
    }

    @Transactional(readOnly = true)
    public long clickCount(UUID userId, boolean admin, UUID urlId) {
        ShortUrl url = findAccessible(userId, admin, urlId);
        return clicks.countByUrl_Id(url.getId());
    }

    @Transactional
    public void delete(UUID userId, boolean admin, UUID urlId) {
        ShortUrl url = findAccessible(userId, admin, urlId);
        clicks.deleteByUrl_Id(url.getId());
        urls.delete(url);
        cache.evictAfterCommit(url.getShortCode());
    }

    @Transactional
    public String resolveAndRecordClick(String shortCode, String userAgent, String referer) {
        ShortUrl url;
        String originalUrl;
        var cached = cache.get(shortCode);
        if (cached.isPresent()) {
            ShortUrlCache.CacheEntry entry = cached.get();
            if (entry.isExpired(Instant.now())) {
                throw new ResponseStatusException(HttpStatus.GONE, "Short URL has expired");
            }
            url = urls.getReferenceById(entry.id());
            originalUrl = entry.originalUrl();
        } else {
            url = urls.findByShortCode(shortCode)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Short URL not found"));
            if (url.isExpired(Instant.now())) {
                throw new ResponseStatusException(HttpStatus.GONE, "Short URL has expired");
            }
            originalUrl = url.getOriginalUrl();
            cache.put(url);
        }
        clickEvents.publish(url.getId(), userAgent, referer);
        return originalUrl;
    }

    private String generateUniqueCode() {
        String code;
        do {
            StringBuilder generated = new StringBuilder(GENERATED_CODE_LENGTH);
            for (int i = 0; i < GENERATED_CODE_LENGTH; i++) {
                generated.append(CODE_CHARACTERS.charAt(random.nextInt(CODE_CHARACTERS.length())));
            }
            code = generated.toString();
        } while (urls.existsByShortCode(code));
        return code;
    }

    private String validateUrl(String originalUrl, Instant expiresAt) {
        URI uri;
        try {
            uri = URI.create(originalUrl.trim());
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid URL");
        }
        if (uri.getHost() == null || !("http".equalsIgnoreCase(uri.getScheme())
                || "https".equalsIgnoreCase(uri.getScheme()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "URL must use http or https");
        }
        if (isSelfReferentialHost(uri.getHost())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "URL cannot point back to this service");
        }
        if (expiresAt != null && !expiresAt.isAfter(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Expiration must be in the future");
        }
        return uri.toString();
    }

    private void validateShortCode(String shortCode, String existingCode) {
        if (RESERVED_CODES.contains(shortCode.toLowerCase(Locale.ROOT))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Short code is reserved");
        }
        if (!shortCode.equals(existingCode) && urls.existsByShortCode(shortCode)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Short code is already in use");
        }
    }

    private ShortUrl findAccessible(UUID userId, boolean admin, UUID urlId) {
        return (admin ? urls.findById(urlId) : urls.findByIdAndUser_Id(urlId, userId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "URL not found"));
    }

    private boolean isSelfReferentialHost(String host) {
        String normalizedHost = normalizeHost(host);
        if (normalizedHost.equals(publicHost)
                || normalizedHost.equals("localhost")
                || normalizedHost.endsWith(".localhost")) {
            return true;
        }
        if (!normalizedHost.matches("[0-9.]+") && !normalizedHost.contains(":")) {
            return false;
        }
        try {
            InetAddress address = InetAddress.getByName(normalizedHost);
            return address.isLoopbackAddress() || address.isAnyLocalAddress();
        } catch (UnknownHostException exception) {
            return false;
        }
    }

    private String normalizeHost(String host) {
        String normalized = host.toLowerCase(Locale.ROOT);
        if (normalized.startsWith("[") && normalized.endsWith("]")) {
            normalized = normalized.substring(1, normalized.length() - 1);
        }
        return normalized.endsWith(".") ? normalized.substring(0, normalized.length() - 1) : normalized;
    }
}
