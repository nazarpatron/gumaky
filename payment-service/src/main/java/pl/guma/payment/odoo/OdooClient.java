package pl.guma.payment.odoo;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Klient Odoo przez XML-RPC (/xmlrpc/2/common i /xmlrpc/2/object).
 * TODO (B): zaimplementować authenticate, searchRead, write według przykładu
 * https://www.odoo.com/documentation/18.0/developer/reference/external_api.html
 */
@Component
public class OdooClient {

    private final String url;
    private final String db;
    private final String user;
    private final String password;

    public OdooClient(@Value("${guma.odoo.url}") String url,
                      @Value("${guma.odoo.db}") String db,
                      @Value("${guma.odoo.user}") String user,
                      @Value("${guma.odoo.password}") String password) {
        this.url = url;
        this.db = db;
        this.user = user;
        this.password = password;
    }

    /** Zwraca uid użytkownika. */
    public int authenticate() {
        throw new UnsupportedOperationException("TODO: OdooClient.authenticate");
    }

    public List<Map<String, Object>> searchRead(String model, List<Object> domain, List<String> fields) {
        throw new UnsupportedOperationException("TODO: OdooClient.searchRead");
    }

    public void write(String model, int id, Map<String, Object> values) {
        // Zaślepka, dopóki B nie zaimplementuje XML-RPC
        System.out.printf("[OdooClient zaślepka] write %s #%d %s%n", model, id, values);
    }
}
