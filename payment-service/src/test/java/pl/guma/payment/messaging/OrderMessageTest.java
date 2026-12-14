package pl.guma.payment.messaging;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrderMessageTest {

    private final ObjectMapper mapper = JsonMapper.builder().build();

    @Test
    void parsesMessageFromN8n() {
        String json = """
                {"order_id": 42, "order_name": "S00042", "amount": 12400.0, "email": "client@example.com"}
                """;
        OrderMessage msg = mapper.readValue(json, OrderMessage.class);

        assertEquals(42, msg.orderId());
        assertEquals("S00042", msg.orderName());
        assertEquals(12400.0, msg.amount().doubleValue());
        assertEquals("client@example.com", msg.email());
        assertNull(msg.paymentLink());
    }

    @Test
    void onlyOrderIdIsRequiredAndUnknownFieldsAreIgnored() {
        OrderMessage msg = mapper.readValue("{\"order_id\": 7, \"x_approval\": \"approved\"}", OrderMessage.class);

        assertEquals(7, msg.orderId());
        assertNull(msg.amount());
        assertNull(msg.email());
    }

    @Test
    void paymentLinkMessageHasLinkAndStatus() {
        OrderMessage msg = new OrderMessage(42, "S00042", 12400.0, "client@example.com", null, null)
                .withLink("https://checkout.stripe.com/abc");

        String json = mapper.writeValueAsString(msg);

        assertTrue(json.contains("\"payment_link\":\"https://checkout.stripe.com/abc\""));
        assertTrue(json.contains("\"status\":\"LINK_CREATED\""));
        assertTrue(json.contains("\"order_id\":42"));
    }

    @Test
    void emptyFieldsAreNotSent() {
        String json = mapper.writeValueAsString(new OrderMessage(1, "S00001", 10.0, null, null, null));

        assertFalse(json.contains("email"));
        assertFalse(json.contains("payment_link"));
    }
}
