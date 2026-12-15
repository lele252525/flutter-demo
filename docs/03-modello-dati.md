# 3. Modello dati

Database: **PostgreSQL**, organizzato così (vedi [02-architettura.md](02-architettura.md#multitenancy)):

| Database | Contenuto | Proprietario | Schema |
|---|---|---|---|
| `auth_catalog` | Negozi, indirizzi dei loro database, utenti commercianti, ruoli | `microservizio/` | [`database/catalogo/`](../database/catalogo/) ✅ |
| `tenant_<slug>` | Dati di **un solo** negozio: categorie, prodotti, promozioni | `backend/` | [`database/negozio/`](../database/negozio/) ✅ |

Lo schema si modifica solo con nuove migrazioni Flyway in `database/`.

## Catalogo (`auth_catalog`) — implementato

```mermaid
erDiagram
  tenant ||--|| tenant_datasource : "ha"
  tenant ||--o{ membership : "ha"
  app_user ||--o{ membership : "ha"

  tenant {
    uuid id PK
    varchar slug UK "es. otticarossi"
    varchar name
    varchar primary_color "#1E5AA8"
    text_array modules "catalog, promotions"
    varchar api_base_url "backend che serve il negozio"
    varchar status "ACTIVE | SUSPENDED"
  }
  tenant_datasource {
    uuid tenant_id PK
    varchar jdbc_url
    varchar db_username
    text db_password_enc "cifrata AES-256-GCM"
  }
  app_user {
    uuid id PK
    varchar email UK
    varchar password_hash "bcrypt"
    varchar display_name
    bool enabled
  }
  membership {
    uuid id PK
    uuid user_id FK
    uuid tenant_id FK
    varchar role "OWNER | STAFF"
  }
```

- I **clienti** non stanno nel catalogo: entrano come ospiti (il ruolo `CUSTOMER` esiste solo nel token) e, quando si registreranno, i loro dati staranno nel database del negozio.
- Lo **slug** si salva in minuscolo; il cliente può scriverlo come vuole (`OTTICAROSSI`, ` OtticaRossi `).
- Il codice SQL completo è in [`database/catalogo/V1__catalogo.sql`](../database/catalogo/V1__catalogo.sql).

Tabelle del portale di amministrazione ([`V2__portale.sql`](../database/catalogo/V2__portale.sql)):

| Tabella | Contenuto |
|---|---|
| `platform_admin` | Chi entra nel portale: email, password bcrypt, ruolo `admin`. Separata da `app_user`: un commerciante non entra nel portale |
| `audit_event` | Registro: quando, chi (`actor`), azione (`NEGOZIO_CREATO`, `STAFF_AGGIUNTO`…), su cosa (`target`), dettagli. Mai password |

`tenant` e `app_user` hanno anche `created_at`.

Accesso automatico dei commercianti ([`V3__accesso_automatico.sql`](../database/catalogo/V3__accesso_automatico.sql)):

| Tabella | Contenuto |
|---|---|
| `refresh_token` | Un gettone di rinnovo per dispositivo: utente, negozio, **impronta SHA-256** del gettone (mai il gettone), scadenza a 30 giorni dal login. Il portale li cancella quando toglie l'accesso |

## Database del negozio (`tenant_<slug>`) — implementato

Ogni database contiene **un solo negozio**, quindi le tabelle **non hanno**
`tenant_id` e non servono filtri o policy per separare i negozi: l'isolamento
lo garantisce il fatto che sono database diversi, con utenti Postgres diversi.

```mermaid
erDiagram
  category ||--o{ product : "contiene"

  category {
    uuid id PK
    jsonb name "{it, en}"
    int position
  }
  product {
    uuid id PK
    uuid category_id FK
    text sku UK
    jsonb name "{it, en}"
    jsonb description "{it, en}"
    numeric price
    text image_path
    bool visible
    text source "manual | csv | ..."
    text external_id
  }
  promotion {
    uuid id PK
    jsonb title "{it, en}"
    jsonb body "{it, en}"
    text image_path
    timestamptz valid_from
    timestamptz valid_to
    timestamptz notified_at
  }
  customer {
    uuid id PK
    text email UK
    text password_hash
    timestamptz created_at
  }
```

```sql
create table category (
  id       uuid primary key,
  name     jsonb not null,                 -- {"it":"Occhiali","en":"Glasses"}
  position int   not null default 0
);

create table product (
  id          uuid primary key,
  category_id uuid references category on delete set null,
  sku         text unique,
  name        jsonb not null,
  description jsonb not null default '{}',
  price       numeric(10,2) not null check (price >= 0),
  image_path  text,
  visible     boolean not null default true,
  source      text not null default 'manual',
  external_id text,
  updated_at  timestamptz not null default now()
);

create table promotion (
  id          uuid primary key,
  title       jsonb not null,
  body        jsonb not null default '{}',
  image_path  text,
  valid_from  timestamptz not null default now(),
  valid_to    timestamptz,
  notified_at timestamptz,
  created_by  uuid                         -- id dell'utente nel catalogo
);
```

Il codice SQL completo è in [`database/negozio/V1__negozio.sql`](../database/negozio/V1__negozio.sql). La tabella `customer` (clienti registrati) arriverà con la registrazione facoltativa. I prodotti demo sono in [`database/demo/`](../database/demo/).

## File e immagini

- Un archivio compatibile S3 (in sviluppo **MinIO** in Docker), con un bucket per negozio o il prefisso `<tenant_id>/`.
- L'app non scrive mai direttamente nell'archivio: carica le immagini tramite il backend, che controlla il ruolo.

## Dati demo

Caricati automaticamente dal microservizio **solo in sviluppo e nei test**
(`DemoDataSeeder`). Password di tutti gli utenti demo: `demo1234`.

| Codice | Nome | Colore | Moduli | Stato |
|---|---|---|---|---|
| `otticarossi` | Ottica Rossi | `#1E5AA8` | catalog, promotions | attivo |
| `boutiqueanna` | Boutique Anna | `#B83280` | catalog | attivo |
| `negoziochiuso` | Negozio sospeso | `#777777` | catalog | sospeso (per i test) |

| Utente | Negozi e ruolo |
|---|---|
| `titolare@demo.it` | Ottica Rossi: OWNER |
| `staff@demo.it` | Ottica Rossi: STAFF |
| `multi@demo.it` | Ottica Rossi: STAFF, Boutique Anna: OWNER (deve scegliere il negozio) |
