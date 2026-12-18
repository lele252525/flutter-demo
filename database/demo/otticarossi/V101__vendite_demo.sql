-- Dati demo di Ottica Rossi per le vendite: applicati SOLO in sviluppo e nei test.
-- I dati dell'azienda servono a emettere DDT e fatture elettroniche di prova.
update company set company_name = 'Ottica Rossi Srl', tax_id = '01234567897', fiscal_code = '01234567897',
    tax_regime = 'RF01', address_line = 'Via Garibaldi 12', pincode = '20121', city = 'Milano', province = 'MI',
    country = 'IT', phone = '02 1234567', email = 'negozio@otticarossi.example', pec = 'otticarossi@pec.example',
    iban = 'IT60X0542811101000000123456', rea_office = 'MI', rea_number = '1234567'
where id = 1;

insert into customer (name, customer_name, country, tax_id, address_line, pincode, city, province, email, sdi_code,
                      payment_days, payment_end_of_month, payment_mode, discount_pct)
values ('CLI-00001', 'Studio Optometrico Verdi Snc', 'IT', '02987654320', 'Corso Francia 45', '10138', 'Torino', 'TO',
        'amministrazione@studioverdi.example', 'M5UXCR1', 30, true, 'MP05', 5),
       ('CLI-00002', 'Centro Vista Bergamo Srl', 'IT', '08123456702', 'Via XX Settembre 8', '24122', 'Bergamo', 'BG',
        'ordini@centrovista.example', '0000000', 60, true, 'MP12', 0);

insert into customer (name, customer_name, is_individual, first_name, last_name, country, fiscal_code, address_line,
                      pincode, city, province, phone)
values ('CLI-00003', 'Laura Neri', true, 'Laura', 'Neri', 'IT', 'NRELRA85M41F205Z', 'Via Padova 3', '20127',
        'Milano', 'MI', '333 1234567');

-- i codici CLI-00001..3 sono già usati: il contatore della numerazione parte da 3
insert into series (name, current) values ('CLI-', 3)
on conflict (name) do update set current = greatest(series.current, 3);
