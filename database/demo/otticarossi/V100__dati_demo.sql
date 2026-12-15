-- Dati demo di Ottica Rossi: applicati SOLO in sviluppo e nei test.
insert into category (id, name, position) values
    ('11111111-0000-0000-0000-000000000001', '{"it": "Occhiali", "en": "Glasses"}', 1),
    ('11111111-0000-0000-0000-000000000002', '{"it": "Lenti", "en": "Lenses"}', 2);

insert into product (category_id, sku, name, description, price, visible) values
    ('11111111-0000-0000-0000-000000000001', 'OCC-SOLE-01',
     '{"it": "Occhiali da sole", "en": "Sunglasses"}',
     '{"it": "Lenti polarizzate, protezione UV400", "en": "Polarized lenses, UV400 protection"}', 89.00, true),
    ('11111111-0000-0000-0000-000000000002', 'LEN-MENS-30',
     '{"it": "Lenti a contatto mensili"}', '{}', 25.50, true),
    ('11111111-0000-0000-0000-000000000001', 'MON-TIT-02',
     '{"it": "Montatura in titanio", "en": "Titanium frame"}', '{}', 149.00, false);

insert into promotion (title, body, valid_from, valid_to) values
    ('{"it": "Sconto 20% sugli occhiali da sole", "en": "20% off sunglasses"}',
     '{"it": "Solo per questo mese, in negozio", "en": "This month only, in store"}',
     now() - interval '1 day', now() + interval '30 days');
