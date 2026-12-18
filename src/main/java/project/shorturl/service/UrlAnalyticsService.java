package project.shorturl.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class UrlAnalyticsService {

    private static final String DAILY_CLICKS_SQL = """
            SELECT (c.clicked_at AT TIME ZONE 'UTC')::date AS click_date, COUNT(*) AS clicks
            FROM url_clicks c
            JOIN urls u ON u.id = c.url_id
            WHERE (? = TRUE OR u.user_id = ?)
              AND c.clicked_at >= ?
              AND c.clicked_at < ?
            GROUP BY click_date
            ORDER BY click_date
            """;

    private final JdbcTemplate jdbc;

    public UrlAnalyticsService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public AnalyticsResponse forUser(UUID userId, boolean admin, int days) {
        DateRange range = dateRange(days);
        Map<LocalDate, Long> counts = dailyCounts(userId, admin, range);
        List<UrlClickTotal> urls = jdbc.query("""
                SELECT u.id, u.short_code, COUNT(c.id) AS total_clicks
                FROM urls u
                LEFT JOIN url_clicks c ON c.url_id = u.id
                WHERE (? = TRUE OR u.user_id = ?)
                GROUP BY u.id, u.short_code, u.created_at
                ORDER BY total_clicks DESC, u.created_at DESC
                """,
                (result, row) -> new UrlClickTotal(
                        result.getObject("id", UUID.class),
                        result.getString("short_code"),
                        result.getLong("total_clicks")),
                admin,
                userId);

        long totalClicks = urls.stream().mapToLong(UrlClickTotal::totalClicks).sum();
        return new AnalyticsResponse(totalClicks, fillDailyCounts(counts, range), urls);
    }

    public List<DailyClick> forUrl(UUID urlId, int days) {
        DateRange range = dateRange(days);
        Map<LocalDate, Long> counts = new HashMap<>();
        jdbc.query("""
                SELECT (clicked_at AT TIME ZONE 'UTC')::date AS click_date, COUNT(*) AS clicks
                FROM url_clicks
                WHERE url_id = ? AND clicked_at >= ? AND clicked_at < ?
                GROUP BY click_date
                ORDER BY click_date
                """,
                (RowCallbackHandler) result -> counts.put(
                        result.getObject("click_date", LocalDate.class),
                        result.getLong("clicks")),
                urlId,
                Timestamp.from(range.start().atStartOfDay(ZoneOffset.UTC).toInstant()),
                Timestamp.from(range.endExclusive().atStartOfDay(ZoneOffset.UTC).toInstant()));
        return fillDailyCounts(counts, range);
    }

    private Map<LocalDate, Long> dailyCounts(UUID userId, boolean admin, DateRange range) {
        Map<LocalDate, Long> counts = new HashMap<>();
        jdbc.query(
                DAILY_CLICKS_SQL,
                (RowCallbackHandler) result -> counts.put(
                        result.getObject("click_date", LocalDate.class),
                        result.getLong("clicks")),
                admin,
                userId,
                Timestamp.from(range.start().atStartOfDay(ZoneOffset.UTC).toInstant()),
                Timestamp.from(range.endExclusive().atStartOfDay(ZoneOffset.UTC).toInstant()));
        return counts;
    }

    private List<DailyClick> fillDailyCounts(Map<LocalDate, Long> counts, DateRange range) {
        List<DailyClick> daily = new ArrayList<>(range.days());
        for (LocalDate day = range.start(); day.isBefore(range.endExclusive()); day = day.plusDays(1)) {
            daily.add(new DailyClick(day, counts.getOrDefault(day, 0L)));
        }
        return daily;
    }

    private DateRange dateRange(int days) {
        if (days < 1 || days > 90) {
            throw new IllegalArgumentException("Analytics range must be between 1 and 90 days");
        }
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        return new DateRange(today.minusDays(days - 1L), today.plusDays(1), days);
    }

    private record DateRange(LocalDate start, LocalDate endExclusive, int days) {
    }

    public record DailyClick(LocalDate date, long clicks) {
    }

    public record UrlClickTotal(UUID id, String shortCode, long totalClicks) {
    }

    public record AnalyticsResponse(
            long totalClicks,
            List<DailyClick> dailyClicks,
            List<UrlClickTotal> urls) {
    }
}
