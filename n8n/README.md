# n8n: proces zatwierdzania zamówień

W tym folderze są dwa workflow n8n (punkt 4 zadania: automatyzacja procesu biznesowego) i gotowe dane logowania do usług z `docker-compose.yml`.

| Plik | Co robi |
|---|---|
| `workflows/zatwierdzanie-zamowien.json` | **Guma: zatwierdzanie zamówień**. Co minutę sprawdza Odoo, zatwierdza zamówienie automatycznie albo pyta kierownika e-mailem, wysyła zatwierdzone zamówienie do kolejki `orders_approved` |
| `workflows/link-do-platnosci.json` | **Guma: link do płatności dla klienta**. Odbiera wiadomość z kolejki `payment_links` (od serwisu Java) i wysyła klientowi e-mail z linkiem do Stripe |
| `workflows/credentials/dane-logowania.json` | Dane logowania n8n do Odoo, RabbitMQ i Mailpit (wartości domyślne z `.env.example`) |

## Jak działa proces

```
Sprzedawca w Odoo: pole "Zatwierdzenie" = "Do zatwierdzenia"
        │
        ▼  (n8n, co minutę, jedno zamówienie na raz)
Kwota > 5000 PLN? ──nie──► Odoo: "Zatwierdzone" ─────────────────────────┐
        │ tak                                                            │
        ▼                                                                ▼
Odoo: "Czeka na kierownika"                                   RabbitMQ: orders_approved
        │                                                                │
        ▼                                                                ▼
E-mail do kierownika (Mailpit) z przyciskami               Serwis Java: Stripe + zapis
"Zatwierdź" / "Odrzuć"                                     linku w Odoo
        │                                                                │
   Zatwierdź ──► Odoo: "Zatwierdzone" ──► (jak wyżej)                     ▼
   Odrzuć ─────► Odoo: "Odrzucone" (koniec)                 RabbitMQ: payment_links
                                                                         │
                                                                         ▼
                                                          n8n: e-mail do klienta z linkiem
```

Status *Czeka na kierownika* jest potrzebny, żeby n8n przy następnym sprawdzeniu (za minutę) nie wysłał drugiego e-maila w sprawie tego samego zamówienia.

### Format wiadomości

Do `orders_approved` (n8n → Java):

```json
{"order_id": 2, "order_name": "S00002", "amount": 13800, "email": "nowak@example.com"}
```

Z `payment_links` (Java → n8n) workflow używa pól `email`, `order_name`, `amount`, `payment_link`. Pełny opis formatu jest w `payment-service/README.md`.

## Krok 1. Pola w Odoo

Workflow potrzebuje dwóch własnych pól w modelu `sale.order` (Ustawienia → włączyć tryb deweloperski → Techniczne → Pola → Nowy):

**`x_approval`**, typ *Selection*, etykieta „Zatwierdzenie”. Wartości (klucz musi być dokładnie taki):

| Klucz | Etykieta |
|---|---|
| `draft` | Szkic |
| `pending` | Do zatwierdzenia |
| `manager` | Czeka na kierownika |
| `approved` | Zatwierdzone |
| `rejected` | Odrzucone |

**`x_payment_link`**, typ *Char*, etykieta „Link do płatności” (zapisuje go serwis Java).

Oba pola trzeba dodać do formularza zamówienia (widok dziedziczący `sale.order.form`), żeby sprzedawca mógł ustawić status. Klienci muszą mieć wpisany e-mail, bo na niego idzie link do płatności.

## Krok 2. Import do n8n

Wszystkie usługi muszą działać (`docker compose up -d`). Folder `n8n/workflows` jest podmontowany w kontenerze n8n jako `/workflows`, więc import to dwie komendy w katalogu projektu:

```bash
docker compose exec n8n n8n import:credentials --input=/workflows/credentials/dane-logowania.json
docker compose exec n8n n8n import:workflow --separate --input=/workflows
docker compose restart n8n
```

Pierwsza komenda dodaje dane logowania, druga oba workflow. Jeśli konto w n8n nie było jeszcze założone, załóż je teraz na http://localhost:5678 (workflow i dane logowania pojawią się na tym koncie).

Można też zaimportować ręcznie: w n8n *Create workflow* → menu `...` → *Import from File* i wybrać plik JSON. Wtedy dane logowania trzeba utworzyć samemu (krok 3) i wybrać je w każdym węźle.

## Krok 3. Sprawdzenie danych logowania

W n8n: menu po lewej → *Credentials*. Po imporcie są tam trzy pozycje:

| Nazwa | Typ | Ustawienia |
|---|---|---|
| Odoo Guma | Odoo API | URL `http://odoo:8069`, baza `guma`, użytkownik `admin`, hasło `admin` |
| RabbitMQ Guma | RabbitMQ | host `rabbitmq`, port `5672`, użytkownik `guma`, hasło `guma`, vhost `/` |
| Mailpit SMTP | SMTP | host `mailpit`, port `1025`, bez użytkownika i hasła, SSL/TLS wyłączone, *Disable STARTTLS* włączone |

Jeśli w `.env` są inne wartości (`ODOO_DB`, `ODOO_USER`, `ODOO_PASSWORD`, `RABBITMQ_USER`, `RABBITMQ_PASSWORD`), trzeba je tu poprawić. Przycisk *Test* przy każdej pozycji sprawdza połączenie.

Adresy kierownika i sklepu (`kierownik@guma.pl`, `sklep@guma.pl`, `system@guma.pl`) są wpisane w węzłach e-mail i można je zmienić. Mailpit przyjmuje każdy adres.

## Krok 4. Włączenie workflow

Otworzyć każdy workflow i kliknąć **Publish** w prawym górnym rogu (w starszych wersjach n8n jest to przełącznik *Active*). Od tej chwili:

- „Guma: zatwierdzanie zamówień” uruchamia się co minutę,
- „Guma: link do płatności dla klienta” czeka na wiadomości w kolejce `payment_links`.

Kolejka `orders_approved` jest tworzona przez serwis Java przy starcie, więc `payment-service` musi działać (patrz „Problemy” niżej).

## Krok 5. Test

1. W Odoo utworzyć zamówienie na mniej niż 5000 PLN i ustawić „Zatwierdzenie” = *Do zatwierdzenia*. Po minucie status zmienia się na *Zatwierdzone*, a w RabbitMQ (http://localhost:15672) przez kolejkę `orders_approved` przechodzi wiadomość.
2. Utworzyć zamówienie na ponad 5000 PLN i ustawić *Do zatwierdzenia*. Po minucie status to *Czeka na kierownika*, a w Mailpit (http://localhost:8025) jest e-mail „Zatwierdź zamówienie S0000X”. Kliknąć **Zatwierdź**: status zmienia się na *Zatwierdzone*.
3. Kolejne duże zamówienie: kliknąć **Odrzuć**. Status zmienia się na *Odrzucone* i nic nie trafia do kolejki.
4. Gdy serwis Java utworzy link w Stripe, w Mailpit pojawia się e-mail do klienta „Guma: płatność za zamówienie …” z przyciskiem *Zapłać teraz*.

Wykonania widać w n8n w zakładce *Executions* każdego workflow. Wykonanie czekające na decyzję kierownika ma status *Waiting*.

Test drugiego workflow bez serwisu Java: RabbitMQ → Queues → `payment_links` → *Publish message*, treść:

```json
{"order_id": 1, "order_name": "S00001", "amount": 1840.0, "email": "jan@example.com", "payment_link": "https://checkout.stripe.com/test"}
```

## Problemy

- **`NOT_FOUND - no queue 'orders_approved'`** w wykonaniu workflow: serwis Java jeszcze nie wystartował (to on tworzy kolejkę). Uruchomić `docker compose up -d payment-service` albo dodać kolejkę ręcznie w RabbitMQ (Queues → *Add a new queue*, nazwa `orders_approved`, *Durable*).
- **Przycisk w e-mailu nic nie robi**: link trzeba otworzyć w zwykłej przeglądarce. n8n ignoruje zapytania od botów i programów typu `curl`.
- **Błąd logowania do Odoo**: sprawdzić nazwę bazy i hasło w danych logowania „Odoo Guma”.
- **Zamówienie nie jest pobierane**: pole musi mieć dokładnie klucz `pending` (a nie tylko etykietę „Do zatwierdzenia”).
- Po ponownym imporcie workflow są wyłączone i trzeba je znowu opublikować (krok 4).

## Uwagi techniczne

- Węzły Odoo używają wbudowanego węzła **Odoo** w wersji 1 (API JSON-RPC, które działa z Odoo 18). Nowsza wersja węzła jest przeznaczona dla nowego API Odoo 19+.
- Workflow bierze jedno zamówienie na minutę (`limit 1`), bo węzeł „wyślij i czekaj na odpowiedź” obsługuje jedną decyzję na wykonanie.
- Sprawdzone na n8n 3.5.8 z Odoo 18, RabbitMQ 4 i Mailpit z `docker-compose.yml`.
