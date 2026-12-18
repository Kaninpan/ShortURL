package project.shorturl.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.UUID;

@Service
public class UrlClickEventPublisher {

    private static final Logger logger = LoggerFactory.getLogger(UrlClickEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    public UrlClickEventPublisher(RabbitTemplate rabbitTemplate, ObjectMapper objectMapper) {
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
    }

    public void publish(UUID urlId, String userAgent, String referer) {
        UrlClickEvent event = new UrlClickEvent(UUID.randomUUID(), urlId, Instant.now(), userAgent, referer);
        try {
            String payload = objectMapper.writeValueAsString(event);
            rabbitTemplate.convertAndSend(
                    RabbitTopology.EXCHANGE,
                    RabbitTopology.CLICK_ROUTING_KEY,
                    payload,
                    message -> {
                        message.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                        return message;
                    });
        } catch (AmqpException | JacksonException exception) {
            logger.error("Could not publish click event {}; redirect will continue", event.eventId(), exception);
        }
    }
}
