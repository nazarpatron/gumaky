package pl.guma.payment.stripe;

import com.stripe.StripeClient;
import com.stripe.exception.StripeException;
import com.stripe.model.checkout.Session;
import com.stripe.param.checkout.SessionCreateParams;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import pl.guma.payment.messaging.OrderMessage;

/** Tworzy Stripe Checkout Session (tryb testowy) i zwraca link do płatności. */
@Service
public class StripePaymentService {

    private final StripeClient client;
    private final String successUrl;

    public StripePaymentService(@Value("${guma.stripe.secret-key}") String secretKey,
                                @Value("${guma.stripe.success-url}") String successUrl) {
        this.client = new StripeClient(secretKey);
        this.successUrl = successUrl;
    }

    public String createPaymentLink(OrderMessage msg) throws StripeException {
        SessionCreateParams params = SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.PAYMENT)
                .setSuccessUrl(successUrl)
                .setCustomerEmail(msg.email())
                .addLineItem(SessionCreateParams.LineItem.builder()
                        .setQuantity(1L)
                        .setPriceData(SessionCreateParams.LineItem.PriceData.builder()
                                .setCurrency("pln")
                                .setUnitAmount(Math.round(msg.amount() * 100))
                                .setProductData(SessionCreateParams.LineItem.PriceData.ProductData.builder()
                                        .setName("Zamówienie " + msg.orderName())
                                        .build())
                                .build())
                        .build())
                .build();

        Session session = client.v1().checkout().sessions().create(params);
        return session.getUrl();
    }
}
