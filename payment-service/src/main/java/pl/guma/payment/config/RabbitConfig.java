package pl.guma.payment.config;

import org.springframework.amqp.core.Queue;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Tworzy kolejki w RabbitMQ przy starcie, jeśli jeszcze nie istnieją. */
@Configuration
public class RabbitConfig {

    @Bean
    public Queue ordersApprovedQueue(@Value("${guma.queues.orders-approved}") String name) {
        return new Queue(name, true);
    }

    @Bean
    public Queue paymentLinksQueue(@Value("${guma.queues.payment-links}") String name) {
        return new Queue(name, true);
    }
}
