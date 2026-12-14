package pl.guma.payment.odoo;

import org.apache.xmlrpc.XmlRpcException;
import org.apache.xmlrpc.client.XmlRpcClient;
import org.apache.xmlrpc.client.XmlRpcClientConfigImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.MalformedURLException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Klient Odoo przez XML-RPC (/xmlrpc/2/common i /xmlrpc/2/object).
 * Na podstawie przykładu z dokumentacji:
 * https://www.odoo.com/documentation/18.0/developer/reference/external_api.html
 *
 * Uwaga: Odoo zwraca {@code false} zamiast null dla pustych pól,
 * a pole many2one (np. partner_id) jako tablicę [id, "nazwa"].
 */
@Component
public class OdooClient {

    private static final Logger log = LoggerFactory.getLogger(OdooClient.class);

    private final String db;
    private final String user;
    private final String password;
    private final XmlRpcClient common;
    private final XmlRpcClient models;

    /** uid zalogowanego użytkownika; logujemy się przy pierwszym wywołaniu. */
    private Integer uid;

    public OdooClient(@Value("${guma.odoo.url}") String url,
                      @Value("${guma.odoo.db}") String db,
                      @Value("${guma.odoo.user}") String user,
                      @Value("${guma.odoo.password}") String password) {
        this.db = db;
        this.user = user;
        this.password = password;
        this.common = createClient(url + "/xmlrpc/2/common");
        this.models = createClient(url + "/xmlrpc/2/object");
    }

    private static XmlRpcClient createClient(String endpoint) {
        try {
            XmlRpcClientConfigImpl config = new XmlRpcClientConfigImpl();
            config.setServerURL(URI.create(endpoint).toURL());
            config.setConnectionTimeout(10_000);
            config.setReplyTimeout(30_000);
            XmlRpcClient client = new XmlRpcClient();
            client.setConfig(config);
            return client;
        } catch (MalformedURLException e) {
            throw new IllegalArgumentException("Nieprawidłowy adres Odoo: " + endpoint, e);
        }
    }

    /** Loguje się do Odoo i zwraca uid użytkownika. */
    public synchronized int authenticate() {
        try {
            Object result = common.execute("authenticate", List.of(db, user, password, Map.of()));
            // Przy złym loginie lub haśle Odoo zwraca false zamiast liczby
            if (!(result instanceof Integer id)) {
                throw new OdooException("Logowanie do Odoo nieudane (baza " + db + ", użytkownik " + user
                        + "). Sprawdź ODOO_DB, ODOO_USER i ODOO_PASSWORD w .env");
            }
            uid = id;
            log.info("Zalogowano do Odoo jako {} (uid {})", user, uid);
            return uid;
        } catch (XmlRpcException e) {
            throw new OdooException("Błąd połączenia z Odoo: " + e.getMessage(), e);
        }
    }

    /** Wywołuje dowolną metodę modelu przez execute_kw. */
    public Object execute(String model, String method, List<Object> args, Map<String, Object> kwargs) {
        int userId;
        synchronized (this) {
            userId = (uid != null) ? uid : authenticate();
        }
        try {
            return models.execute("execute_kw", List.of(db, userId, password, model, method, args, kwargs));
        } catch (XmlRpcException e) {
            throw new OdooException("Błąd Odoo przy " + model + "." + method + ": " + e.getMessage(), e);
        }
    }

    /**
     * search_read: zwraca rekordy spełniające warunek, np.
     * domain = List.of(List.of("x_approval", "=", "approved")).
     */
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> searchRead(String model, List<Object> domain, List<String> fields) {
        Object result = execute(model, "search_read", List.of(domain), Map.of("fields", fields));
        List<Map<String, Object>> records = new ArrayList<>();
        for (Object record : (Object[]) result) {
            records.add((Map<String, Object>) record);
        }
        return records;
    }

    /** Czyta jeden rekord po id. Zwraca null, jeśli nie istnieje. */
    public Map<String, Object> read(String model, int id, List<String> fields) {
        List<Map<String, Object>> records = searchRead(model, List.of(List.of("id", "=", id)), fields);
        return records.isEmpty() ? null : records.getFirst();
    }

    /** Zapisuje wartości pól w rekordzie. */
    public void write(String model, int id, Map<String, Object> values) {
        execute(model, "write", List.of(List.of(id), values), Map.of());
        log.info("Zapisano w Odoo {} #{}: {}", model, id, values.keySet());
    }

    /** Dodaje notatkę w historii (chatter) rekordu, np. zamówienia. */
    public void postNote(String model, int id, String text) {
        execute(model, "message_post", List.of(List.of(id)),
                Map.of("body", text, "message_type", "comment", "subtype_xmlid", "mail.mt_note"));
    }

    // ---- Pomocnicze metody do odczytu wartości zwracanych przez Odoo ----

    /** Tekst albo null (Odoo zwraca false dla pustego pola). */
    public static String asString(Object value) {
        return (value instanceof String s && !s.isBlank()) ? s : null;
    }

    /** Liczba albo 0.0. */
    public static double asDouble(Object value) {
        return (value instanceof Number n) ? n.doubleValue() : 0.0;
    }

    /** id z pola many2one ([id, "nazwa"]) albo null. */
    public static Integer manyToOneId(Object value) {
        if (value instanceof Object[] arr && arr.length > 0 && arr[0] instanceof Integer id) {
            return id;
        }
        return null;
    }
}
