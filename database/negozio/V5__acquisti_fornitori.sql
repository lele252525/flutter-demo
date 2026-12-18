-- Database del negozio: acquisti e fornitori.
--
-- Struttura ispirata a ERPNext (DocType Supplier, Item Supplier, Purchase Order,
-- Purchase Receipt, Purchase Invoice, Payment Entry; Bin.ordered_qty), commit 8103266.
-- Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
-- Licenza GNU GPL v3, vedi backend/LICENSE.
-- Modificato: regole riprese dall'MVP "SGA" (anagrafica con partita IVA controllata, ordini
-- con consegna prevista e stato di evasione, ricevimento che carica il magazzino ed evade
-- l'ordine, fattura del fornitore con castelletto IVA, controllo dei duplicati, scadenzario).

-- ---------- Fornitori (Supplier) ----------
create table supplier (
    name                 varchar(140)  primary key,                  -- codice, es. FOR-00001
    supplier_name        varchar(200)  not null,                     -- ragione sociale o nome e cognome
    is_individual        boolean       not null default false,       -- persona fisica / ditta individuale
    country              varchar(2)    not null default 'IT' check (country ~ '^[A-Z]{2}$'),
    tax_id               varchar(30),                                -- partita IVA
    fiscal_code          varchar(16),                                -- codice fiscale
    address_line         varchar(200),
    pincode              varchar(10),
    city                 varchar(100),
    province             varchar(2)    check (province is null or province ~ '^[A-Z]{2}$'),
    email                varchar(200),
    phone                varchar(50),
    pec                  varchar(200),
    iban                 varchar(34),
    contact_person       varchar(140),                               -- referente
    payment_days         int           not null default 0 check (payment_days between 0 and 365),
    payment_end_of_month boolean       not null default false,       -- "30 gg data fattura fine mese"
    lead_time_days       int           not null default 0 check (lead_time_days between 0 and 365),
    notes                text,
    disabled             boolean       not null default false,
    creation             timestamptz   not null default now(),
    modified             timestamptz   not null default now()
);

create index idx_supplier_name on supplier (lower(supplier_name));
create unique index supplier_tax_id on supplier (country, tax_id) where tax_id is not null;

-- ---------- Articoli del fornitore (Item Supplier + prezzo concordato) ----------
-- price è per unità d'acquisto (uom; vuota = unità di magazzino).
create table item_supplier (
    name               uuid          primary key default gen_random_uuid(),
    item_code          varchar(140)  not null references item (name) on update cascade on delete cascade,
    supplier           varchar(140)  not null references supplier (name) on update cascade,
    supplier_part_no   varchar(140),                                 -- codice dell'articolo per il fornitore
    uom                varchar(140)  references uom (name) on update cascade,
    price              numeric(21,9) check (price is null or price >= 0),
    min_order_qty      numeric(21,9) not null default 0 check (min_order_qty >= 0),
    lead_time_days     int           check (lead_time_days is null or lead_time_days between 0 and 365),
    is_default         boolean       not null default false,         -- fornitore abituale
    last_purchase_rate numeric(21,9),                                -- per unità di magazzino
    last_purchase_date date,
    unique (item_code, supplier)
);

create unique index item_supplier_one_default on item_supplier (item_code) where is_default;
create index idx_item_supplier_supplier on item_supplier (supplier);

-- ---------- Impostazioni degli acquisti ----------
alter table stock_settings
    -- quanto si può ricevere in più dell'ordinato, in percentuale (ERPNext: over_delivery_receipt_allowance)
    add column over_receipt_allowance numeric(5,2) not null default 0
        check (over_receipt_allowance >= 0 and over_receipt_allowance <= 100),
    add column default_vat_rate       numeric(5,2) not null default 22
        check (default_vat_rate >= 0 and default_vat_rate < 100);

-- ---------- Ordini ai fornitori (Purchase Order) ----------
-- Draft (bozza), To Receive (confermato, merce da ricevere), Completed (ricevuto tutto),
-- Closed (chiuso a mano: il resto non arriverà), Cancelled (annullato prima di ricevere).
create table purchase_order (
    name               varchar(140)  primary key,                    -- PUR-ORD-2026-00001
    supplier           varchar(140)  not null references supplier (name) on update cascade,
    transaction_date   date          not null,
    schedule_date      date          not null,                       -- consegna prevista
    set_warehouse      varchar(140)  not null references warehouse (name) on update cascade,
    supplier_reference varchar(140),                                 -- numero di conferma del fornitore
    status             varchar(12)   not null default 'Draft'
                       check (status in ('Draft', 'To Receive', 'Completed', 'Closed', 'Cancelled')),
    total_qty          numeric(21,9) not null default 0,
    net_total          numeric(21,9) not null default 0,             -- imponibile
    total_taxes        numeric(21,9) not null default 0,             -- IVA prevista
    grand_total        numeric(21,9) not null default 0,
    per_received       numeric(6,2)  not null default 0,
    per_billed         numeric(6,2)  not null default 0,
    remarks            text,
    owner              varchar(140),
    submitted_on       timestamptz,
    submitted_by       varchar(140),
    closed_on          timestamptz,
    closed_by          varchar(140),
    creation           timestamptz   not null default now(),
    modified           timestamptz   not null default now(),
    check (schedule_date >= transaction_date)
);

create index idx_purchase_order_supplier on purchase_order (supplier);
create index idx_purchase_order_status on purchase_order (status);

create table purchase_order_item (
    name              uuid          primary key default gen_random_uuid(),
    parent            varchar(140)  not null references purchase_order (name) on update cascade on delete cascade,
    idx               int           not null,
    item_code         varchar(140)  not null references item (name) on update cascade,
    item_name         varchar(200),
    supplier_part_no  varchar(140),
    qty               numeric(21,9) not null check (qty > 0),           -- nell'unità della riga
    uom               varchar(140)  not null references uom (name) on update cascade,
    stock_uom         varchar(140)  not null references uom (name) on update cascade,
    conversion_factor numeric(21,9) not null default 1 check (conversion_factor > 0),
    stock_qty         numeric(21,9) not null,                           -- qty × fattore
    rate              numeric(21,9) not null default 0 check (rate >= 0),  -- per unità della riga
    discount_pct      numeric(5,2)  not null default 0 check (discount_pct >= 0 and discount_pct <= 100),
    amount            numeric(21,9) not null default 0,
    vat_rate          numeric(5,2)  not null default 22,
    schedule_date     date          not null,
    warehouse         varchar(140)  not null references warehouse (name) on update cascade,
    received_qty      numeric(21,9) not null default 0,                 -- nell'unità della riga, al netto dei resi
    billed_amt        numeric(21,9) not null default 0,
    remarks           varchar(500)
);

create index idx_purchase_order_item_parent on purchase_order_item (parent);
create index idx_purchase_order_item_item on purchase_order_item (item_code);

-- ---------- Ricevimenti merce (Purchase Receipt) e resi al fornitore ----------
-- Confermato crea il suo movimento di magazzino (carico; per un reso, scarico).
create table purchase_receipt (
    name                   varchar(140)  primary key,                -- MAT-PRE-2026-00001
    supplier               varchar(140)  not null references supplier (name) on update cascade,
    posting_date           date          not null,
    set_warehouse          varchar(140)  not null references warehouse (name) on update cascade,
    supplier_delivery_note varchar(140),                             -- numero del DDT del fornitore
    is_return              boolean       not null default false,     -- reso al fornitore
    return_against         varchar(140)  references purchase_receipt (name) on update cascade,
    status                 varchar(12)   not null default 'Draft'
                           check (status in ('Draft', 'Completed', 'Cancelled')),
    total_qty              numeric(21,9) not null default 0,
    net_total              numeric(21,9) not null default 0,
    per_billed             numeric(6,2)  not null default 0,
    stock_entry            varchar(140)  references stock_entry (name) on update cascade,
    remarks                text,
    owner                  varchar(140),
    submitted_on           timestamptz,
    submitted_by           varchar(140),
    creation               timestamptz   not null default now(),
    modified               timestamptz   not null default now(),
    check (not is_return or return_against is not null)
);

create index idx_purchase_receipt_supplier on purchase_receipt (supplier);

create table purchase_receipt_item (
    name                uuid          primary key default gen_random_uuid(),
    parent              varchar(140)  not null references purchase_receipt (name) on update cascade on delete cascade,
    idx                 int           not null,
    item_code           varchar(140)  not null references item (name) on update cascade,
    item_name           varchar(200),
    qty                 numeric(21,9) not null check (qty > 0),     -- anche nei resi è positiva
    uom                 varchar(140)  not null references uom (name) on update cascade,
    stock_uom           varchar(140)  not null references uom (name) on update cascade,
    conversion_factor   numeric(21,9) not null default 1 check (conversion_factor > 0),
    stock_qty           numeric(21,9) not null,
    rate                numeric(21,9) not null default 0 check (rate >= 0),
    amount              numeric(21,9) not null default 0,
    vat_rate            numeric(5,2)  not null default 22,
    warehouse           varchar(140)  not null references warehouse (name) on update cascade,
    purchase_order      varchar(140)  references purchase_order (name) on update cascade,
    purchase_order_item uuid          references purchase_order_item (name) on delete set null,
    return_of           uuid          references purchase_receipt_item (name),   -- riga resa
    returned_qty        numeric(21,9) not null default 0,                         -- già resa al fornitore
    billed_amt          numeric(21,9) not null default 0,
    batch_no            varchar(140),
    expiry_date         date,
    serial_no           text,
    remarks             varchar(500)
);

create index idx_purchase_receipt_item_parent on purchase_receipt_item (parent);
create index idx_purchase_receipt_item_po on purchase_receipt_item (purchase_order_item);

alter table stock_entry
    add column purchase_receipt varchar(140) references purchase_receipt (name) on update cascade;

-- ---------- Fatture dei fornitori (Purchase Invoice) ----------
-- Draft (bozza), Submitted (registrata: da pagare finché resta un residuo), Cancelled.
-- Lo stato di pagamento (da pagare, in parte, pagata, scaduta) si calcola dal residuo.
create table purchase_invoice (
    name               varchar(140)  primary key,                    -- ACC-PINV-2026-00001
    supplier           varchar(140)  not null references supplier (name) on update cascade,
    bill_no            varchar(140)  not null,                       -- numero della fattura del fornitore
    bill_date          date          not null,
    posting_date       date          not null,                       -- registrazione
    due_date           date          not null,
    status             varchar(12)   not null default 'Draft'
                       check (status in ('Draft', 'Submitted', 'Cancelled')),
    net_total          numeric(21,9) not null default 0,             -- imponibile
    total_taxes        numeric(21,9) not null default 0,             -- IVA
    grand_total        numeric(21,9) not null default 0,
    outstanding_amount numeric(21,9) not null default 0,
    remarks            text,
    owner              varchar(140),
    submitted_on       timestamptz,
    submitted_by       varchar(140),
    creation           timestamptz   not null default now(),
    modified           timestamptz   not null default now(),
    check (posting_date >= bill_date),
    check (due_date >= bill_date)
);

create index idx_purchase_invoice_supplier on purchase_invoice (supplier);
-- la stessa fattura dello stesso fornitore non si registra due volte nello stesso anno
create unique index purchase_invoice_no_duplicates
    on purchase_invoice (supplier, upper(bill_no), extract(year from bill_date)) where status <> 'Cancelled';

-- Righe: articoli (anche da ordini e ricevimenti) o spese senza articolo (trasporto, servizi).
-- IVA per riga: aliquota oppure, con aliquota 0, la natura (N1 ... N7 della fattura elettronica).
create table purchase_invoice_item (
    name                  uuid          primary key default gen_random_uuid(),
    parent                varchar(140)  not null references purchase_invoice (name) on update cascade on delete cascade,
    idx                   int           not null,
    item_code             varchar(140)  references item (name) on update cascade,
    description           varchar(500)  not null,
    qty                   numeric(21,9) not null check (qty > 0),
    uom                   varchar(140)  references uom (name) on update cascade,
    rate                  numeric(21,9) not null,
    amount                numeric(21,9) not null,
    vat_rate              numeric(5,2)  not null default 22 check (vat_rate >= 0 and vat_rate < 100),
    vat_nature            varchar(4)    check (vat_nature is null or vat_nature ~ '^N[1-7](\.[0-9])?$'),
    purchase_order        varchar(140)  references purchase_order (name) on update cascade,
    purchase_order_item   uuid          references purchase_order_item (name) on delete set null,
    purchase_receipt      varchar(140)  references purchase_receipt (name) on update cascade,
    purchase_receipt_item uuid          references purchase_receipt_item (name) on delete set null,
    check (vat_rate > 0 or vat_nature is not null)
);

create index idx_purchase_invoice_item_parent on purchase_invoice_item (parent);

-- ---------- Pagamenti ai fornitori (Payment Entry, solo uscite) ----------
create table supplier_payment (
    name             varchar(140)  primary key,                      -- ACC-PAY-2026-00001
    purchase_invoice varchar(140)  not null references purchase_invoice (name) on update cascade,
    supplier         varchar(140)  not null references supplier (name) on update cascade,
    payment_date     date          not null,
    amount           numeric(21,9) not null check (amount > 0),
    mode_of_payment  varchar(20)   not null default 'Bonifico'
                     check (mode_of_payment in ('Bonifico', 'Contanti', 'Carta', 'Assegno', 'RiBa', 'Altro')),
    reference        varchar(140),                                   -- CRO, numero dell'assegno, ...
    remarks          varchar(500),
    owner            varchar(140),
    creation         timestamptz   not null default now()
);

create index idx_supplier_payment_invoice on supplier_payment (purchase_invoice);
