# 3. Modello dati

Database: **Postgres su Supabase**. Gli utenti sono gestiti da Supabase Auth
(tabella `auth.users`). Tutte le tabelle applicative stanno nello schema `public`
e hanno la **Row Level Security attiva**.

> Questo è il modello di partenza per PoC e MVP. Le migrazioni SQL definitive
> andranno in `supabase/migrations/` quando inizierà lo sviluppo.

## Diagramma

```mermaid
erDiagram
  tenants ||--o{ memberships : "ha"
  tenants ||--o{ categories : "ha"
  tenants ||--o{ products : "ha"
  tenants ||--o{ promotions : "ha"
  tenants ||--o{ invitations : "ha"
  categories ||--o{ products : "contiene"
  profiles ||--o{ memberships : "ha"

  tenants {
    uuid id PK
    text code UK "es. OTTICAROSSI"
    text name
    jsonb branding "colore, logo"
    text[] modules "catalog, promotions"
    jsonb contacts
    text status "active | suspended"
  }
  profiles {
    uuid id PK "= auth.users.id"
    text display_name
    bool is_super_admin
  }
  memberships {
    uuid user_id FK
    uuid tenant_id FK
    text role "owner | staff | customer"
  }
  categories {
    uuid id PK
    uuid tenant_id FK
    jsonb name "{it, en}"
    int position
  }
  products {
    uuid id PK
    uuid tenant_id FK
    uuid category_id FK
    text sku
    jsonb name "{it, en}"
    jsonb description "{it, en}"
    numeric price
    text image_path
    bool visible
    text source "manual | csv | ..."
    text external_id
  }
  promotions {
    uuid id PK
    uuid tenant_id FK
    jsonb title "{it, en}"
    jsonb body "{it, en}"
    text image_path
    timestamptz valid_from
    timestamptz valid_to
    timestamptz notified_at
  }
  invitations {
    uuid id PK
    uuid tenant_id FK
    text email
    text role
    text token
    timestamptz expires_at
    timestamptz accepted_at
  }
```

## Schema SQL (bozza)

```sql
create table tenants (
  id         uuid primary key default gen_random_uuid(),
  code       text not null unique check (code ~ '^[A-Z0-9]{4,20}$'),
  name       text not null,
  branding   jsonb not null default '{}',   -- {"primary_color":"#1E5AA8","logo_path":"..."}
  modules    text[] not null default '{catalog}',
  contacts   jsonb not null default '{}',
  status     text not null default 'active' check (status in ('active','suspended')),
  created_at timestamptz not null default now()
);

create table profiles (
  id             uuid primary key references auth.users on delete cascade,
  display_name   text,
  is_super_admin boolean not null default false
);

create table memberships (
  user_id    uuid not null references auth.users on delete cascade,
  tenant_id  uuid not null references tenants on delete cascade,
  role       text not null check (role in ('owner','staff','customer')),
  created_at timestamptz not null default now(),
  primary key (user_id, tenant_id)
);

create table categories (
  id        uuid primary key default gen_random_uuid(),
  tenant_id uuid not null references tenants on delete cascade,
  name      jsonb not null,                -- {"it":"Occhiali","en":"Glasses"}
  position  int not null default 0
);

create table products (
  id          uuid primary key default gen_random_uuid(),
  tenant_id   uuid not null references tenants on delete cascade,
  category_id uuid references categories on delete set null,
  sku         text,
  name        jsonb not null,
  description jsonb not null default '{}',
  price       numeric(10,2) not null check (price >= 0),
  image_path  text,
  visible     boolean not null default true,
  source      text not null default 'manual',
  external_id text,
  updated_at  timestamptz not null default now(),
  unique (tenant_id, sku)
);

create table promotions (
  id          uuid primary key default gen_random_uuid(),
  tenant_id   uuid not null references tenants on delete cascade,
  title       jsonb not null,
  body        jsonb not null default '{}',
  image_path  text,
  valid_from  timestamptz not null default now(),
  valid_to    timestamptz,
  notified_at timestamptz,
  created_by  uuid references auth.users
);

-- Indici: ogni query filtra per tenant
create index on products (tenant_id);
create index on categories (tenant_id);
create index on promotions (tenant_id, valid_from desc);
```

## Row Level Security

### Funzioni di supporto

Le policy usano funzioni `security definer`: leggono `memberships` senza passare
dalla RLS ed evitano così le policy ricorsive.

```sql
create function is_member(t uuid) returns boolean
language sql stable security definer set search_path = public as $$
  select exists (select 1 from memberships where tenant_id = t and user_id = auth.uid());
$$;

create function has_role(t uuid, roles text[]) returns boolean
language sql stable security definer set search_path = public as $$
  select exists (
    select 1 from memberships
    where tenant_id = t and user_id = auth.uid() and role = any(roles)
  );
$$;
```

### Policy

```sql
alter table tenants     enable row level security;
alter table memberships enable row level security;
alter table categories  enable row level security;
alter table products    enable row level security;
alter table promotions  enable row level security;

-- Negozi: visibili ai membri; modificabili solo dal titolare
create policy tenants_read  on tenants for select using (is_member(id));
create policy tenants_owner on tenants for update using (has_role(id, '{owner}'));

-- Membership: ognuno vede le proprie; il titolare vede quelle del suo negozio
create policy memberships_read on memberships for select
  using (user_id = auth.uid() or has_role(tenant_id, '{owner}'));

-- Prodotti: i clienti vedono solo quelli visibili; lo staff vede e modifica tutto
create policy products_read on products for select
  using (is_member(tenant_id) and (visible or has_role(tenant_id, '{owner,staff}')));
create policy products_write on products for all
  using (has_role(tenant_id, '{owner,staff}'))
  with check (has_role(tenant_id, '{owner,staff}'));

-- Categorie e promozioni: stesso schema dei prodotti
create policy categories_read  on categories for select using (is_member(tenant_id));
create policy categories_write on categories for all
  using (has_role(tenant_id, '{owner,staff}')) with check (has_role(tenant_id, '{owner,staff}'));

create policy promotions_read  on promotions for select using (is_member(tenant_id));
create policy promotions_write on promotions for all
  using (has_role(tenant_id, '{owner,staff}')) with check (has_role(tenant_id, '{owner,staff}'));
```

### Unirsi a un negozio tramite codice

Il cliente non può leggere i negozi di cui non è ancora membro. Per questo il
join passa da una funzione controllata:

```sql
create function join_tenant(p_code text) returns uuid
language plpgsql security definer set search_path = public as $$
declare t uuid;
begin
  select id into t from tenants
  where code = upper(trim(p_code)) and status = 'active';
  if t is null then
    raise exception 'tenant_not_found';
  end if;
  insert into memberships (user_id, tenant_id, role)
  values (auth.uid(), t, 'customer')
  on conflict do nothing;
  return t;
end $$;
```

## File e immagini (Storage)

- Bucket `tenant-assets`, con percorsi `/<tenant_id>/logo.png` e `/<tenant_id>/products/<id>.jpg`.
- Lettura: membri del tenant. Scrittura: `owner` e `staff`, verificando che il primo segmento del percorso sia un tenant di cui hanno il ruolo.

## Dati demo

Due negozi per la PoC:

| Codice | Nome | Colore | Moduli |
|---|---|---|---|
| `OTTICAROSSI` | Ottica Rossi | `#1E5AA8` | catalog, promotions |
| `BOUTIQUEANNA` | Boutique Anna | `#B83280` | catalog |
