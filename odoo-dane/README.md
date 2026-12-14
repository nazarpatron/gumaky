# Dane firmy Guma w Odoo

Ten folder zawiera dane fikcyjnej firmy **Guma Sp. z o.o.** (sklep z oponami, Poznań) w plikach CSV, które importujemy do Odoo 18 zwykłym importem z interfejsu. Nie trzeba niczego programować.

Wszystkie pliki zostały sprawdzone na czystej bazie Odoo 18 CE (język polski, kraj Polska, bez danych demo): importują się bez błędów, w kolejności podanej niżej.

## Co jest w danych

| Plik | Model Odoo | Zawartość |
|---|---|---|
| `00_firma.csv` | `res.company` | Nazwa, adres, NIP, telefon, e-mail, waluta PLN |
| `01_kategorie_produktow.csv` | `product.category` | Opony (letnie, zimowe, całoroczne), Felgi |
| `02_produkty.csv` | `product.template` | 10 produktów: 8 opon i 2 felgi, ceny netto w PLN |
| `03_kontrahenci.csv` | `res.partner` | 5 klientów (3 firmy, 2 osoby prywatne) i 2 dostawców |
| `04_dzialy.csv` | `hr.department` | Zarząd, Sprzedaż, Magazyn, Księgowość |
| `05_pracownicy.csv` | `hr.employee` | 6 pracowników ze stanowiskami i przełożonymi |
| `06_dzialy_kierownicy.csv` | `hr.department` | Kierownicy działów (aktualizacja działów z pliku 04) |
| `07_stany_magazynowe.csv` | `stock.quant` | Początkowe stany magazynowe wszystkich produktów |

Struktura firmy:

```
Marek Wiśniewski, Dyrektor (Zarząd)
├── Katarzyna Lewandowska, Kierownik sprzedaży (Sprzedaż)
│   ├── Piotr Wójcik, Sprzedawca
│   └── Agnieszka Kamińska, Sprzedawca
├── Tomasz Zieliński, Magazynier (Magazyn)
└── Monika Szymańska, Księgowa (Księgowość)
```

Wszystkie nazwy, adresy, NIP-y i adresy e-mail są fikcyjne (domena `.example`). E-maile i tak trafiają do Mailpit (http://localhost:8025), więc nic nie wychodzi na zewnątrz.

## Krok 1. Aplikacje

W Odoo: **Aplikacje** → zainstalować (przycisk **Aktywuj**):

1. **Sprzedaż** (Sales)
2. **Magazyn** (Inventory)
3. **Fakturowanie** (Invoicing)
4. **Pracownicy** (Employees)
5. **Kontakty** (Contacts)

Ważne: firma musi mieć kraj **Polska**, zanim zainstalujemy Fakturowanie. Wtedy Odoo samo doinstaluje polską lokalizację (`l10n_pl`): plan kont, VAT 23% i walutę PLN. Jeśli przy tworzeniu bazy wybraliście kraj Polska, wszystko jest już ustawione. Jeśli nie, najpierw zaimportujcie `00_firma.csv` (krok 3) albo ręcznie ustawcie kraj w danych firmy, a dopiero potem instalujcie Fakturowanie.

## Krok 2. Tryb deweloperski

**Ustawienia** → na samym dole strony **Aktywuj tryb deweloperski**.

Tryb deweloperski jest potrzebny do importu danych firmy (krok 3), do pola z kolumną `id` oraz do dodania własnych pól (krok 5).

## Krok 3. Import plików CSV

Jak importować jeden plik:

1. Otworzyć listę rekordów (menu w tabeli poniżej, widok listy, nie kanban).
2. Kliknąć ikonę koła zębatego ⚙ obok tytułu listy → **Zaimportuj rekordy**.
3. **Załaduj plik danych** → wybrać plik CSV.
4. Odoo samo rozpozna kolumny, bo nagłówki to techniczne nazwy pól. Kodowanie `utf-8`, separator przecinek, zaznaczone **Używaj pierwszego wiersza jako nagłówka**.
5. Kliknąć **Test**. Jeśli nie ma błędów, kliknąć **Importuj**.

Pliki importujemy **dokładnie w tej kolejności**, bo kolejne pliki odwołują się do rekordów z poprzednich (przez kolumnę `id`, czyli identyfikator zewnętrzny):

| Plik | Gdzie importować |
|---|---|
| `00_firma.csv` | Ustawienia → Użytkownicy i firmy → Firmy |
| `01_kategorie_produktow.csv` | Magazyn → Konfiguracja → Produkty → Kategorie produktów |
| `02_produkty.csv` | Magazyn → Produkty → Produkty (przełączyć na widok listy) |
| `03_kontrahenci.csv` | Kontakty (przełączyć na widok listy) |
| `04_dzialy.csv` | Pracownicy → Działy (przełączyć na widok listy) |
| `05_pracownicy.csv` | Pracownicy → Pracownicy (przełączyć na widok listy) |
| `06_dzialy_kierownicy.csv` | Pracownicy → Działy (ten sam ekran co plik 04) |
| `07_stany_magazynowe.csv` | Magazyn → Operacje → Korekty → Magazyn fizyczny |

Uwagi:

- `00_firma.csv` nie tworzy nowej firmy, tylko **aktualizuje** istniejącą (identyfikator `base.main_company`). Logo firmy można dodać ręcznie w formularzu firmy.
- `06_dzialy_kierownicy.csv` też tylko aktualizuje działy z pliku 04. Robimy to osobno, bo przy imporcie działów pracownicy jeszcze nie istnieją.
- Po imporcie `07_stany_magazynowe.csv` ilości są tylko „policzone”, ale jeszcze nie zaksięgowane. Trzeba kliknąć **Zastosuj wszystko** na liście Magazyn fizyczny. Dopiero wtedy produkty mają stan na magazynie.
- Odoo samo tworzy dział „Administration” dla administratora. Można go zostawić albo przenieść administratora do działu Zarząd i usunąć ten dział.
- Ceny w `02_produkty.csv` są netto. Odoo dolicza VAT 23% z polskiej lokalizacji (podatek ustawia się sam przy tworzeniu produktu).
- Gdy import się nie uda, Odoo pokazuje numer wiersza i powód. Import można bezpiecznie powtórzyć: dzięki kolumnie `id` istniejące rekordy zostaną zaktualizowane, a nie zdublowane.

## Krok 4. Użytkownicy

Plan zakłada dwóch użytkowników: sprzedawcę i kierownika. **Ustawienia** → **Użytkownicy i firmy** → **Użytkownicy** → **Nowy**:

| Imię i nazwisko | Login (e-mail) | Sprzedaż (prawa dostępu) | Pracownik |
|---|---|---|---|
| Piotr Wójcik | `sprzedawca@guma.example` | Użytkownik: Tylko własne dokumenty | Piotr Wójcik |
| Katarzyna Lewandowska | `kierownik@guma.example` | Administrator | Katarzyna Lewandowska |

Po zapisaniu: ⚙ → **Zmień hasło** i ustawić hasło (np. `guma123`, to tylko projekt). Następnie w **Pracownicy** otworzyć danego pracownika, zakładka **Ustawienia kadr** → pole **Powiązany użytkownik** → wybrać użytkownika.

Adres `kierownik@guma.example` to adres kierownika, na który n8n wysyła prośbę o zatwierdzenie dużych zamówień.

## Krok 5. Własne pola w zamówieniu sprzedaży

Te dwa pola są potrzebne serwisowi Java i workflow w n8n. **Nazwy techniczne i wartości muszą być dokładnie takie jak niżej**, bo używa ich kod.

### 5.1. Pole „Zatwierdzenie” (`x_approval`)

**Ustawienia** → **Techniczne** → **Struktura bazy danych** → **Pola** → **Nowy**:

| Pole formularza | Wartość |
|---|---|
| Nazwa pola | `x_approval` |
| Etykieta pola | `Zatwierdzenie` |
| Model | `sale.order` (Zamówienie sprzedaży) |
| Typ pola | wybór (`selection`) |
| Włącz uporządkowane śledzenie | 1 (opcjonalnie: zmiany statusu widać w historii zamówienia) |

W tabeli **Opcje wyboru** dodać 5 wierszy (kolumna Wartość / Nazwa):

| Wartość | Nazwa |
|---|---|
| `draft` | Szkic |
| `pending` | Do zatwierdzenia |
| `manager` | Czeka na kierownika |
| `approved` | Zatwierdzone |
| `rejected` | Odrzucone |

Znaczenie: sprzedawca ustawia `pending`; n8n zatwierdza automatycznie zamówienia do 5 000 PLN (`approved`), a przy większych ustawia `manager` i czeka na decyzję kierownika (`approved` albo `rejected`).

### 5.2. Pole „Link do płatności” (`x_payment_link`)

Tak samo: **Pola** → **Nowy**:

| Pole formularza | Wartość |
|---|---|
| Nazwa pola | `x_payment_link` |
| Etykieta pola | `Link do płatności` |
| Model | `sale.order` |
| Typ pola | `char` |

To pole wypełnia serwis Java linkiem do płatności Stripe.

### 5.3. Wartość domyślna „Szkic”

**Ustawienia** → **Techniczne** → **Akcje** → **Wartości domyślne definiowane przez użytkownika** → **Nowy**: **Pole** `Zatwierdzenie` (model `sale.order`), **Domyślna wartość (Format JSON)** `"draft"` (z cudzysłowem, to format JSON). Dzięki temu każde nowe zamówienie ma status „Szkic”.

### 5.4. Pola w formularzu zamówienia

**Ustawienia** → **Techniczne** → **Interfejs użytkownika** → **Widoki** → **Nowy**:

| Pole formularza | Wartość |
|---|---|
| Nazwa widoku | `sale.order.form.guma` |
| Typ widoku | Formularz |
| Model | `sale.order` |
| Widok dziedziczony | `sale.order.form` |

W zakładce **Architektura** wkleić:

```xml
<xpath expr="//field[@name='partner_id']" position="after">
  <field name="x_approval"/>
  <field name="x_payment_link" widget="url"/>
</xpath>
```

Zapisać. Teraz w **Sprzedaż** → nowe zamówienie pod polem „Klient” widać pola „Zatwierdzenie” i „Link do płatności”.

## Krok 6. Sprawdzenie i kopia zapasowa

Szybki test: **Sprzedaż** → **Nowy**, klient „Jan Nowak”, produkt `[OL-001]`, ilość 4. Suma: 1 680,00 zł netto, 2 066,40 zł brutto, pole Zatwierdzenie = Szkic.

Na koniec kopia zapasowa, żeby cały zespół miał te same dane: http://localhost:8069/web/database/manager → **Backup** przy bazie `guma`. Plik zip zapisać w folderze `odoo-backup/` (nie commitujemy go, wysyłamy zespołowi np. przez dysk). Przywrócenie: ten sam ekran → **Restore Database**.
