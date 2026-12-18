package project.shorturl.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import project.shorturl.entity.ShortUrl;
import project.shorturl.service.ShortUrlService;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
public class ShortUrlController {

    private final ShortUrlService urls;

    public ShortUrlController(ShortUrlService urls) {
        this.urls = urls;
    }

    @PostMapping("/api/urls")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("isAnonymous() or hasAnyRole('USER', 'ADMIN')")
    public UrlResponse create(
            @AuthenticationPrincipal Jwt principal,
            @Valid @RequestBody CreateUrlRequest request) {
        UUID userId = principal == null ? null : userId(principal);
        ShortUrl url = urls.create(userId, request.originalUrl(), request.shortCode(), request.expiresAt());
        return UrlResponse.from(url, urls.getBaseUrl());
    }

    @GetMapping("/api/urls")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public List<UrlResponse> list(@AuthenticationPrincipal Jwt principal) {
        return urls.listForUser(userId(principal), isAdmin(principal)).stream()
                .map(url -> UrlResponse.from(url, urls.getBaseUrl()))
                .toList();
    }

    @GetMapping("/api/urls/{id}")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public UrlResponse get(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        return UrlResponse.from(urls.get(userId(principal), isAdmin(principal), id), urls.getBaseUrl());
    }

    @PutMapping("/api/urls/{id}")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public UrlResponse update(
            @AuthenticationPrincipal Jwt principal,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateUrlRequest request) {
        ShortUrl url = urls.update(userId(principal), isAdmin(principal), id,
                request.originalUrl(), request.shortCode(), request.expiresAt());
        return UrlResponse.from(url, urls.getBaseUrl());
    }

    @GetMapping("/api/urls/{id}/stats")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public UrlStatsResponse stats(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        ShortUrl url = urls.get(userId(principal), isAdmin(principal), id);
        return new UrlStatsResponse(url.getId(), url.getShortCode(),
                urls.clickCount(userId(principal), isAdmin(principal), id));
    }

    @DeleteMapping("/api/urls/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public void delete(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        urls.delete(userId(principal), isAdmin(principal), id);
    }

    @GetMapping("/{shortCode}")
    public ResponseEntity<Void> redirect(
            @PathVariable String shortCode,
            @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent,
            @RequestHeader(value = HttpHeaders.REFERER, required = false) String referer) {
        String originalUrl = urls.resolveAndRecordClick(shortCode, userAgent, referer);
        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.LOCATION, originalUrl)
                .build();
    }

    public record CreateUrlRequest(
            @NotBlank @Size(max = 8192) String originalUrl,
            @Pattern(regexp = "[A-Za-z0-9_-]{3,50}") String shortCode,
            Instant expiresAt) {
    }

    public record UpdateUrlRequest(
            @NotBlank @Size(max = 8192) String originalUrl,
            @Pattern(regexp = "[A-Za-z0-9_-]{3,50}") String shortCode,
            Instant expiresAt) {
    }

    public record UrlStatsResponse(UUID id, String shortCode, long totalClicks) {
    }

    public record UrlResponse(
            UUID id,
            String originalUrl,
            String shortCode,
            String shortUrl,
            Instant expiresAt,
            Instant createdAt) {
        static UrlResponse from(ShortUrl url, String baseUrl) {
            return new UrlResponse(url.getId(), url.getOriginalUrl(), url.getShortCode(),
                    baseUrl + "/" + url.getShortCode(),
                    url.getExpiresAt(), url.getCreatedAt());
        }
    }

    private UUID userId(Jwt principal) {
        return UUID.fromString(principal.getClaimAsString("uid"));
    }

    private boolean isAdmin(Jwt principal) {
        return "ADMIN".equals(principal.getClaimAsString("role"));
    }
}
