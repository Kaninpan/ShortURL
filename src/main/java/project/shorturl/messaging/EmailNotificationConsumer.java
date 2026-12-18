package project.shorturl.messaging;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import project.shorturl.service.AccountEmailSender;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Component
public class EmailNotificationConsumer {

    private final AccountEmailSender emailSender;
    private final ObjectMapper objectMapper;

    public EmailNotificationConsumer(AccountEmailSender emailSender, ObjectMapper objectMapper) {
        this.emailSender = emailSender;
        this.objectMapper = objectMapper;
    }

    @RabbitListener(queues = RabbitTopology.EMAIL_QUEUE)
    public void consume(String payload) throws JacksonException {
        EmailNotification notification = objectMapper.readValue(payload, EmailNotification.class);
        switch (notification.type()) {
            case VERIFY_ACCOUNT -> emailSender.sendVerification(notification.recipient(), notification.token());
            case VERIFY_EMAIL_CHANGE ->
                    emailSender.sendEmailChangeVerification(notification.recipient(), notification.token());
            case RESET_PASSWORD -> emailSender.sendPasswordReset(notification.recipient(), notification.token());
        }
    }
}
