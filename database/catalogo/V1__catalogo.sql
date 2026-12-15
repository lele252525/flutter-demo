-- =====================================================================
-- CATALOGO (database "auth_catalog")
-- Proprietario: microservizio di autenticazione (Quarkus).
-- Contiene SOLO i dati per autenticare e indirizzare:
--   negozi, dove si trova il loro database, utenti commercianti, ruoli.
-- I dati di business (prodotti, promozioni, clienti) stanno nei
-- database dei singoli negozi, MAI qui.
-- =====================================================================

-- Negozi (tenant) e loro configurazione pubblica
create table tenant (
    id            uuid         primary key,
    slug          varchar(40)  not null unique
                  check (slug ~ '^[a-z0-9-]{3,40}$'),          -- codice inserito dal cliente
    name          varchar(120) not null,
    primary_color varchar(7)   not null default '#3F51B5'
                  check (primary_color ~ '^#[0-9A-Fa-f]{6}$'),
    modules       text[]       not null default '{catalog}',   -- moduli attivi
    api_base_url  varchar(255) not null,                       -- backend che serve questo negozio
    status        varchar(20)  not null default 'ACTIVE'
                  check (status in ('ACTIVE', 'SUSPENDED')),
    created_at    timestamptz  not null default now()
);

-- Dove si trova il database del negozio.
-- La password è salvata CIFRATA (AES-256-GCM) dal microservizio.
create table tenant_datasource (
    tenant_id       uuid         primary key references tenant (id) on delete cascade,
    jdbc_url        varchar(500) not null,
    db_username     varchar(120) not null,
    db_password_enc text         not null,
    updated_at      timestamptz  not null default now()
);

-- Utenti commercianti (titolari e commessi). Le password sono hash bcrypt.
-- I clienti dei negozi NON stanno qui: entrano come ospiti e, quando si
-- registreranno, i loro dati staranno nel database del negozio.
create table app_user (
    id            uuid         primary key,
    email         varchar(254) not null unique,
    password_hash varchar(100) not null,
    display_name  varchar(120),
    enabled       boolean      not null default true,
    created_at    timestamptz  not null default now()
);

-- Chi lavora in quale negozio e con quale ruolo
create table membership (
    id         uuid        primary key,
    user_id    uuid        not null references app_user (id) on delete cascade,
    tenant_id  uuid        not null references tenant (id) on delete cascade,
    role       varchar(20) not null check (role in ('OWNER', 'STAFF')),
    created_at timestamptz not null default now(),
    unique (user_id, tenant_id)
);

create index idx_membership_user on membership (user_id);
