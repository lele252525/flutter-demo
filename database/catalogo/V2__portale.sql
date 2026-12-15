-- =====================================================================
-- PORTALE DI AMMINISTRAZIONE (nel catalogo "auth_catalog")
-- Gli amministratori della piattaforma (chi gestisce tutti i negozi) sono
-- separati dagli utenti commercianti: hanno un'altra tabella e un altro login.
-- =====================================================================

create table platform_admin (
    id            uuid         primary key,
    email         varchar(254) not null unique,
    password_hash varchar(100) not null,                 -- bcrypt
    display_name  varchar(120),
    role          varchar(20)  not null default 'admin',
    created_at    timestamptz  not null default now()
);

-- Registro delle attività: chi ha fatto cosa, e quando.
-- Non contiene mai password o altri segreti.
create table audit_event (
    id          bigint       generated always as identity primary key,
    occurred_at timestamptz  not null default now(),
    actor       varchar(254) not null,                   -- email dell'amministratore
    action      varchar(60)  not null,                   -- es. NEGOZIO_CREATO
    target      varchar(200),                            -- es. otticarossi
    details     varchar(1000)
);

create index idx_audit_event_time on audit_event (occurred_at desc);

-- Data di creazione visibile nel portale anche per gli utenti già esistenti
create index idx_tenant_created on tenant (created_at desc);
