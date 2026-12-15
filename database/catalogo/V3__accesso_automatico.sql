-- Accesso automatico dei commercianti (D29).
-- Al login con email e password il microservizio rilascia un "gettone di
-- rinnovo" valido 30 giorni: con quello l'app ottiene nuovi token senza
-- richiedere la password. La scadenza NON si allunga con l'uso: dopo 30
-- giorni serve di nuovo la password.
--
-- Si salva solo l'impronta SHA-256 del gettone, mai il gettone: chi leggesse
-- questa tabella non potrebbe usarlo.
create table refresh_token (
    id          uuid primary key,
    user_id     uuid not null references app_user (id) on delete cascade,
    tenant_id   uuid not null references tenant (id) on delete cascade,
    token_hash  char(64) not null unique,
    expires_at  timestamptz not null,
    created_at  timestamptz not null default now()
);

create index idx_refresh_token_user on refresh_token (user_id);
