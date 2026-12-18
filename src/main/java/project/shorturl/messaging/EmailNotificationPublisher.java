package project.shorturl.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class EmailNotificationPublisher {

    private static final Logger logger = LoggerFactory.getLogger(EmailNotificationPublisher.class);

    private final ApplicationEventPublisher events;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    public EmailNotificationPublisher(
            ApplicationEventPublisher events,
            RabbitTemplate rabbitTemplate,
            ObjectMapper objectMapper) {
        this.events = events;
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
    }

    public void sendVerification(String email, String token) {
        events.publishEvent(new EmailNotification(EmailNotification.Type.VERIFY_ACCOUNT, email, token));
    }

    public void sendEmailChangeVerification(String email, String token) {
        events.publishEvent(new EmailNotification(EmailNotification.Type.VERIFY_EMAIL_CHANGE, email, token));
    }

    public void sendPasswordReset(String email, String token) {
        events.publishEvent(new EmailNotification(EmailNotification.Type.RESET_PASSWORD, email, token));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void enqueueAfterCommit(EmailNotification notification) {
        try {
            String payload = objectMapper.writeValueAsString(notification);
            rabbitTemplate.convertAndSend(
                    RabbitTopology.EXCHANGE,
                    RabbitTopology.EMAIL_ROUTING_KEY,
                    payload,
                    message -> {
                        message.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                        return message;
                    });
        } catch (AmqpException | JacksonException exception) {
            logger.error("Could not enqueue {} email for {}", notification.type(), notification.recipient(), exception);
        }
    }
}
