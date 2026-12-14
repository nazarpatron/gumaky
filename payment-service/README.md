# Serwis płatności (payment-service)

Java 21 + Spring Boot. Co robi:

1. Nasłuchuje kolejki RabbitMQ `orders_approved` (wiadomości wysyła n8n po zatwierdzeniu zamówienia).
2. Czyta zamówienie z Odoo przez XML-RPC (`sale.order`: numer, kwota, klient).
3. Tworzy w Stripe (tryb testowy) sesję Checkout w PLN i dostaje link do płatności.
4. Zapisuje link w Odoo w polu `x_payment_link` i dodaje notatkę w historii zamówienia.
5. Wysyła wiadomość do kolejki `payment_links`, z której n8n wysyła klientowi e-mail.
6. Udostępnia raport REST `GET /api/orders/report` liczony z danych Odoo.

## Kolejki i format wiadomości

Obie kolejki są trwałe (durable) i tworzone przy starcie serwisu. Wiadomość to zwykły tekst JSON (UTF-8).

### `orders_approved` (n8n → Java)

```json
{"order_id": 42, "order_name": "S00042", "amount": 12400.0, "email": "client@example.com"}
```

| Pole | Typ | Wymagane | Opis |
|---|---|---|---|
| `order_id` | liczba | **tak** | `id` rekordu `sale.order` w Odoo |
| `order_name` | tekst | nie | numer zamówienia, np. `S00042` |
| `amount` | liczba | nie | kwota brutto w PLN |
| `email` | tekst | nie | e-mail klienta; jeśli brak, serwis bierze e-mail klienta (`partner_id`) z Odoo |

Numer i kwotę serwis i tak bierze z Odoo (Odoo jest źródłem prawdy), więc wystarczy wysłać samo `order_id`.
Inne pola są ignorowane.

### `payment_links` (Java → n8n)

Wysyłana tylko wtedy, gdy link został utworzony:

```json
{"order_id": 42, "order_name": "S00042", "amount": 12400.0, "email": "client@example.com",
 "payment_link": "https://checkout.stripe.com/c/pay/cs_test_...", "status": "LINK_CREATED"}
```

| Pole | Typ | Opis |
|---|---|---|
| `order_id` | liczba | `id` zamówienia w Odoo |
| `order_name` | tekst | numer zamówienia z Odoo |
| `amount` | liczba | kwota z Odoo (`amount_total`) w PLN |
| `email` | tekst | e-mail klienta (może go nie być, jeśli klient w Odoo nie ma e-maila) |
| `payment_link` | tekst | link do strony płatności Stripe |
| `status` | tekst | zawsze `LINK_CREATED` |

### Co się dzieje przy błędach

- Niepoprawny JSON albo brak `order_id`: wiadomość jest pomijana, błąd w logach.
- Zamówienie ma już `x_payment_link`: nic nie robimy (n8n może wysłać to samo zamówienie dwa razy, a nie chcemy dwóch płatności).
- Błąd Stripe lub Odoo: nic nie trafia do `payment_links`, błąd jest w logach i w notatce w historii zamówienia w Odoo.
  Wiadomość nie wraca do kolejki (inaczej serwis próbowałby w kółko). Żeby spróbować ponownie, wystarczy wysłać wiadomość jeszcze raz.

## Pola w Odoo

Na modelu `sale.order` (dodane w trybie deweloperskim):

| Pole | Typ | Wartości techniczne |
|---|---|---|
| `x_approval` | Selection | `draft`, `pending`, `manager` (czeka na kierownika, ustawia n8n), `approved`, `rejected` |
| `x_payment_link` | Char | link Stripe, zapisuje serwis Java |

## Raport `GET /api/orders/report`

http://localhost:8080/api/orders/report, liczony z zamówień w Odoo (bez anulowanych):

```json
{"total": 5, "draft": 1, "pending": 1, "approved": 2, "rejected": 1,
 "withPaymentLink": 1, "approvedAmount": 15400.5, "rejectedAmount": 8000.0, "currency": "PLN"}
```

`pending` liczy razem `pending` i `manager`. Puste `x_approval` liczy się jako `draft`.
Gdy Odoo nie odpowiada, serwis zwraca HTTP 503 i `{"error": "..."}`.

## Konfiguracja

Zmienne środowiskowe (z pliku `.env`, wartości domyślne w `application.yml`):

| Zmienna | Domyślnie | Opis |
|---|---|---|
| `ODOO_URL` | `http://localhost:8069` | w Dockerze `http://odoo:8069` |
| `ODOO_DB`, `ODOO_USER`, `ODOO_PASSWORD` | `guma`, `admin`, `admin` | logowanie do Odoo |
| `RABBITMQ_HOST`, `RABBITMQ_USER`, `RABBITMQ_PASSWORD` | `localhost`, `guma`, `guma` | RabbitMQ |
| `STRIPE_SECRET_KEY` | brak | **tylko** klucz testowy `sk_test_...`; inny klucz serwis odrzuci |
| `STRIPE_SUCCESS_URL`, `STRIPE_CANCEL_URL` | `https://example.com/...` | dokąd Stripe przekierowuje po płatności |

## Testy

```bash
cd payment-service
mvn package        # kompilacja + testy jednostkowe
```

Testy nie potrzebują Odoo, RabbitMQ ani Stripe:

- `OrderMessageTest`: odczyt i zapis JSON z kolejek,
- `OrderApprovedListenerTest`: cały przepływ z atrapami (Mockito), także błędy i podwójna wiadomość,
- `OdooClientTest`: XML-RPC z udawanym serwerem Odoo w pamięci,
- `ReportServiceTest`: liczenie raportu.

## Test ręczny (wszystko w Dockerze)

1. W Odoo utworzyć zamówienie dla klienta z e-mailem, zapamiętać jego `id` (widać w adresie strony, np. `.../sale.order/5`).
2. W RabbitMQ (http://localhost:15672 → Queues → `orders_approved` → Publish message) wysłać `{"order_id": 5}`.
3. Logi serwisu: `docker compose logs -f payment-service`.
4. W Odoo w zamówieniu powinien pojawić się link, a w kolejce `payment_links` wiadomość.
5. Otworzyć link i zapłacić kartą testową `4242 4242 4242 4242` (dowolna przyszła data i CVC).
