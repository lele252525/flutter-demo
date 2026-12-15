-- =====================================================================
-- GESTIONALE — fase 1: articoli e magazzino.
-- Tradotto da ERPNext (DocType di erpnext/setup e erpnext/stock), commit 8103266.
-- Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
-- Licenza GNU GPL v3, vedi backend/LICENSE.
-- Modificato: tabelle PostgreSQL in snake_case invece di "tabItem" ecc.;
-- niente colonna company (un database = un negozio); niente lotti, seriali
-- e dimensioni di inventario (per ora).
--
-- Convenzioni prese da Frappe:
--   name       chiave del documento (codice articolo, MAT-STE-2026-00001, ...)
--   docstatus  0 bozza, 1 confermato, 2 annullato
--   idx        posizione della riga nelle tabelle figlie
--   lft, rgt   alberi a "insiemi annidati" (gruppi articolo, magazzini)
-- =====================================================================

-- Numerazione automatica (Frappe: tabella "tabSeries")
create table series (
    name    varchar(100) primary key,      -- prefisso, es. "MAT-STE-2026-"
    current bigint       not null
);

-- ---------- Configurazione (erpnext/setup) ----------

-- Unità di misura (DocType UOM)
create table uom (
    name                 varchar(140) primary key,
    must_be_whole_number boolean      not null default false,   -- niente decimali (pezzi, paia)
    enabled              boolean      not null default true
);

-- Gruppi articolo, ad albero (DocType Item Group, nested set)
create table item_group (
    name              varchar(140) primary key,
    parent_item_group varchar(140) references item_group (name) on update cascade,
    is_group          boolean      not null default false,
    lft               int          not null default 0,
    rgt               int          not null default 0
);

-- Marchi (DocType Brand)
create table brand (
    name        varchar(140) primary key,
    description text
);

-- ---------- Magazzino (erpnext/stock) ----------

-- Magazzini, ad albero (DocType Warehouse)
create table warehouse (
    name             varchar(140) primary key,
    warehouse_name   varchar(140) not null,
    parent_warehouse varchar(140) references warehouse (name) on update cascade,
    is_group         boolean      not null default false,
    disabled         boolean      not null default false,
    lft              int          not null default 0,
    rgt              int          not null default 0
);

-- Impostazioni di magazzino (DocType Stock Settings, documento "Single": una riga)
create table stock_settings (
    id                   boolean      primary key default true check (id),
    item_group           varchar(140) references item_group (name) on update cascade,
    stock_uom            varchar(140) references uom (name) on update cascade,
    default_warehouse    varchar(140) references warehouse (name) on update cascade,
    valuation_method     varchar(20)  not null default 'FIFO'
                         check (valuation_method in ('FIFO', 'Moving Average', 'LIFO')),
    allow_negative_stock boolean      not null default false
);

-- Articoli (DocType Item). name = codice articolo
create table item (
    name                 varchar(140)  primary key,
    item_code            varchar(140)  not null unique,
    item_name            varchar(140)  not null,
    item_group           varchar(140)  not null references item_group (name) on update cascade,
    stock_uom            varchar(140)  not null references uom (name) on update cascade,
    brand                varchar(140)  references brand (name) on update cascade,
    description          text,
    image                varchar(500),
    is_stock_item        boolean       not null default true,     -- si tiene in magazzino
    disabled             boolean       not null default false,
    valuation_method     varchar(20)   check (valuation_method in ('FIFO', 'Moving Average', 'LIFO')),
    valuation_rate       numeric(21,9) not null default 0,        -- costo di partenza
    standard_rate        numeric(21,9) not null default 0,        -- prezzo di vendita standard
    allow_negative_stock boolean       not null default false,
    default_warehouse    varchar(140)  references warehouse (name) on update cascade,  -- da Item Default
    creation             timestamptz   not null default now(),
    modified             timestamptz   not null default now()
);

create index idx_item_group on item (item_group);
create index idx_item_name  on item (lower(item_name));

-- Codici a barre dell'articolo (DocType Item Barcode, tabella figlia)
create table item_barcode (
    name         uuid         primary key default gen_random_uuid(),
    parent       varchar(140) not null references item (name) on update cascade on delete cascade,
    idx          int          not null default 1,
    barcode      varchar(140) not null unique,
    barcode_type varchar(20),                                     -- EAN, UPC-A, CODE-128, ...
    uom          varchar(140) references uom (name) on update cascade
);

-- Conversioni di unità (DocType UOM Conversion Detail, tabella figlia)
create table uom_conversion_detail (
    name              uuid          primary key default gen_random_uuid(),
    parent            varchar(140)  not null references item (name) on update cascade on delete cascade,
    idx               int           not null default 1,
    uom               varchar(140)  not null references uom (name) on update cascade,
    conversion_factor numeric(21,9) not null check (conversion_factor > 0),
    unique (parent, uom)
);

-- Listini (DocType Price List)
create table price_list (
    name                      varchar(140) primary key,
    currency                  varchar(3)   not null default 'EUR',
    buying                    boolean      not null default false,
    selling                   boolean      not null default false,
    enabled                   boolean      not null default true,
    price_not_uom_dependent   boolean      not null default false
);

-- Prezzi (DocType Item Price)
create table item_price (
    name            uuid          primary key default gen_random_uuid(),
    item_code       varchar(140)  not null references item (name) on update cascade on delete cascade,
    price_list      varchar(140)  not null references price_list (name) on update cascade,
    uom             varchar(140)  references uom (name) on update cascade,
    price_list_rate numeric(21,9) not null,
    currency        varchar(3)    not null default 'EUR',
    buying          boolean       not null default false,
    selling         boolean       not null default false,
    valid_from      date,
    valid_upto      date,
    check (valid_upto is null or valid_from is null or valid_upto >= valid_from)
);

create index idx_item_price_item on item_price (item_code, price_list);

-- Movimenti di magazzino (DocType Stock Entry)
create table stock_entry (
    name                 varchar(140)  primary key,              -- MAT-STE-2026-00001
    stock_entry_type     varchar(140)  not null,
    purpose              varchar(40)   not null
                         check (purpose in ('Material Receipt', 'Material Issue', 'Material Transfer')),
    posting_date         date          not null,
    posting_time         time          not null,
    set_posting_time     boolean       not null default false,   -- data scelta a mano (anche nel passato)
    from_warehouse       varchar(140)  references warehouse (name) on update cascade,
    to_warehouse         varchar(140)  references warehouse (name) on update cascade,
    remarks              text,
    total_incoming_value numeric(21,9) not null default 0,
    total_outgoing_value numeric(21,9) not null default 0,
    value_difference     numeric(21,9) not null default 0,
    total_amount         numeric(21,9) not null default 0,
    docstatus            smallint      not null default 0 check (docstatus in (0, 1, 2)),
    owner                varchar(140),                           -- "sub" del token di chi l'ha creato
    creation             timestamptz   not null default now(),
    modified             timestamptz   not null default now()
);

-- Righe del movimento (DocType Stock Entry Detail)
create table stock_entry_detail (
    name                      uuid          primary key default gen_random_uuid(),
    parent                    varchar(140)  not null references stock_entry (name) on delete cascade,
    idx                       int           not null,
    item_code                 varchar(140)  not null references item (name) on update cascade,
    item_name                 varchar(140),
    s_warehouse               varchar(140)  references warehouse (name) on update cascade,  -- da dove esce
    t_warehouse               varchar(140)  references warehouse (name) on update cascade,  -- dove entra
    qty                       numeric(21,9) not null,
    uom                       varchar(140)  not null references uom (name) on update cascade,
    stock_uom                 varchar(140)  not null references uom (name) on update cascade,
    conversion_factor         numeric(21,9) not null default 1,
    transfer_qty              numeric(21,9) not null,                -- qty * conversion_factor
    basic_rate                numeric(21,9) not null default 0,
    basic_amount              numeric(21,9) not null default 0,
    valuation_rate            numeric(21,9) not null default 0,
    amount                    numeric(21,9) not null default 0,
    allow_zero_valuation_rate boolean       not null default false,
    set_basic_rate_manually   boolean       not null default false,
    barcode                   varchar(140)
);

create index idx_sed_parent on stock_entry_detail (parent);

-- Inventari e giacenze iniziali (DocType Stock Reconciliation)
create table stock_reconciliation (
    name              varchar(140)  primary key,                 -- MAT-RECO-2026-00001
    purpose           varchar(40)   not null default 'Stock Reconciliation'
                      check (purpose in ('Stock Reconciliation', 'Opening Stock')),
    posting_date      date          not null,
    posting_time      time          not null,
    set_posting_time  boolean       not null default false,
    set_warehouse     varchar(140)  references warehouse (name) on update cascade,
    difference_amount numeric(21,9) not null default 0,
    remarks           text,
    docstatus         smallint      not null default 0 check (docstatus in (0, 1, 2)),
    owner             varchar(140),
    creation          timestamptz   not null default now(),
    modified          timestamptz   not null default now()
);

-- Righe dell'inventario (DocType Stock Reconciliation Item)
create table stock_reconciliation_item (
    name                   uuid          primary key default gen_random_uuid(),
    parent                 varchar(140)  not null references stock_reconciliation (name) on delete cascade,
    idx                    int           not null,
    item_code              varchar(140)  not null references item (name) on update cascade,
    item_name              varchar(140),
    warehouse              varchar(140)  not null references warehouse (name) on update cascade,
    qty                    numeric(21,9),                         -- contata (null = non cambia)
    valuation_rate         numeric(21,9),                         -- costo (null = non cambia)
    amount                 numeric(21,9) not null default 0,
    current_qty            numeric(21,9) not null default 0,      -- teorica prima dell'inventario
    current_valuation_rate numeric(21,9) not null default 0,
    current_amount         numeric(21,9) not null default 0,
    quantity_difference    numeric(21,9) not null default 0,
    amount_difference      numeric(21,9) not null default 0
);

create index idx_sri_parent on stock_reconciliation_item (parent);

-- Registro di magazzino (DocType Stock Ledger Entry): una riga per ogni
-- articolo/magazzino toccato da un documento confermato. Non si modifica
-- mai a mano: lo scrive e lo ricalcola solo il codice del magazzino.
create table stock_ledger_entry (
    name                   uuid          primary key default gen_random_uuid(),
    item_code              varchar(140)  not null references item (name) on update cascade,
    warehouse              varchar(140)  not null references warehouse (name) on update cascade,
    posting_date           date          not null,
    posting_time           time          not null,
    posting_datetime       timestamp     not null,
    voucher_type           varchar(40)   not null,               -- Stock Entry, Stock Reconciliation, ...
    voucher_no             varchar(140)  not null,
    voucher_detail_no      uuid,
    actual_qty             numeric(21,9) not null default 0,     -- + entra, - esce (in unità di magazzino)
    qty_after_transaction  numeric(21,9) not null default 0,
    incoming_rate          numeric(21,9) not null default 0,
    outgoing_rate          numeric(21,9) not null default 0,
    valuation_rate         numeric(21,9) not null default 0,
    stock_value            numeric(21,9) not null default 0,
    stock_value_difference numeric(21,9) not null default 0,
    stock_queue            jsonb         not null default '[]',  -- coda FIFO/LIFO: [[qty, rate], ...]
    stock_uom              varchar(140),
    recalculate_rate       boolean       not null default false,
    is_cancelled           boolean       not null default false,
    creation               timestamptz   not null default clock_timestamp()
);

create index idx_sle_item_wh on stock_ledger_entry (item_code, warehouse, posting_datetime, creation);
create index idx_sle_voucher on stock_ledger_entry (voucher_type, voucher_no);

-- Giacenza attuale per articolo e magazzino (DocType Bin)
create table bin (
    name           uuid          primary key default gen_random_uuid(),
    item_code      varchar(140)  not null references item (name) on update cascade on delete cascade,
    warehouse      varchar(140)  not null references warehouse (name) on update cascade,
    actual_qty     numeric(21,9) not null default 0,
    projected_qty  numeric(21,9) not null default 0,
    valuation_rate numeric(21,9) not null default 0,
    stock_value    numeric(21,9) not null default 0,
    stock_uom      varchar(140),
    unique (item_code, warehouse)
);

-- ---------- Dati iniziali (come il setup wizard di ERPNext, in italiano) ----------

insert into uom (name, must_be_whole_number) values
    ('Pz', true), ('Paio', true), ('Conf', true), ('Kg', false), ('g', false), ('L', false), ('m', false);

insert into item_group (name, parent_item_group, is_group, lft, rgt) values
    ('Tutti i gruppi', null, true, 1, 6),
    ('Prodotti', 'Tutti i gruppi', false, 2, 3),
    ('Servizi', 'Tutti i gruppi', false, 4, 5);

insert into warehouse (name, warehouse_name, parent_warehouse, is_group, lft, rgt) values
    ('Tutti i magazzini', 'Tutti i magazzini', null, true, 1, 6),
    ('Negozio', 'Negozio', 'Tutti i magazzini', false, 2, 3),
    ('Magazzino', 'Magazzino', 'Tutti i magazzini', false, 4, 5);

insert into stock_settings (item_group, stock_uom, default_warehouse) values ('Prodotti', 'Pz', 'Negozio');

insert into price_list (name, buying, selling) values
    ('Listino vendita', false, true),
    ('Listino acquisto', true, false);
