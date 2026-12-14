package pl.guma.payment.messaging;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import pl.guma.payment.odoo.OdooClient;
import pl.guma.payment.stripe.StripePaymentService;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Test przepływu bez prawdziwego Odoo, Stripe i RabbitMQ (zamiast nich są atrapy Mockito). */
class OrderApprovedListenerTest {

    private static final String LINK = "https://checkout.stripe.com/c/pay/test_123";

    private final ObjectMapper mapper = JsonMapper.builder().build();
    private StripePaymentService stripe;
    private OdooClient odoo;
    private RabbitTemplate rabbit;
    private OrderApprovedListener listener;

    @BeforeEach
    void setUp() {
        stripe = mock(StripePaymentService.class);
        odoo = mock(OdooClient.class);
        rabbit = mock(RabbitTemplate.class);
        listener = new OrderApprovedListener(mapper, stripe, odoo, rabbit, "payment_links");
    }

    private void odooReturnsOrder(Object paymentLink) {
        Map<String, Object> order = new HashMap<>();
        order.put("name", "S00042");
        order.put("amount_total", 12400.0);
        order.put("partner_id", new Object[]{7, "Jan Kowalski"});
        order.put("x_payment_link", paymentLink);
        when(odoo.read(eq("sale.order"), eq(42), any())).thenReturn(order);
    }

    @Test
    void createsLinkSavesItInOdooAndPublishesMessage() throws Exception {
        odooReturnsOrder(false);
        when(stripe.createPaymentLink(any())).thenReturn(LINK);

        listener.onOrderApproved("{\"order_id\": 42, \"email\": \"client@example.com\"}");

        verify(odoo).write("sale.order", 42, Map.of("x_payment_link", LINK));
        ArgumentCaptor<String> sent = ArgumentCaptor.forClass(String.class);
        verify(rabbit).convertAndSend(eq("payment_links"), sent.capture());

        OrderMessage out = mapper.readValue(sent.getValue(), OrderMessage.class);
        assertEquals(42, out.orderId());
        assertEquals("S00042", out.orderName());       // uzupełnione z Odoo
        assertEquals(12400.0, out.amount().doubleValue());
        assertEquals("client@example.com", out.email());
        assertEquals(LINK, out.paymentLink());
        assertEquals("LINK_CREATED", out.status());
    }

    @Test
    void takesEmailFromCustomerInOdooWhenMissing() throws Exception {
        odooReturnsOrder(false);
        when(odoo.read(eq("res.partner"), eq(7), any())).thenReturn(Map.of("email", "jan@example.com"));
        when(stripe.createPaymentLink(any())).thenReturn(LINK);

        listener.onOrderApproved("{\"order_id\": 42}");

        ArgumentCaptor<OrderMessage> toStripe = ArgumentCaptor.forClass(OrderMessage.class);
        verify(stripe).createPaymentLink(toStripe.capture());
        assertEquals("jan@example.com", toStripe.getValue().email());
    }

    @Test
    void doesNotCreateSecondLink() throws Exception {
        odooReturnsOrder(LINK);

        listener.onOrderApproved("{\"order_id\": 42}");

        verify(stripe, never()).createPaymentLink(any());
        verify(rabbit, never()).convertAndSend(anyString(), any(Object.class));
    }

    @Test
    void stripeErrorPublishesNothingAndAddsNote() throws Exception {
        odooReturnsOrder(false);
        when(stripe.createPaymentLink(any())).thenThrow(new IllegalStateException("Brak testowego klucza Stripe"));

        listener.onOrderApproved("{\"order_id\": 42}");

        verify(odoo, never()).write(anyString(), anyInt(), any());
        verify(rabbit, never()).convertAndSend(anyString(), any(Object.class));
        verify(odoo).postNote(eq("sale.order"), eq(42), any());
    }

    @Test
    void ignoresInvalidJson() throws Exception {
        listener.onOrderApproved("to nie jest json");

        verify(stripe, never()).createPaymentLink(any());
    }
}
