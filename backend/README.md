# backend/

API dei negozi in **Java 21 + Spring Boot 4**: prodotti, categorie,
promozioni, clienti. *(Prossimo passo, non ancora sviluppato.)*

- **Un solo backend multi-tenant**, senza stato in memoria: sotto carico si
  avviano più copie dietro un bilanciatore.
- Per ogni richiesta legge il token JWT emesso da `microservizio/` (verificato
  con la chiave pubblica su `/.well-known/jwks.json`) e da lì ricava il negozio.
- Chiede a `microservizio/` (API interna) dove si trova il database del negozio e
  apre una piccola connection pool dedicata, solo quando serve.
- Un negozio molto grande potrà avere una copia dedicata: basta cambiare il suo
  `api_base_url` nel catalogo, e l'app la seguirà da sola.
