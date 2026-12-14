package pl.guma.payment.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import pl.guma.payment.odoo.OdooClient;
import pl.guma.payment.stripe.StripePaymentService;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;

/**
 * Nasłuchuje orders_approved:
 * dane z Odoo -> link Stripe -> zapis w Odoo -> wiadomość do payment_links.
 */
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

    // Przyjmujemy String, bo n8n wysyła JSON jako zwykły tekst.
    // Wszystkie błędy łapiemy i logujemy: inaczej RabbitMQ oddawałby wiadomość
    // w nieskończoność, a my tworzylibyśmy kolejne sesje Stripe.
    @RabbitListener(queues = "${guma.queues.orders-approved}")
    public void onOrderApproved(String body) {
        OrderMessage msg;
        try {
            msg = mapper.readValue(body, OrderMessage.class);
        } catch (JacksonException e) {
            log.error("Pominięto wiadomość, to nie jest poprawny JSON: {}", body);
            return;
        }
        if (msg.orderId() == null) {
            log.error("Pominięto wiadomość bez order_id: {}", body);
            return;
        }
        log.info("Otrzymano zatwierdzone zamówienie id={} ({})", msg.orderId(), msg.orderName());

        try {
            process(msg);
        } catch (Exception e) {
            log.error("Nie udało się utworzyć płatności dla zamówienia id={}: {}", msg.orderId(), e.getMessage(), e);
            addNote(msg.orderId(), "Serwis płatności: błąd tworzenia linku do płatności: " + e.getMessage());
        }
    }

    private void process(OrderMessage msg) throws Exception {
        Map<String, Object> order = odoo.read("sale.order", msg.orderId(),
                List.of("name", "amount_total", "partner_id", "x_payment_link"));
        if (order == null) {
            log.error("Zamówienie id={} nie istnieje w Odoo, pomijam", msg.orderId());
            return;
        }

        // Jeśli n8n wyśle to samo zamówienie drugi raz, nie tworzymy drugiego linku
        String existingLink = OdooClient.asString(order.get("x_payment_link"));
        if (existingLink != null) {
            log.warn("Zamówienie {} ma już link do płatności, pomijam", order.get("name"));
            return;
        }

        OrderMessage full = fillFromOdoo(msg, order);
        String link = stripe.createPaymentLink(full);

        odoo.write("sale.order", full.orderId(), Map.of("x_payment_link", link));
        addNote(full.orderId(), "Serwis płatności: utworzono link do płatności Stripe: " + link);

        rabbit.convertAndSend(paymentLinksQueue, mapper.writeValueAsString(full.withLink(link)));
        log.info("Link do płatności dla {} wysłano do kolejki {}", full.orderName(), paymentLinksQueue);
    }

    /** Nazwa i kwota zawsze z Odoo (to jest źródło prawdy), e-mail z wiadomości albo z klienta w Odoo. */
    OrderMessage fillFromOdoo(OrderMessage msg, Map<String, Object> order) {
        String name = OdooClient.asString(order.get("name"));
        double total = OdooClient.asDouble(order.get("amount_total"));
        if (msg.amount() != null && Math.abs(msg.amount() - total) > 0.01) {
            log.warn("Kwota w wiadomości ({}) różni się od kwoty w Odoo ({}), używam kwoty z Odoo", msg.amount(), total);
        }

        String email = msg.email();
        if (email == null || email.isBlank()) {
            Integer partnerId = OdooClient.manyToOneId(order.get("partner_id"));
            if (partnerId != null) {
                Map<String, Object> partner = odoo.read("res.partner", partnerId, List.of("email"));
                email = (partner != null) ? OdooClient.asString(partner.get("email")) : null;
            }
        }
        return msg.withOrderData(name != null ? name : msg.orderName(), total, email);
    }

    /** Notatka w Odoo jest tylko dodatkiem, więc jej błąd nie przerywa obsługi. */
    private void addNote(int orderId, String text) {
        try {
            odoo.postNote("sale.order", orderId, text);
        } catch (Exception e) {
            log.warn("Nie udało się dodać notatki w Odoo do zamówienia id={}: {}", orderId, e.getMessage());
        }
    }
}
