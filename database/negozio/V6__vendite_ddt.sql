-- Database del negozio: vendite, DDT e fatture ai clienti.
--
-- Struttura ispirata a ERPNext (DocType Company, Customer, Quotation, Sales Order, Delivery Note,
-- Sales Invoice, Payment Entry; Bin.reserved_qty), commit 8103266.
-- Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors.
-- Licenza GNU GPL v3, vedi backend/LICENSE.
-- Modificato: regole riprese dall'MVP "SGA" (offerte che diventano ordini, ordini evasi da DDT
-- e fatture, DDT con causale del trasporto, vettore, aspetto dei beni, colli e peso, scarico
-- del magazzino all'emissione del DDT, fattura differita TD24 dai DDT, fattura immediata TD01,
-- note di credito TD04, fattura elettronica FatturaPA FPR12, scadenzario clienti).

-- ---------- Dati dell'azienda (Company): chi emette DDT e fatture ----------
create table company (
    id              smallint      primary key default 1 check (id = 1),   -- riga unica
    company_name    varchar(200),                                         -- ragione sociale
    tax_id          varchar(30),                                          -- partita IVA
    fiscal_code     varchar(16),
    tax_regime      varchar(4)    not null default 'RF01'                 -- regime fiscale FatturaPA
                    check (tax_regime ~ '^RF(0[1-9]|1[0-9])$'),
    address_line    varchar(200),
    pincode         varchar(10),
    city            varchar(100),
    province        varchar(2)    check (province is null or province ~ '^[A-Z]{2}$'),
    country         varchar(2)    not null default 'IT' check (country ~ '^[A-Z]{2}$'),
    phone           varchar(50),
    email           varchar(200),
    pec             varchar(200),
    iban            varchar(34),
    rea_office      varchar(2)    check (rea_office is null or rea_office ~ '^[A-Z]{2}$'),  -- ufficio REA
    rea_number      varchar(20),
    sdi_progressive int           not null default 0,                     -- progressivo d'invio dei file XML
    modified        timestamptz   not null default now()
);

insert into company (id) values (1);

-- ---------- Impostazioni delle vendite ----------
alter table stock_settings
    add column selling_price_list   varchar(140) references price_list (name) on update cascade,
    add column default_payment_mode varchar(4)   not null default 'MP05'   -- bonifico
        check (default_payment_mode ~ '^MP[0-2][0-9]$'),
    add column over_delivery_allowance numeric(5,2) not null default 0
        check (over_delivery_allowance >= 0 and over_delivery_allowance <= 100);

update stock_settings set selling_price_list = 'Listino vendita'
where exists (select 1 from price_list where name = 'Listino vendita');

-- ---------- Clienti (Customer) ----------
create table customer (
    name                 varchar(140)  primary key,                  -- codice, es. CLI-00001
    customer_name        varchar(200)  not null,                     -- ragione sociale o nome e cognome
    is_individual        boolean       not null default false,       -- persona fisica (privato)
    first_name           varchar(60),                                -- per i privati: nella fattura elettronica
    last_name            varchar(60),
    country              varchar(2)    not null default 'IT' check (country ~ '^[A-Z]{2}$'),
    tax_id               varchar(30),
    fiscal_code          varchar(16),
    address_line         varchar(200),
    pincode              varchar(10),
    city                 varchar(100),
    province             varchar(2)    check (province is null or province ~ '^[A-Z]{2}$'),
    email                varchar(200),
    phone                varchar(50),
    pec                  varchar(200),
    sdi_code             varchar(7)    not null default '0000000' check (sdi_code ~ '^[A-Z0-9]{7}$'),
    contact_person       varchar(140),
    payment_days         int           not null default 0 check (payment_days between 0 and 365),
    payment_end_of_month boolean       not null default false,
    payment_mode         varchar(4)    check (payment_mode is null or payment_mode ~ '^MP[0-2][0-9]$'),
    discount_pct         numeric(5,2)  not null default 0 check (discount_pct >= 0 and discount_pct < 100),
    price_list           varchar(140)  references price_list (name) on update cascade,
    credit_limit         numeric(21,9) check (credit_limit is null or credit_limit >= 0),   -- fido
    notes                text,
    disabled             boolean       not null default false,
    creation             timestamptz   not null default now(),
    modified             timestamptz   not null default now(),
    check (not is_individual or (first_name is not null and last_name is not null))
);

create index idx_customer_name on customer (lower(customer_name));
create unique index customer_tax_id on customer (country, tax_id) where tax_id is not null;

-- ---------- Offerte (Quotation) ----------
-- Draft (bozza), Open (inviata al cliente), Ordered (accettata: è diventata un ordine),
-- Lost (rifiutata). "Scaduta" si calcola: inviata e oltre la validità.
create table quotation (
    name             varchar(140)  primary key,                      -- SAL-QTN-2026-00001
    customer         varchar(140)  not null references customer (name) on update cascade,
    transaction_date date          not null,
    valid_till       date          not null,
    status           varchar(10)   not null default 'Draft'
                     check (status in ('Draft', 'Open', 'Ordered', 'Lost')),
    lost_reason      varchar(500),
    total_qty        numeric(21,9) not null default 0,
    net_total        numeric(21,9) not null default 0,
    total_taxes      numeric(21,9) not null default 0,
    grand_total      numeric(21,9) not null default 0,
    remarks          text,
    owner            varchar(140),
    creation         timestamptz   not null default now(),
    modified         timestamptz   not null default now(),
    check (valid_till >= transaction_date)
);

create index idx_quotation_customer on quotation (customer);

create table quotation_item (
    name              uuid          primary key default gen_random_uuid(),
    parent            varchar(140)  not null references quotation (name) on update cascade on delete cascade,
    idx               int           not null,
    item_code         varchar(140)  not null references item (name) on update cascade,
    item_name         varchar(200),
    qty               numeric(21,9) not null check (qty > 0),
    uom               varchar(140)  not null references uom (name) on update cascade,
    stock_uom         varchar(140)  not null references uom (name) on update cascade,
    conversion_factor numeric(21,9) not null default 1 check (conversion_factor > 0),
    stock_qty         numeric(21,9) not null,
    rate              numeric(21,9) not null default 0 check (rate >= 0),     -- prezzo di listino per unità della riga
    discount_pct      numeric(5,2)  not null default 0 check (discount_pct >= 0 and discount_pct <= 100),
    amount            numeric(21,9) not null default 0,
    vat_rate          numeric(5,2)  not null default 22 check (vat_rate >= 0 and vat_rate < 100),
    vat_nature        varchar(4)    check (vat_nature is null or vat_nature ~ '^N[1-7](\.[0-9])?$'),
    remarks           varchar(500),
    check (vat_rate > 0 or vat_nature is not null)
);

create index idx_quotation_item_parent on quotation_item (parent);

-- ---------- Ordini clienti (Sales Order) ----------
-- Draft, To Deliver and Bill, To Deliver (fatturato, da consegnare), To Bill (consegnato,
-- da fatturare), Completed, Closed (chiuso a saldo), Cancelled.
create table sales_order (
    name             varchar(140)  primary key,                      -- SAL-ORD-2026-00001
    customer         varchar(140)  not null references customer (name) on update cascade,
    transaction_date date          not null,
    delivery_date    date          not null,                         -- consegna richiesta
    set_warehouse    varchar(140)  not null references warehouse (name) on update cascade,
    customer_po      varchar(140),                                   -- riferimento dell'ordine del cliente
    quotation        varchar(140)  references quotation (name) on update cascade,
    status           varchar(20)   not null default 'Draft'
                     check (status in ('Draft', 'To Deliver and Bill', 'To Deliver', 'To Bill', 'Completed',
                                       'Closed', 'Cancelled')),
    total_qty        numeric(21,9) not null default 0,
    net_total        numeric(21,9) not null default 0,
    total_taxes      numeric(21,9) not null default 0,
    grand_total      numeric(21,9) not null default 0,
    per_delivered    numeric(6,2)  not null default 0,
    per_billed       numeric(6,2)  not null default 0,
    remarks          text,
    owner            varchar(140),
    submitted_on     timestamptz,
    submitted_by     varchar(140),
    closed_on        timestamptz,
    closed_by        varchar(140),
    creation         timestamptz   not null default now(),
    modified         timestamptz   not null default now(),
    check (delivery_date >= transaction_date)
);

create index idx_sales_order_customer on sales_order (customer);
create index idx_sales_order_status on sales_order (status);

create table sales_order_item (
    name              uuid          primary key default gen_random_uuid(),
    parent            varchar(140)  not null references sales_order (name) on update cascade on delete cascade,
    idx               int           not null,
    item_code         varchar(140)  not null references item (name) on update cascade,
    item_name         varchar(200),
    qty               numeric(21,9) not null check (qty > 0),
    uom               varchar(140)  not null references uom (name) on update cascade,
    stock_uom         varchar(140)  not null references uom (name) on update cascade,
    conversion_factor numeric(21,9) not null default 1 check (conversion_factor > 0),
    stock_qty         numeric(21,9) not null,
    rate              numeric(21,9) not null default 0 check (rate >= 0),
    discount_pct      numeric(5,2)  not null default 0 check (discount_pct >= 0 and discount_pct <= 100),
    amount            numeric(21,9) not null default 0,
    vat_rate          numeric(5,2)  not null default 22 check (vat_rate >= 0 and vat_rate < 100),
    vat_nature        varchar(4)    check (vat_nature is null or vat_nature ~ '^N[1-7](\.[0-9])?$'),
    delivery_date     date          not null,
    warehouse         varchar(140)  not null references warehouse (name) on update cascade,
    delivered_qty     numeric(21,9) not null default 0,     -- nell'unità della riga, al netto dei resi
    billed_qty        numeric(21,9) not null default 0,     -- nell'unità della riga, al netto delle note di credito
    quotation_item    uuid          references quotation_item (name) on delete set null,
    remarks           varchar(500),
    check (vat_rate > 0 or vat_nature is not null)
);

create index idx_sales_order_item_parent on sales_order_item (parent);
create index idx_sales_order_item_item on sales_order_item (item_code);

-- ---------- Numerazione di DDT e fatture ----------
-- DDT e fatture si numerano in ordine di data e senza buchi: la bozza ha un nome provvisorio
-- (BOZZA-DDT-00001, BOZZA-FT-00001) e prende il numero vero all'emissione. Un documento emesso
-- si può riaprire (torna in bozza con il suo numero) o annullare (il numero resta, annullato).

-- ---------- Documenti di trasporto (Delivery Note) e resi dei clienti ----------
-- Draft, To Bill (emesso, da fatturare), Completed (fatturato, o causale non fatturabile,
-- o reso), Cancelled. L'emissione crea il movimento di scarico (carico per un reso).
create table delivery_note (
    name              varchar(140)  primary key,                     -- DDT-2026-00001
    customer          varchar(140)  not null references customer (name) on update cascade,
    posting_date      date          not null,
    set_warehouse     varchar(140)  not null references warehouse (name) on update cascade,
    transport_reason  varchar(30)   not null default 'Vendita'
                      check (transport_reason in ('Vendita', 'Conto visione', 'Conto lavorazione', 'Riparazione',
                                                  'Omaggio', 'Reso', 'Altro')),
    ship_name         varchar(200),                                  -- destinazione diversa dalla sede
    ship_address      varchar(200),
    ship_pincode      varchar(10),
    ship_city         varchar(100),
    ship_province     varchar(2)    check (ship_province is null or ship_province ~ '^[A-Z]{2}$'),
    ship_country      varchar(2)    check (ship_country is null or ship_country ~ '^[A-Z]{2}$'),
    transport_by      varchar(12)   not null default 'Mittente'
                      check (transport_by in ('Mittente', 'Destinatario', 'Vettore')),
    carrier           varchar(200),                                  -- vettore
    freight_terms     varchar(10)   check (freight_terms is null or freight_terms in ('Franco', 'Assegnato')),
    goods_appearance  varchar(100),                                  -- aspetto esteriore dei beni
    packages          int           check (packages is null or packages >= 0),
    gross_weight      numeric(12,3) check (gross_weight is null or gross_weight >= 0),
    net_weight        numeric(12,3) check (net_weight is null or net_weight >= 0),
    transport_start   timestamptz,                                   -- data e ora di inizio del trasporto
    is_return         boolean       not null default false,          -- reso del cliente: la merce rientra
    return_against    varchar(140)  references delivery_note (name) on update cascade,
    status            varchar(10)   not null default 'Draft'
                      check (status in ('Draft', 'To Bill', 'Completed', 'Cancelled')),
    total_qty         numeric(21,9) not null default 0,
    net_total         numeric(21,9) not null default 0,
    total_taxes       numeric(21,9) not null default 0,
    grand_total       numeric(21,9) not null default 0,
    total_cost        numeric(21,9) not null default 0,             -- costo della merce uscita (dal registro)
    per_billed        numeric(6,2)  not null default 0,
    stock_entry       varchar(140)  references stock_entry (name) on update cascade,
    remarks           text,
    owner             varchar(140),
    submitted_on      timestamptz,
    submitted_by      varchar(140),
    creation          timestamptz   not null default now(),
    modified          timestamptz   not null default now(),
    check (not is_return or return_against is not null)
);

create index idx_delivery_note_customer on delivery_note (customer);
create index idx_delivery_note_status on delivery_note (status);

create table delivery_note_item (
    name              uuid          primary key default gen_random_uuid(),
    parent            varchar(140)  not null references delivery_note (name) on update cascade on delete cascade,
    idx               int           not null,
    item_code         varchar(140)  not null references item (name) on update cascade,
    item_name         varchar(200),
    qty               numeric(21,9) not null check (qty > 0),       -- anche nei resi è positiva
    uom               varchar(140)  not null references uom (name) on update cascade,
    stock_uom         varchar(140)  not null references uom (name) on update cascade,
    conversion_factor numeric(21,9) not null default 1 check (conversion_factor > 0),
    stock_qty         numeric(21,9) not null,
    rate              numeric(21,9) not null default 0 check (rate >= 0),
    discount_pct      numeric(5,2)  not null default 0 check (discount_pct >= 0 and discount_pct <= 100),
    amount            numeric(21,9) not null default 0,
    vat_rate          numeric(5,2)  not null default 22 check (vat_rate >= 0 and vat_rate < 100),
    vat_nature        varchar(4)    check (vat_nature is null or vat_nature ~ '^N[1-7](\.[0-9])?$'),
    warehouse         varchar(140)  not null references warehouse (name) on update cascade,
    sales_order       varchar(140)  references sales_order (name) on update cascade,
    so_detail         uuid          references sales_order_item (name) on delete set null,
    return_of         uuid          references delivery_note_item (name),
    returned_qty      numeric(21,9) not null default 0,
    billed_qty        numeric(21,9) not null default 0,
    batch_no          varchar(140),                                  -- lotto (indicato o scelto in FEFO)
    batch_detail      text,                                          -- "LOTTO=quantità;..." se la riga è uscita da più lotti
    serial_no         text,
    incoming_rate     numeric(21,9) not null default 0,              -- costo per unità di magazzino all'uscita
    remarks           varchar(500),
    check (vat_rate > 0 or vat_nature is not null)
);

create index idx_delivery_note_item_parent on delivery_note_item (parent);
create index idx_delivery_note_item_so on delivery_note_item (so_detail);

-- ---------- Fatture ai clienti (Sales Invoice) e note di credito ----------
-- document_type: TD01 fattura (immediata), TD24 fattura differita dai DDT, TD04 nota di credito.
-- Draft, Submitted (emessa), Cancelled. Lo stato dell'incasso si calcola dal residuo.
create table sales_invoice (
    name               varchar(140)  primary key,                    -- FT-2026-00001, NC-2026-00001
    customer           varchar(140)  not null references customer (name) on update cascade,
    document_type      varchar(4)    not null default 'TD01' check (document_type in ('TD01', 'TD24', 'TD04')),
    posting_date       date          not null,
    due_date           date          not null,
    payment_mode       varchar(4)    not null default 'MP05' check (payment_mode ~ '^MP[0-2][0-9]$'),
    update_stock       boolean       not null default false,         -- fattura accompagnatoria: scarica il magazzino
    set_warehouse      varchar(140)  references warehouse (name) on update cascade,
    return_against     varchar(140)  references sales_invoice (name) on update cascade,   -- nota di credito: fattura rettificata
    customer_po        varchar(140),
    status             varchar(12)   not null default 'Draft'
                       check (status in ('Draft', 'Submitted', 'Cancelled')),
    net_total          numeric(21,9) not null default 0,
    total_taxes        numeric(21,9) not null default 0,
    grand_total        numeric(21,9) not null default 0,
    stamp_duty         numeric(21,9) not null default 0,             -- bollo virtuale (2 € sopra 77,47 € esenti)
    outstanding_amount numeric(21,9) not null default 0,
    total_cost         numeric(21,9) not null default 0,             -- costo della merce (per il margine)
    stock_entry        varchar(140)  references stock_entry (name) on update cascade,
    sdi_file_name      varchar(60),                                  -- IT01234567890_0000A.xml
    sdi_sent_on        timestamptz,                                  -- segnata come inviata allo SDI: non si riapre più
    remarks            text,                                         -- causale
    owner              varchar(140),
    submitted_on       timestamptz,
    submitted_by       varchar(140),
    creation           timestamptz   not null default now(),
    modified           timestamptz   not null default now(),
    check (due_date >= posting_date),
    check (document_type <> 'TD04' or return_against is not null),
    check (not update_stock or document_type = 'TD01')
);

create index idx_sales_invoice_customer on sales_invoice (customer);
create index idx_sales_invoice_status on sales_invoice (status);

create table sales_invoice_item (
    name              uuid          primary key default gen_random_uuid(),
    parent            varchar(140)  not null references sales_invoice (name) on update cascade on delete cascade,
    idx               int           not null,
    item_code         varchar(140)  references item (name) on update cascade,
    description       varchar(1000) not null,
    qty               numeric(21,9) not null check (qty > 0),
    uom               varchar(140)  references uom (name) on update cascade,
    stock_uom         varchar(140)  references uom (name) on update cascade,
    conversion_factor numeric(21,9) not null default 1 check (conversion_factor > 0),
    stock_qty         numeric(21,9) not null default 0,
    rate              numeric(21,9) not null,
    discount_pct      numeric(5,2)  not null default 0 check (discount_pct >= 0 and discount_pct <= 100),
    amount            numeric(21,9) not null,
    vat_rate          numeric(5,2)  not null default 22 check (vat_rate >= 0 and vat_rate < 100),
    vat_nature        varchar(4)    check (vat_nature is null or vat_nature ~ '^N[1-7](\.[0-9])?$'),
    warehouse         varchar(140)  references warehouse (name) on update cascade,
    sales_order       varchar(140)  references sales_order (name) on update cascade,
    so_detail         uuid          references sales_order_item (name) on delete set null,
    delivery_note     varchar(140)  references delivery_note (name) on update cascade,
    dn_detail         uuid          references delivery_note_item (name) on delete set null,
    return_of         uuid          references sales_invoice_item (name),   -- riga stornata dalla nota di credito
    batch_no          varchar(140),
    batch_detail      text,
    serial_no         text,
    incoming_rate     numeric(21,9) not null default 0,             -- costo per unità di magazzino
    check (vat_rate > 0 or vat_nature is not null)
);

create index idx_sales_invoice_item_parent on sales_invoice_item (parent);
create index idx_sales_invoice_item_dn on sales_invoice_item (dn_detail);
create index idx_sales_invoice_item_so on sales_invoice_item (so_detail);

alter table stock_entry
    add column delivery_note varchar(140) references delivery_note (name) on update cascade,
    add column sales_invoice varchar(140) references sales_invoice (name) on update cascade;

-- ---------- Incassi dai clienti (Payment Entry, solo entrate) ----------
-- Residuo di una fattura = totale − incassi − note di credito emesse che la rettificano.
-- Se diventa negativo il cliente è a credito: il rimborso si registra con importo negativo.
create table customer_payment (
    name            varchar(140)  primary key,                       -- ACC-REC-2026-00001
    sales_invoice   varchar(140)  not null references sales_invoice (name) on update cascade,
    customer        varchar(140)  not null references customer (name) on update cascade,
    payment_date    date          not null,
    amount          numeric(21,9) not null check (amount <> 0),   -- negativo: rimborso al cliente
    mode_of_payment varchar(20)   not null default 'Bonifico'
                    check (mode_of_payment in ('Bonifico', 'Contanti', 'Carta', 'Assegno', 'RiBa', 'Compensazione',
                                               'Altro')),
    reference       varchar(140),
    remarks         varchar(500),
    owner           varchar(140),
    creation        timestamptz   not null default now()
);

create index idx_customer_payment_invoice on customer_payment (sales_invoice);
