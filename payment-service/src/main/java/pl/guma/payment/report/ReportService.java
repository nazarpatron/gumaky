package pl.guma.payment.report;

import org.springframework.stereotype.Service;
import pl.guma.payment.odoo.OdooClient;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Liczy raport zamówień na podstawie danych z Odoo. */
@Service
public class ReportService {

    private final OdooClient odoo;

    public ReportService(OdooClient odoo) {
        this.odoo = odoo;
    }

    public Map<String, Object> buildReport() {
        // Pomijamy zamówienia anulowane w Odoo
        List<Map<String, Object>> orders = odoo.searchRead("sale.order",
                List.of(List.of("state", "!=", "cancel")),
                List.of("name", "amount_total", "x_approval", "x_payment_link"));
        return summarize(orders);
    }

    /** Sama logika liczenia, osobno, żeby łatwo ją przetestować bez Odoo. */
    static Map<String, Object> summarize(List<Map<String, Object>> orders) {
        int draft = 0, pending = 0, approved = 0, rejected = 0, withLink = 0;
        double approvedAmount = 0.0, rejectedAmount = 0.0;

        for (Map<String, Object> order : orders) {
            String approval = OdooClient.asString(order.get("x_approval"));
            double amount = OdooClient.asDouble(order.get("amount_total"));
            switch (approval == null ? "draft" : approval) {
                // "manager" = n8n czeka na decyzję kierownika, liczymy jako oczekujące
                case "pending", "manager" -> pending++;
                case "approved" -> {
                    approved++;
                    approvedAmount += amount;
                }
                case "rejected" -> {
                    rejected++;
                    rejectedAmount += amount;
                }
                default -> draft++;
            }
            if (OdooClient.asString(order.get("x_payment_link")) != null) {
                withLink++;
            }
        }

        Map<String, Object> report = new LinkedHashMap<>();
        report.put("total", orders.size());
        report.put("draft", draft);
        report.put("pending", pending);
        report.put("approved", approved);
        report.put("rejected", rejected);
        report.put("withPaymentLink", withLink);
        report.put("approvedAmount", round(approvedAmount));
        report.put("rejectedAmount", round(rejectedAmount));
        report.put("currency", "PLN");
        return report;
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }
}
