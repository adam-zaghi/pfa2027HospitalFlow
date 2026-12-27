# ADR-009 — Notifications WebSocket MVP

Les contrats existants ne définissent pas de destination STOMP. Le MVP utilise
donc l'endpoint `/ws` et la destination `/topic/activity`. Le frontend se
connecte uniquement via `api-gateway` (`ws://localhost:8080/ws` en local) et
lit d'abord le snapshot REST ; chaque notification porte `serviceCode`,
`stateVersion` et les compteurs d'occupation pour actualiser le service concerné.

`activity-service` utilise le broker simple de Spring, adapté à une instance.
Le processeur prépare un état immuable dans la transaction et
`@TransactionalEventListener(AFTER_COMMIT)` ne le diffuse qu'après validation
PostgreSQL. Une opération rejetée, différée ou dupliquée n'émet aucun message.
La diffusion n'est pas persistée : la reprise des notifications manquées et la
synchronisation entre instances restent au backlog.

En développement local seulement, `ANGULAR_LOCAL_ORIGIN` définit l'origine
autorisée par la Gateway et par l'endpoint WebSocket d'activité ; la valeur par
défaut est `http://localhost:4200`. Le profil Docker n'active pas cette règle
de développement.
