-- =====================================================================
-- DATABASE DEL NEGOZIO ("tenant_<slug>")
-- Proprietario: backend dei negozi (Spring Boot).
-- Viene applicato a OGNI database di negozio. Ogni database contiene un
-- solo negozio, quindi le tabelle NON hanno tenant_id: l'isolamento lo
-- garantisce il fatto che i database sono separati.
-- I testi visibili ai clienti sono in jsonb {"it": "...", "en": "..."}.
-- =====================================================================

create table category (
    id       uuid primary key default gen_random_uuid(),
    name     jsonb not null check (name ? 'it'),          -- l'italiano è obbligatorio
    position int   not null default 0
);

create table product (
    id          uuid          primary key default gen_random_uuid(),
    category_id uuid          references category (id) on delete set null,
    sku         varchar(60)   unique,                      -- codice articolo del gestionale
    name        jsonb         not null check (name ? 'it'),
    description jsonb         not null default '{}',
    price       numeric(10,2) not null check (price >= 0),
    image_path  varchar(500),
    visible     boolean       not null default true,
    source      varchar(30)   not null default 'manual',   -- manual | csv | <gestionale>
    external_id varchar(100),
    created_at  timestamptz   not null default now(),
    updated_at  timestamptz   not null default now()
);

create index idx_product_category on product (category_id);
create index idx_product_visible  on product (visible);

create table promotion (
    id          uuid        primary key default gen_random_uuid(),
    title       jsonb       not null check (title ? 'it'),
    body        jsonb       not null default '{}',
    image_path  varchar(500),
    valid_from  timestamptz not null default now(),
    valid_to    timestamptz,
    notified_at timestamptz,
    created_by  varchar(80),                               -- "sub" del token di chi l'ha creata
    created_at  timestamptz not null default now(),
    check (valid_to is null or valid_to > valid_from)
);

create index idx_promotion_validity on promotion (valid_from desc);
