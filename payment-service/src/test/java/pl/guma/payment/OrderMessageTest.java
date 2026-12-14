package pl.guma.payment;

import org.junit.jupiter.api.Test;
import pl.guma.payment.messaging.OrderMessage;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
        assertEquals(12400.0, msg.amount());
    }
}
