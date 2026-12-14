package pl.guma.payment.odoo;

/** Błąd komunikacji z Odoo (logowanie, brak pola, brak połączenia). */
public class OdooException extends RuntimeException {

    public OdooException(String message) {
        super(message);
    }

    public OdooException(String message, Throwable cause) {
        super(message, cause);
    }
}
