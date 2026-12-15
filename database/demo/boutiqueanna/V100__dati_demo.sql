-- Dati demo di Boutique Anna: applicati SOLO in sviluppo e nei test.
insert into category (id, name, position) values
    ('22222222-0000-0000-0000-000000000001', '{"it": "Accessori", "en": "Accessories"}', 1);

insert into product (category_id, sku, name, description, price, visible) values
    ('22222222-0000-0000-0000-000000000001', 'BOR-PEL-01',
     '{"it": "Borsa in pelle", "en": "Leather bag"}', '{}', 120.00, true),
    ('22222222-0000-0000-0000-000000000001', 'FOU-SET-01',
     '{"it": "Foulard di seta", "en": "Silk scarf"}', '{}', 45.00, true);
