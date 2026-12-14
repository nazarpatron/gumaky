# Guma ERP

Projekt studencki: system ERP dla fikcyjnego sklepu z oponami **Guma** na Odoo 18 + RabbitMQ + mikroserwis w Javie + n8n.

Proces: sprzedawca tworzy zamówienie w Odoo → n8n je zatwierdza (albo pyta kierownika) → wiadomość trafia do RabbitMQ → serwis Java tworzy link do płatności w Stripe (tryb testowy) i zapisuje go w Odoo → n8n wysyła klientowi e-mail.

## Struktura

| Folder / plik | Co zawiera |
|---|---|
| `docker-compose.yml` | Wszystkie usługi: Postgres, Odoo, RabbitMQ, n8n, Mailpit, serwis Java |
| `payment-service/` | Java 21 + Spring Boot: nasłuchuje `orders_approved`, Stripe, zapis w Odoo, raport REST |
| `n8n/` | Workflow n8n (JSON) i instrukcja importu: [`n8n/README.md`](n8n/README.md) |
| `n8n/workflows/` | Workflow wyeksportowane z n8n (JSON) |
| `odoo-dane/` | Dane firmy Guma (CSV do importu) i instrukcja konfiguracji Odoo, w tym własne pola |
| `addons/` | Własne moduły Odoo (na razie puste, pola dodajemy w trybie deweloperskim) |
| `odoo-backup/` | Kopia zapasowa bazy Odoo (plików zip nie commitujemy) |
| `.env.example` | Szablon zmiennych środowiskowych |

## Jak uruchomić

Potrzebny jest Docker Desktop (albo Docker + Docker Compose).

```bash
git clone https://github.com/nazarpatron/gumaky.git
cd gumaky
cp .env.example .env        # w Windows: copy .env.example .env
# otworzyć .env i wpisać swój testowy klucz Stripe (sk_test_...)
docker compose up -d --build
```

Pierwsze uruchomienie trwa kilka minut (pobieranie obrazów i budowanie serwisu Java).

| Co | Adres | Login |
|---|---|---|
| Odoo | http://localhost:8069 | tworzony przy pierwszym wejściu |
| RabbitMQ | http://localhost:15672 | z `.env` (domyślnie `guma` / `guma`) |
| n8n | http://localhost:5678 | tworzony przy pierwszym wejściu |
| Mailpit (poczta) | http://localhost:8025 | bez logowania |
| Serwis Java | http://localhost:8080/api/orders/report | — |

Zatrzymanie: `docker compose down`. Usunięcie także wszystkich danych: `docker compose down -v`.

## Konfiguracja po pierwszym uruchomieniu

1. **Odoo**: utworzyć bazę o nazwie jak `ODOO_DB` w `.env` (domyślnie `guma`), login i hasło jak `ODOO_USER` / `ODOO_PASSWORD`, język polski, kraj Polska, bez danych demo. Potem aplikacje, dane firmy, użytkownicy i pola `x_approval` / `x_payment_link` według [odoo-dane/README.md](odoo-dane/README.md).
2. **n8n → RabbitMQ**: host `rabbitmq`, port `5672`, login/hasło z `.env`.
3. **n8n → Odoo**: URL `http://odoo:8069`.
4. **n8n → poczta (SMTP)**: host `mailpit`, port `1025`, bez SSL i bez hasła.

Wewnątrz Dockera usługi łączą się ze sobą po nazwie (`odoo`, `rabbitmq`, `mailpit`), a nie przez `localhost`.

## Serwis Java osobno (do developmentu)

Potrzebne są Java 21 i Maven. Pozostałe usługi mogą działać w Dockerze:

```bash
docker compose up -d db odoo rabbitmq
cd payment-service
mvn spring-boot:run
```

Bez zmiennych środowiskowych serwis bierze wartości domyślne z `application.yml` (localhost). Klucz Stripe można podać tak: `STRIPE_SECRET_KEY=sk_test_... mvn spring-boot:run`.

Test bez n8n: w RabbitMQ (Queues → `orders_approved` → Publish message) wysłać `{"order_id": 1}` (id istniejącego zamówienia w Odoo).

## Format wiadomości

Kolejki `orders_approved` (n8n → Java) i `payment_links` (Java → n8n), prosty JSON:

```json
{"order_id": 42, "order_name": "S00042", "amount": 12400.0, "email": "client@example.com", "payment_link": "https://checkout.stripe.com/...", "status": "LINK_CREATED"}
```

Dokładny opis pól, obsługa błędów i raport REST: [payment-service/README.md](payment-service/README.md).

## Do zrobienia

- [x] `OdooClient`: XML-RPC `authenticate`, `searchRead`, `write`
- [x] `/api/orders/report`: dane z Odoo
- [ ] Pola `x_approval` i `x_payment_link` w Odoo
- [ ] Workflow w n8n i ich eksport do `n8n/workflows/`

**Nigdy nie commitujcie pliku `.env` ani prawdziwych kluczy Stripe.** Używajcie tylko klucza testowego `sk_test_...`.
