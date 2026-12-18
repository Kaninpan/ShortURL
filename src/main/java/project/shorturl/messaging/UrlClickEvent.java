package project.shorturl.messaging;

import java.time.Instant;
import java.util.UUID;

public record UrlClickEvent(
        UUID eventId,
        UUID urlId,
        Instant clickedAt,
        String userAgent,
        String referer) {
}
