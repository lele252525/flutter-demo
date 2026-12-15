# database/

Tutto lo schema dei database del progetto, in SQL. È l'unico posto in cui si
modificano le tabelle.

| Cartella | Database | Usato da | Stato |
|---|---|---|---|
| [`catalogo/`](catalogo/) | `auth_catalog`: negozi, indirizzi dei database, utenti commercianti, ruoli | `microservizio/` (Quarkus) | ✅ pronto |
| `negozio/` | `tenant_<slug>`: un database **per ogni negozio** con prodotti, categorie, promozioni, clienti | `backend/` (Spring Boot) | prossimo passo |

## Come vengono applicate le migrazioni

Si usa **Flyway**: ogni file `V<numero>__<descrizione>.sql` viene applicato una
sola volta, in ordine.

- **Catalogo:** il microservizio include `database/catalogo/` al momento della
  compilazione (vedi `microservizio/pom.xml`) e applica le migrazioni all'avvio.
- **Negozi:** il backend applicherà `database/negozio/` a **ogni** database di
  negozio.

> Regola: una migrazione già applicata **non si modifica mai**. Per cambiare
> qualcosa si aggiunge un nuovo file `V2__...sql`.

## Organizzazione sul server

```
Server Postgres
├── auth_catalog          ← catalogo (solo il microservizio)
├── tenant_otticarossi    ← un database per negozio, con un utente Postgres dedicato
├── tenant_boutiqueanna
└── ...
```

Quando un negozio avrà bisogno di un server tutto suo, basterà spostare il suo
database e aggiornare `tenant_datasource` nel catalogo.
