package pl.guma.payment.report;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Raport REST o zamówieniach. TODO (B): pobierać dane z Odoo przez OdooClient. */
@RestController
@RequestMapping("/api/orders")
public class ReportController {

    @GetMapping("/report")
    public Map<String, Object> report() {
        return Map.of(
                "approved", 0,
                "rejected", 0,
                "pending", 0,
                "approvedAmount", 0.0);
    }
}
