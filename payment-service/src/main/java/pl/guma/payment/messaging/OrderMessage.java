package pl.guma.payment.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Wiadomość w kolejkach orders_approved i payment_links (opis formatu: README.md).
 *
 * orders_approved (n8n -> Java):
 * {"order_id": 42, "order_name": "S00042", "amount": 12400.0, "email": "client@example.com"}
 *
 * payment_links (Java -> n8n):
 * {"order_id": 42, "order_name": "S00042", "amount": 12400.0, "email": "client@example.com",
 *  "payment_link": "https://checkout.stripe.com/...", "status": "LINK_CREATED"}
 *
 * Wymagane jest tylko order_id. Brakujące pola serwis uzupełnia z Odoo.
 * Nieznane pola są ignorowane, puste (null) nie są wysyłane.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public record OrderMessage(
        @JsonProperty("order_id") Integer orderId,
        @JsonProperty("order_name") String orderName,
        @JsonProperty("amount") Double amount,
        @JsonProperty("email") String email,
        @JsonProperty("payment_link") String paymentLink,
        @JsonProperty("status") String status) {

    /** Status w payment_links: link do płatności został utworzony. */
    public static final String STATUS_LINK_CREATED = "LINK_CREATED";

    public OrderMessage withLink(String link) {
        return new OrderMessage(orderId, orderName, amount, email, link, STATUS_LINK_CREATED);
    }

    public OrderMessage withOrderData(String name, double total, String mail) {
        return new OrderMessage(orderId, name, total, mail, paymentLink, status);
    }
}
