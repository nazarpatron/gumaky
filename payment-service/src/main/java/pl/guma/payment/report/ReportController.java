package pl.guma.payment.report;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pl.guma.payment.odoo.OdooException;

import java.util.Map;

/** Raport REST o zamówieniach: GET /api/orders/report (dane z Odoo). */
@RestController
@RequestMapping("/api/orders")
public class ReportController {

    private static final Logger log = LoggerFactory.getLogger(ReportController.class);

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/report")
    public ResponseEntity<Map<String, Object>> report() {
        try {
            return ResponseEntity.ok(reportService.buildReport());
        } catch (OdooException e) {
            log.error("Nie udało się pobrać raportu z Odoo: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("error", "Brak danych z Odoo: " + e.getMessage()));
        }
    }
}
