package pl.guma.payment.messaging;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Wiadomość w kolejkach orders_approved i payment_links:
 * {"order_id": 42, "order_name": "S00042", "amount": 12400.0,
 *  "email": "client@example.com", "payment_link": "https://..."}
 */
public record OrderMessage(
        @JsonProperty("order_id") int orderId,
        @JsonProperty("order_name") String orderName,
        @JsonProperty("amount") double amount,
        @JsonProperty("email") String email,
        @JsonProperty("payment_link") String paymentLink) {

    public OrderMessage withLink(String link) {
        return new OrderMessage(orderId, orderName, amount, email, link);
    }
}
