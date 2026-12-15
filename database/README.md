# database/

Tutto lo schema dei database del progetto, in SQL. È l'unico posto in cui si
modificano le tabelle.

| Cartella | Database | Usato da | Stato |
|---|---|---|---|
| [`catalogo/`](catalogo/) | `auth_catalog`: negozi, indirizzi dei database, utenti commercianti, ruoli; amministratori e registro del portale (`V2`) | `microservizio/` (Quarkus) | ✅ pronto |
| [`negozio/`](negozio/) | `tenant_<slug>`: un database **per ogni negozio** con categorie, prodotti, promozioni | `backend/` (Spring Boot) | ✅ pronto |
| [`demo/<slug>/`](demo/) | Prodotti demo di Ottica Rossi e Boutique Anna | `backend/`, **solo sviluppo e test** | ✅ |
| [`docker-init/`](docker-init/) | Crea catalogo e database demo con i loro utenti nel Postgres di `docker-compose.yml` | Docker, solo al primo avvio | ✅ |

## Come vengono applicate le migrazioni

Si usa **Flyway**: ogni file `V<numero>__<descrizione>.sql` viene applicato una
sola volta, in ordine.

- **Catalogo:** il microservizio include `database/catalogo/` al momento della
  compilazione (vedi `microservizio/pom.xml`) e applica le migrazioni all'avvio.
- **Negozi:** il backend applica `database/negozio/` a **ogni** database di
  negozio, la prima volta che il negozio riceve una richiesta dopo l'avvio.
  In sviluppo aggiunge `database/demo/<slug>/`.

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

## Postgres in sviluppo

```powershell
docker compose up -d      # dalla cartella principale; Postgres sulla porta 5433
docker compose down -v    # cancella tutto: al prossimo avvio i database si ricreano da zero
```

La porta è **5433** (non 5432) per non entrare in conflitto con un Postgres già
installato sul PC. Ogni negozio ha un utente Postgres che può collegarsi **solo**
al proprio database.
