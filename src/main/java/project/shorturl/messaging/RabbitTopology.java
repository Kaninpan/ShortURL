package project.shorturl.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.rabbit.config.RetryInterceptorBuilder;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.config.StatelessRetryOperationsInterceptor;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.retry.RepublishMessageRecoverer;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.rabbitmq.autoconfigure.SimpleRabbitListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableRabbit
public class RabbitTopology {

    public static final String EXCHANGE = "shorturl.events";
    public static final String DEAD_LETTER_EXCHANGE = "shorturl.dead-letter";
    public static final String CLICK_QUEUE = "shorturl.clicks";
    public static final String EMAIL_QUEUE = "shorturl.emails";
    public static final String DEAD_LETTER_QUEUE = "shorturl.dead-letter.queue";
    public static final String CLICK_ROUTING_KEY = "url.click";
    public static final String EMAIL_ROUTING_KEY = "email.send";
    public static final String DEAD_LETTER_ROUTING_KEY = "dead-letter";

    @Bean
    DirectExchange shortUrlExchange() {
        return new DirectExchange(EXCHANGE, true, false);
    }

    @Bean
    DirectExchange deadLetterExchange() {
        return new DirectExchange(DEAD_LETTER_EXCHANGE, true, false);
    }

    @Bean
    Queue clickQueue() {
        return QueueBuilder.durable(CLICK_QUEUE)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(DEAD_LETTER_ROUTING_KEY)
                .build();
    }

    @Bean
    Queue emailQueue() {
        return QueueBuilder.durable(EMAIL_QUEUE)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(DEAD_LETTER_ROUTING_KEY)
                .build();
    }

    @Bean
    Queue deadLetterQueue() {
        return QueueBuilder.durable(DEAD_LETTER_QUEUE).build();
    }

    @Bean
    Binding clickBinding(
            @Qualifier("clickQueue") Queue clickQueue,
            @Qualifier("shortUrlExchange") DirectExchange shortUrlExchange) {
        return BindingBuilder.bind(clickQueue).to(shortUrlExchange).with(CLICK_ROUTING_KEY);
    }

    @Bean
    Binding emailBinding(
            @Qualifier("emailQueue") Queue emailQueue,
            @Qualifier("shortUrlExchange") DirectExchange shortUrlExchange) {
        return BindingBuilder.bind(emailQueue).to(shortUrlExchange).with(EMAIL_ROUTING_KEY);
    }

    @Bean
    Binding deadLetterBinding(
            @Qualifier("deadLetterQueue") Queue deadLetterQueue,
            @Qualifier("deadLetterExchange") DirectExchange deadLetterExchange) {
        return BindingBuilder.bind(deadLetterQueue).to(deadLetterExchange).with(DEAD_LETTER_ROUTING_KEY);
    }

    @Bean
    StatelessRetryOperationsInterceptor rabbitRetryInterceptor(RabbitTemplate rabbitTemplate) {
        return RetryInterceptorBuilder.stateless()
                .maxRetries(2)
                .backOffOptions(500, 2.0, 5_000)
                .recoverer(new RepublishMessageRecoverer(
                        rabbitTemplate, DEAD_LETTER_EXCHANGE, DEAD_LETTER_ROUTING_KEY))
                .build();
    }

    @Bean
    SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            ConnectionFactory connectionFactory,
            SimpleRabbitListenerContainerFactoryConfigurer configurer,
            StatelessRetryOperationsInterceptor rabbitRetryInterceptor) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        configurer.configure(factory, connectionFactory);
        factory.setDefaultRequeueRejected(false);
        factory.setAdviceChain(rabbitRetryInterceptor);
        return factory;
    }
}
