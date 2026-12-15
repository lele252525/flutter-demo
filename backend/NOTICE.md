# Provenienza del codice e licenza

Il **backend dei negozi** (questa cartella) è distribuito con licenza
**GNU General Public License v3.0** (testo completo in [LICENSE](LICENSE)).

## Codice tradotto da ERPNext

Il gestionale (pacchetto `it.appnegozi.shop.erp` e le migrazioni
`database/negozio/V2__*` e seguenti) è una **traduzione in Java 21 / Spring
Boot 4** di parti di **ERPNext**:

- progetto: https://github.com/frappe/erpnext
- versione di riferimento: commit `8103266` (15/12/2026)
- Copyright (c) Frappe Technologies Pvt. Ltd. and Contributors
- licenza originale: GNU General Public License v3

**Modifiche rispetto all'originale** (come richiesto dalla GPL-3.0, sezione 5):
il codice Python del framework Frappe e dei DocType di ERPNext è stato tradotto
in Java 21; la persistenza usa PostgreSQL con SQL esplicito (`JdbcClient`) al
posto dell'ORM di Frappe; un database per negozio invece del multi-azienda;
commenti e messaggi in italiano. Ogni file tradotto indica nell'intestazione
il file ERPNext da cui deriva.

## Cosa comporta la GPL-3.0

Chi riceve questo software (anche modificato) ha diritto al codice sorgente
e a usarlo, modificarlo e ridistribuirlo alle stesse condizioni.

Il **microservizio** (`microservizio/`) e l'**app** (`app/`) sono programmi
separati che comunicano con il backend via rete: non derivano da ERPNext e
non sono coperti da questa licenza.
