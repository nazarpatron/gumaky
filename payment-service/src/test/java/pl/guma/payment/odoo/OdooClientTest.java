package pl.guma.payment.odoo;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Test OdooClient z prostym "udawanym" serwerem XML-RPC w pamięci.
 * Sprawdza, że zapytania mają poprawny format i odpowiedzi są dobrze odczytywane.
 */
class OdooClientTest {

    private HttpServer server;
    private final List<String> requests = new ArrayList<>();
    private String authResponse;
    private String objectResponse;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/xmlrpc/2/common", ex -> respond(ex, authResponse));
        server.createContext("/xmlrpc/2/object", ex -> respond(ex, objectResponse));
        server.start();
    }

    private void respond(com.sun.net.httpserver.HttpExchange ex, String body) throws IOException {
        requests.add(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "text/xml");
        ex.sendResponseHeaders(200, bytes.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(bytes);
        }
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private OdooClient client() {
        return new OdooClient("http://127.0.0.1:" + server.getAddress().getPort(), "guma", "admin", "admin");
    }

    private static String response(String value) {
        return "<?xml version='1.0'?><methodResponse><params><param><value>" + value
                + "</value></param></params></methodResponse>";
    }

    @Test
    void authenticateReturnsUid() {
        authResponse = response("<int>2</int>");

        assertEquals(2, client().authenticate());
        assertTrue(requests.getFirst().contains("<methodName>authenticate</methodName>"));
    }

    @Test
    void wrongPasswordGivesClearError() {
        authResponse = response("<boolean>0</boolean>");

        OdooException e = assertThrows(OdooException.class, () -> client().authenticate());
        assertTrue(e.getMessage().contains("Logowanie do Odoo nieudane"));
    }

    @Test
    void searchReadReadsRecords() {
        authResponse = response("<int>2</int>");
        objectResponse = response("<array><data><value><struct>"
                + "<member><name>id</name><value><int>42</int></value></member>"
                + "<member><name>name</name><value><string>S00042</string></value></member>"
                + "<member><name>amount_total</name><value><double>12400.0</double></value></member>"
                + "<member><name>x_payment_link</name><value><boolean>0</boolean></value></member>"
                + "<member><name>partner_id</name><value><array><data>"
                + "<value><int>7</int></value><value><string>Jan Kowalski</string></value>"
                + "</data></array></value></member>"
                + "</struct></value></data></array>");

        Map<String, Object> order = client().read("sale.order", 42, List.of("name", "amount_total"));

        assertEquals("S00042", OdooClient.asString(order.get("name")));
        assertEquals(12400.0, OdooClient.asDouble(order.get("amount_total")));
        assertEquals(null, OdooClient.asString(order.get("x_payment_link")));
        assertEquals(7, OdooClient.manyToOneId(order.get("partner_id")));
        // Drugie zapytanie to execute_kw na modelu sale.order
        String call = requests.get(1);
        assertTrue(call.contains("<methodName>execute_kw</methodName>"));
        assertTrue(call.contains("sale.order") && call.contains("search_read"));
    }
}
