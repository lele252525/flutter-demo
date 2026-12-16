-- =====================================================================
-- GESTIONALE — magazzino avanzato: lotti e scadenze, numeri di serie,
-- varianti (taglia, colore, ...), scorte minime e riordino, quantità
-- impegnate/ordinate/previste.
-- Tradotto da ERPNext (DocType Batch, Serial No, Item Attribute, Item Attribute
-- Value, Item Variant Attribute, Item Reorder, Bin), commit 8103266.
-- Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
-- Licenza GNU GPL v3, vedi backend/LICENSE.
-- Modificato: lotti e seriali sulle righe dei documenti e sul registro come in
-- ERPNext v14 (niente "Serial and Batch Bundle"); i numeri di serie del registro
-- in un array PostgreSQL invece che in un testo a righe.
-- =====================================================================

-- ---------- Articolo: tracciabilità, pianificazione, varianti ----------
alter table item
    add column has_batch_no        boolean       not null default false,  -- si gestisce a lotti
    add column create_new_batch    boolean       not null default false,  -- lotto creato in automatico al carico
    add column batch_number_series varchar(140),                          -- es. "LOT-.YYYY.-.####"
    add column has_expiry_date     boolean       not null default false,  -- i lotti hanno una scadenza
    add column shelf_life_in_days  int           check (shelf_life_in_days is null or shelf_life_in_days > 0),
    add column has_serial_no       boolean       not null default false,  -- ogni pezzo ha il suo numero
    add column serial_no_series    varchar(140),                          -- es. "SN-.#####"
    add column has_variants        boolean       not null default false,  -- è un modello (non si movimenta)
    add column variant_of          varchar(140)  references item (name) on update cascade,
    add column safety_stock        numeric(21,9) not null default 0,      -- scorta di sicurezza
    add column lead_time_days      int           not null default 0 check (lead_time_days >= 0),
    add column min_order_qty       numeric(21,9) not null default 0;      -- quantità minima d'ordine

alter table item add constraint item_variant_not_template check (not (has_variants and variant_of is not null));
alter table item add constraint item_expiry_needs_batch check (not has_expiry_date or has_batch_no);
create index idx_item_variant_of on item (variant_of);

-- Attributi delle varianti (Item Attribute): Taglia, Colore, Diottria, ...
create table item_attribute (
    name           varchar(140)  primary key,
    numeric_values boolean       not null default false,   -- valori numerici in un intervallo
    from_range     numeric(21,9),
    to_range       numeric(21,9),
    increment      numeric(21,9),
    check (not numeric_values or (from_range is not null and to_range is not null and increment > 0
                                  and to_range >= from_range))
);

-- Valori ammessi (Item Attribute Value): S, M, L / Rosso, Blu
create table item_attribute_value (
    name            uuid         primary key default gen_random_uuid(),
    parent          varchar(140) not null references item_attribute (name) on update cascade on delete cascade,
    idx             int          not null default 1,
    attribute_value varchar(140) not null,
    abbr            varchar(140) not null,                  -- sigla nel codice della variante
    unique (parent, attribute_value),
    unique (parent, abbr)
);

-- Attributi di un modello (valore vuoto) o di una variante (valore scelto)
create table item_variant_attribute (
    name            uuid         primary key default gen_random_uuid(),
    parent          varchar(140) not null references item (name) on update cascade on delete cascade,
    idx             int          not null default 1,
    attribute       varchar(140) not null references item_attribute (name) on update cascade,
    attribute_value varchar(140),
    unique (parent, attribute)
);

-- Livelli di riordino per magazzino (Item Reorder)
create table item_reorder (
    name                    uuid          primary key default gen_random_uuid(),
    parent                  varchar(140)  not null references item (name) on update cascade on delete cascade,
    idx                     int           not null default 1,
    warehouse               varchar(140)  not null references warehouse (name) on update cascade,
    warehouse_reorder_level numeric(21,9) not null check (warehouse_reorder_level >= 0),  -- sotto questa: riordinare
    warehouse_reorder_qty   numeric(21,9) not null default 0 check (warehouse_reorder_qty >= 0),
    material_request_type   varchar(20)   not null default 'Purchase'
                            check (material_request_type in ('Purchase', 'Transfer', 'Manufacture')),
    unique (parent, warehouse)
);

-- ---------- Lotti (Batch) ----------
create table batch (
    name               varchar(140) primary key,           -- il codice del lotto
    item               varchar(140) not null references item (name) on update cascade,
    manufacturing_date date,
    expiry_date        date,
    description        text,
    disabled           boolean      not null default false,
    reference_doctype  varchar(40),                        -- documento che l'ha creato
    reference_name     varchar(140),
    creation           timestamptz  not null default now(),
    check (expiry_date is null or manufacturing_date is null or expiry_date >= manufacturing_date)
);

create index idx_batch_item on batch (item, expiry_date);

-- ---------- Numeri di serie (Serial No) ----------
-- Lo stato si ricava dal registro: dove si trova adesso il pezzo.
create table serial_no (
    name                  varchar(140) primary key,        -- il numero di serie
    item_code             varchar(140) not null references item (name) on update cascade,
    warehouse             varchar(140) references warehouse (name) on update cascade,  -- null = non è in negozio
    batch_no              varchar(140) references batch (name) on update cascade,
    status                varchar(20)  not null default 'Active'
                          check (status in ('Active', 'Inactive', 'Delivered', 'Expired')),
    purchase_document_type varchar(40),
    purchase_document_no   varchar(140),
    purchase_date          date,
    delivery_document_type varchar(40),
    delivery_document_no   varchar(140),
    delivery_date          date,
    warranty_expiry_date   date,
    description            text,
    creation               timestamptz not null default now(),
    modified               timestamptz not null default now()
);

create index idx_serial_item on serial_no (item_code, warehouse);

-- ---------- Righe dei documenti e registro ----------
alter table stock_entry_detail
    add column batch_no    varchar(140),       -- può non esistere ancora: si crea alla conferma
    add column expiry_date date,               -- scadenza del lotto nuovo
    add column serial_no   text;               -- un numero per riga

alter table stock_reconciliation_item
    add column batch_no          varchar(140),   -- un lotto nuovo si crea alla conferma
    add column expiry_date       date,
    add column serial_no         text,
    add column current_serial_no text;

alter table stock_ledger_entry
    add column batch_no   varchar(140) references batch (name) on update cascade,
    add column serial_nos text[];

create index idx_sle_batch on stock_ledger_entry (batch_no, warehouse, posting_datetime, creation) where batch_no is not null;
create index idx_sle_serial on stock_ledger_entry using gin (serial_nos) where serial_nos is not null;

-- ---------- Giacenza: quantità impegnate, ordinate, pianificate (Bin) ----------
-- previsto = giacenza + ordinato + richiesto + pianificato − impegnato − impegnato per la produzione
alter table bin
    add column reserved_qty                numeric(21,9) not null default 0,  -- ordini clienti
    add column ordered_qty                 numeric(21,9) not null default 0,  -- ordini ai fornitori
    add column indented_qty                numeric(21,9) not null default 0,  -- richieste di materiale
    add column planned_qty                 numeric(21,9) not null default 0,  -- ordini di produzione (da fare)
    add column reserved_qty_for_production numeric(21,9) not null default 0;  -- componenti per la produzione

-- ---------- Impostazioni ----------
alter table stock_settings
    add column auto_batch_fefo      boolean not null default true,   -- in uscita scelgo io il lotto che scade prima
    add column expiry_warning_days  int     not null default 30 check (expiry_warning_days >= 0);

-- Attributi pronti per i negozi: si possono cambiare dalle impostazioni
insert into item_attribute (name) values ('Taglia'), ('Colore');
insert into item_attribute_value (parent, idx, attribute_value, abbr) values
    ('Taglia', 1, 'XS', 'XS'), ('Taglia', 2, 'S', 'S'), ('Taglia', 3, 'M', 'M'),
    ('Taglia', 4, 'L', 'L'), ('Taglia', 5, 'XL', 'XL'),
    ('Colore', 1, 'Nero', 'NER'), ('Colore', 2, 'Bianco', 'BIA'), ('Colore', 3, 'Blu', 'BLU'),
    ('Colore', 4, 'Rosso', 'ROS');
