-- Database del negozio: distinta base e produzione.
--
-- Struttura ispirata a ERPNext (DocType BOM, BOM Item, BOM Operation, Workstation,
-- Work Order, Stock Entry con scopo "Manufacture"), commit 8103266.
-- Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
-- Licenza GNU GPL v3, vedi backend/LICENSE.
-- Modificato: regole e funzioni della distinta riprese dall'MVP "SGA" (versioni con stato
-- bozza/rilasciata/obsoleta, viste tecnica e di produzione, alternative e accessori,
-- parametri e vincoli del configuratore, ordini di produzione bozza/confermato/stornato).

-- ---------- Articolo: codice fittizio ----------
-- Famiglia o prodotto medio: ha una distinta di pianificazione con coefficienti d'uso,
-- non si tiene a magazzino e non si produce.
alter table item
    add column is_planning_item boolean not null default false;

-- ---------- Impostazioni: da dove si prende il costo dei materiali ----------
--   Valuation Rate      costo medio della merce in magazzino (se non c'è: costo d'acquisto)
--   Last Purchase Rate  costo dell'ultimo carico (se non c'è: costo d'acquisto)
--   Item Cost           costo d'acquisto scritto nell'articolo
alter table stock_settings
    add column bom_cost_basis varchar(30) not null default 'Valuation Rate'
        check (bom_cost_basis in ('Valuation Rate', 'Last Purchase Rate', 'Item Cost'));

-- ---------- Centri di lavoro (Workstation): le lavorazioni e il loro costo ----------
-- Interno: costo = minuti × costo orario / 60. Esterno (terzista): costo = pezzi × costo al pezzo.
create table workstation (
    name             varchar(140)  primary key,                    -- codice, es. TAGLIO
    workstation_name varchar(140)  not null,
    department       varchar(140),                                 -- reparto, per i tempi
    is_external      boolean       not null default false,         -- lavorazione presso terzi
    hour_rate        numeric(21,9) not null default 0 check (hour_rate >= 0),
    piece_rate       numeric(21,9) not null default 0 check (piece_rate >= 0),
    disabled         boolean       not null default false,
    description      text,
    creation         timestamptz   not null default now(),
    modified         timestamptz   not null default now()
);

-- ---------- Distinta base (BOM): una versione per riga ----------
-- name = BOM-<articolo>-<versione a 3 cifre>. Una sola versione rilasciata per articolo.
create table bom (
    name         varchar(140)  primary key,
    item         varchar(140)  not null references item (name) on update cascade,
    version      int           not null check (version >= 1),
    description  varchar(500),
    remarks      text,
    quantity     numeric(21,9) not null default 1 check (quantity > 0),   -- lotto standard
    status       varchar(12)   not null default 'Draft' check (status in ('Draft', 'Released', 'Obsolete')),
    released_on  timestamptz,
    released_by  varchar(140),
    owner        varchar(140),
    creation     timestamptz   not null default now(),
    modified     timestamptz   not null default now(),
    unique (item, version),
    check (status = 'Draft' or released_on is not null)
);

create unique index bom_one_released on bom (item) where status = 'Released';

-- Componenti (BOM Item). qty è per 1 unità del padre, nell'unità della riga.
create table bom_item (
    name              uuid          primary key default gen_random_uuid(),
    parent            varchar(140)  not null references bom (name) on update cascade on delete cascade,
    idx               int           not null default 10,          -- posizione 10, 20, ...
    item_code         varchar(140)  not null references item (name) on update cascade,
    qty               numeric(21,9) not null check (qty > 0),
    uom               varchar(140)  references uom (name) on update cascade,  -- vuota: unità di magazzino
    conversion_factor numeric(21,9) not null default 1 check (conversion_factor > 0),
    scrap_pct         numeric(5,2)  not null default 0 check (scrap_pct >= 0 and scrap_pct < 100),
    bom_view          varchar(12)   not null default 'All' check (bom_view in ('All', 'Technical', 'Production')),
    variant_group     varchar(50),                                -- gruppo di alternative (COLORE)
    is_optional       boolean       not null default false,       -- accessorio facoltativo
    is_default        boolean       not null default false,       -- scelta predefinita
    parameter         varchar(20),                                -- moltiplica la quantità (L = 2 m)
    remarks           varchar(500),
    check (not (is_optional and variant_group is not null))
);

create index idx_bom_item_parent on bom_item (parent);
create index idx_bom_item_item   on bom_item (item_code);

-- Fasi del ciclo di lavoro (BOM Operation)
create table bom_operation (
    name          uuid          primary key default gen_random_uuid(),
    parent        varchar(140)  not null references bom (name) on update cascade on delete cascade,
    idx           int           not null default 10,
    workstation   varchar(140)  not null references workstation (name) on update cascade,
    description   varchar(500),
    setup_time    numeric(12,2) not null default 0 check (setup_time >= 0),      -- minuti per lotto
    time_per_unit numeric(14,4) not null default 0 check (time_per_unit >= 0),   -- minuti per pezzo
    tools         varchar(500),                                                    -- attrezzature (solo nota)
    remarks       varchar(500)
);

create index idx_bom_operation_parent on bom_operation (parent);

-- Parametri del configuratore (es. L = lunghezza in metri)
create table bom_parameter (
    name          uuid          primary key default gen_random_uuid(),
    parent        varchar(140)  not null references bom (name) on update cascade on delete cascade,
    code          varchar(20)   not null check (code ~ '^[A-Z][A-Z0-9_]*$'),
    description   varchar(200),
    uom           varchar(140)  references uom (name) on update cascade,
    min_value     numeric(21,9),
    max_value     numeric(21,9),
    default_value numeric(21,9),
    unique (parent, code),
    check (min_value is null or max_value is null or min_value <= max_value),
    check (default_value is null or ((min_value is null or default_value >= min_value)
                                      and (max_value is null or default_value <= max_value)))
);

-- Vincoli del configuratore: se c'è X allora serve Y (Requires) / non può esserci Y (Excludes)
create table bom_constraint (
    name            uuid          primary key default gen_random_uuid(),
    parent          varchar(140)  not null references bom (name) on update cascade on delete cascade,
    constraint_type varchar(10)   not null check (constraint_type in ('Requires', 'Excludes')),
    if_item         varchar(140)  not null references item (name) on update cascade,
    then_item       varchar(140)  not null references item (name) on update cascade,
    remarks         varchar(500),
    unique (parent, constraint_type, if_item, then_item),
    check (if_item <> then_item)
);

-- ---------- Ordini di produzione (Work Order) ----------
-- Draft (bozza: impegna i componenti), Completed (confermato: movimento di produzione),
-- Reversed (stornato: movimento annullato).
create table work_order (
    name                      varchar(140)  primary key,            -- MFG-WO-2026-00001
    posting_date              date          not null,
    production_item           varchar(140)  not null references item (name) on update cascade,
    bom                       varchar(140)  not null references bom (name) on update cascade,
    bom_version               int           not null,
    qty                       numeric(21,9) not null check (qty > 0),
    warehouse                 varchar(140)  not null references warehouse (name) on update cascade,
    status                    varchar(12)   not null default 'Draft'
                              check (status in ('Draft', 'Completed', 'Reversed')),
    standard_cost             numeric(21,9) not null default 0,     -- costo standard unitario all'apertura
    material_cost             numeric(21,9) not null default 0,     -- a consuntivo
    operating_cost            numeric(21,9) not null default 0,
    unit_cost                 numeric(21,9) not null default 0,
    stock_entry               varchar(140)  references stock_entry (name) on update cascade,
    configuration             text,                                 -- forma compatta delle scelte
    configuration_description varchar(1000),                        -- forma leggibile
    remarks                   text,
    completed_on              timestamptz,
    completed_by              varchar(140),
    reversed_on               timestamptz,
    reversed_by               varchar(140),
    reversal_reason           varchar(500),
    owner                     varchar(140),
    creation                  timestamptz   not null default now(),
    modified                  timestamptz   not null default now(),
    check (status = 'Draft' or completed_on is not null),
    check (status <> 'Reversed' or (reversed_on is not null and reversal_reason is not null))
);

create index idx_work_order_item on work_order (production_item);

-- Materiali dell'ordine: previsti dalla distinta, effettivi da consumare (scarti, sostituzioni)
create table work_order_item (
    name          uuid          primary key default gen_random_uuid(),
    parent        varchar(140)  not null references work_order (name) on update cascade on delete cascade,
    idx           int           not null,
    bom_item      uuid          references bom_item (name) on delete set null,
    item_code     varchar(140)  not null references item (name) on update cascade,
    required_qty  numeric(21,9) not null default 0 check (required_qty >= 0),
    consumed_qty  numeric(21,9) not null default 0 check (consumed_qty >= 0),
    remarks       varchar(500)
);

create index idx_work_order_item_parent on work_order_item (parent);

-- ---------- Movimento di produzione ----------
-- Scopo "Manufacture": i componenti escono (s_warehouse), il prodotto finito entra (t_warehouse)
-- al valore dei componenti più le lavorazioni (additional_cost).
alter table stock_entry drop constraint stock_entry_purpose_check;
alter table stock_entry
    add constraint stock_entry_purpose_check
        check (purpose in ('Material Receipt', 'Material Issue', 'Material Transfer', 'Manufacture')),
    add column work_order      varchar(140) references work_order (name) on update cascade,
    add column additional_cost numeric(21,9) not null default 0;

alter table stock_entry_detail
    add column is_finished_item boolean not null default false;
