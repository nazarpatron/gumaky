package pl.guma.payment.report;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReportServiceTest {

    @Test
    void countsOrdersByApprovalStatus() {
        // Tak wyglądają rekordy z Odoo: puste pole to false, a nie null
        List<Map<String, Object>> orders = List.of(
                Map.of("amount_total", 12400.0, "x_approval", "approved", "x_payment_link", "https://checkout.stripe.com/a"),
                Map.of("amount_total", 3000.5, "x_approval", "approved", "x_payment_link", false),
                Map.of("amount_total", 8000.0, "x_approval", "rejected", "x_payment_link", false),
                Map.of("amount_total", 6000.0, "x_approval", "pending", "x_payment_link", false),
                Map.of("amount_total", 100.0, "x_approval", false, "x_payment_link", false));

        Map<String, Object> report = ReportService.summarize(orders);

        assertEquals(5, report.get("total"));
        assertEquals(2, report.get("approved"));
        assertEquals(1, report.get("rejected"));
        assertEquals(1, report.get("pending"));
        assertEquals(1, report.get("draft"));
        assertEquals(1, report.get("withPaymentLink"));
        assertEquals(15400.5, report.get("approvedAmount"));
        assertEquals(8000.0, report.get("rejectedAmount"));
    }

    @Test
    void emptyOdooGivesZeros() {
        Map<String, Object> report = ReportService.summarize(List.of());

        assertEquals(0, report.get("total"));
        assertEquals(0.0, report.get("approvedAmount"));
    }
}
