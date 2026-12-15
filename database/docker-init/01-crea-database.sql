-- =====================================================================
-- Eseguito da Postgres in Docker SOLO al primo avvio (volume vuoto).
-- Crea il catalogo e i database dei negozi demo, ognuno con un utente
-- dedicato che può collegarsi solo al proprio database.
-- Password di SVILUPPO: le stesse che il microservizio salva cifrate nel
-- catalogo ("dev-<slug>"). In produzione si usano password generate.
-- Le tabelle NON si creano qui: le crea Flyway (database/catalogo e
-- database/negozio) all'avvio dei servizi.
-- =====================================================================

-- Catalogo (microservizio)
create role auth_catalog login password 'dev-auth_catalog';
create database auth_catalog owner auth_catalog;
revoke connect on database auth_catalog from public;

-- Negozio demo: Ottica Rossi
create role tenant_otticarossi login password 'dev-otticarossi';
create database tenant_otticarossi owner tenant_otticarossi;
revoke connect on database tenant_otticarossi from public;

-- Negozio demo: Boutique Anna
create role tenant_boutiqueanna login password 'dev-boutiqueanna';
create database tenant_boutiqueanna owner tenant_boutiqueanna;
revoke connect on database tenant_boutiqueanna from public;
