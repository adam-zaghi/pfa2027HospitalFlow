# ADR-002 — Propriété des données et bases isolées

- **Statut :** Acceptée
- **Contexte :** Les services métier doivent évoluer sans couplage à la
  structure interne des autres services et l’état hospitalier doit rester
  traçable.
- **Décision :** Chaque service métier possède sa base PostgreSQL dédiée :
  `auth-service` (`hf_auth`), `reference-service` (`hf_reference`),
  `quality-service` (`hf_quality`), `activity-service` (`hf_activity`) et
  `alert-service` (`hf_alert`). Une seule instance PostgreSQL peut héberger ces
  bases pour le prototype. Les échanges interservices passent par REST ou
  Kafka ; les entités JPA et les accès directs aux bases ne franchissent pas
  ces frontières.
- **Conséquences :** Les transactions atomiques sont locales à un service. Les
  migrations sont gérées par Flyway dans le service propriétaire. Les
  consommateurs Kafka doivent traiter les redéliveries de manière idempotente.
