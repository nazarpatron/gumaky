package pl.guma.payment.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import pl.guma.payment.odoo.OdooClient;
import pl.guma.payment.stripe.StripePaymentService;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

/** Nasłuchuje orders_approved: Stripe -> zapis w Odoo -> payment_links. */
@Component
public class OrderApprovedListener {

    private static final Logger log = LoggerFactory.getLogger(OrderApprovedListener.class);

    private final ObjectMapper mapper;
    private final StripePaymentService stripe;
    private final OdooClient odoo;
    private final RabbitTemplate rabbit;
    private final String paymentLinksQueue;

    public OrderApprovedListener(ObjectMapper mapper,
                                 StripePaymentService stripe,
                                 OdooClient odoo,
                                 RabbitTemplate rabbit,
                                 @Value("${guma.queues.payment-links}") String paymentLinksQueue) {
        this.mapper = mapper;
        this.stripe = stripe;
        this.odoo = odoo;
        this.rabbit = rabbit;
        this.paymentLinksQueue = paymentLinksQueue;
    }

    // Przyjmujemy String, bo n8n wysyła JSON jako zwykły tekst
    @RabbitListener(queues = "${guma.queues.orders-approved}")
    public void onOrderApproved(String body) throws Exception {
        OrderMessage msg = mapper.readValue(body, OrderMessage.class);
        log.info("Otrzymano zatwierdzone zamówienie {}", msg.orderName());

        String link = stripe.createPaymentLink(msg);
        odoo.write("sale.order", msg.orderId(), Map.of("x_payment_link", link));

        rabbit.convertAndSend(paymentLinksQueue, mapper.writeValueAsString(msg.withLink(link)));
        log.info("Link do płatności dla {} wysłano do {}", msg.orderName(), paymentLinksQueue);
    }
}
