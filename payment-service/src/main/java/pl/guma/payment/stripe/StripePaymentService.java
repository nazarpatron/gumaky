package pl.guma.payment.stripe;

import com.stripe.StripeClient;
import com.stripe.exception.StripeException;
import com.stripe.model.checkout.Session;
import com.stripe.param.checkout.SessionCreateParams;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import pl.guma.payment.messaging.OrderMessage;

/** Tworzy Stripe Checkout Session (tryb testowy) i zwraca link do płatności. */
@Service
public class StripePaymentService {

    private static final Logger log = LoggerFactory.getLogger(StripePaymentService.class);

    private final StripeClient client;
    private final String secretKey;
    private final String successUrl;
    private final String cancelUrl;

    public StripePaymentService(@Value("${guma.stripe.secret-key}") String secretKey,
                                @Value("${guma.stripe.success-url}") String successUrl,
                                @Value("${guma.stripe.cancel-url}") String cancelUrl) {
        this.client = new StripeClient(secretKey);
        this.secretKey = secretKey;
        this.successUrl = successUrl;
        this.cancelUrl = cancelUrl;
    }

    public String createPaymentLink(OrderMessage msg) throws StripeException {
        checkKey();
        if (msg.amount() == null || msg.amount() <= 0) {
            throw new IllegalArgumentException("Nieprawidłowa kwota zamówienia " + msg.orderName() + ": " + msg.amount());
        }

        SessionCreateParams.Builder params = SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.PAYMENT)
                .setSuccessUrl(successUrl)
                .setCancelUrl(cancelUrl)
                // Po tych polach w panelu Stripe widać, którego zamówienia dotyczy płatność
                .setClientReferenceId(msg.orderName())
                .putMetadata("odoo_order_id", String.valueOf(msg.orderId()))
                .putMetadata("odoo_order_name", msg.orderName())
                .addLineItem(SessionCreateParams.LineItem.builder()
                        .setQuantity(1L)
                        .setPriceData(SessionCreateParams.LineItem.PriceData.builder()
                                .setCurrency("pln")
                                // Stripe przyjmuje kwotę w groszach
                                .setUnitAmount(Math.round(msg.amount() * 100))
                                .setProductData(SessionCreateParams.LineItem.PriceData.ProductData.builder()
                                        .setName("Zamówienie " + msg.orderName())
                                        .build())
                                .build())
                        .build());
        if (msg.email() != null) {
            params.setCustomerEmail(msg.email());
        }

        Session session = client.v1().checkout().sessions().create(params.build());
        log.info("Utworzono sesję Stripe {} dla zamówienia {} ({} PLN)", session.getId(), msg.orderName(), msg.amount());
        return session.getUrl();
    }

    /** Pozwalamy tylko na klucz testowy, żeby nikt przypadkiem nie pobrał prawdziwych pieniędzy. */
    private void checkKey() {
        if (secretKey == null || !secretKey.startsWith("sk_test_") || secretKey.contains("REPLACE_ME")) {
            throw new IllegalStateException(
                    "Brak testowego klucza Stripe. Wpisz STRIPE_SECRET_KEY=sk_test_... w pliku .env");
        }
    }
}
