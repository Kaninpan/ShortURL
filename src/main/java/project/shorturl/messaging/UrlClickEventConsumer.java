package project.shorturl.messaging;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.sql.Timestamp;

@Component
public class UrlClickEventConsumer {

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public UrlClickEventConsumer(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @RabbitListener(queues = RabbitTopology.CLICK_QUEUE)
    public void consume(String payload) throws JacksonException {
        UrlClickEvent event = objectMapper.readValue(payload, UrlClickEvent.class);
        jdbc.update("""
                INSERT INTO url_clicks (id, url_id, clicked_at, user_agent, referer)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (id) DO NOTHING
                """,
                event.eventId(),
                event.urlId(),
                Timestamp.from(event.clickedAt()),
                event.userAgent(),
                event.referer());
    }
}
