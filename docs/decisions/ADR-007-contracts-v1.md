# ADR-007 — Contrats d'événements et REST versionnés

- **Statut :** Acceptée pour le contrat; écarts existants consignés.
- **Contexte :** Les services, le simulateur et le frontend doivent échanger
  des événements versionnés sans partager de base ni confondre réception,
  validation et application. La prédiction est un échange REST entre
  `forecast-service` et `activity-service`.
- **Décisions :**
  - Définir les événements métier canoniques avec JSON Schema
    Draft 2020-12 sous `contracts/events/v1/`. L'enveloppe distingue
    `eventId`, `traceId`, `sourceId`, `serviceCode`, `sequence`,
    `occurredAt` et `payload`.
  - Autoriser uniquement `MED`, `SUR` et `PED` dans les événements métier.
    `serviceCode` est la clé Kafka. Les heartbeats utilisent leur topic dédié
    et `sequence: null`, donc n'avancent pas l'ordre métier.
  - Décrire les topics et les règles de traitement dans
    `docs/integration/`. Les topics v1 et les schémas fermés n'acceptent pas
    implicitement une version inconnue.
  - Décrire les API REST existantes et futures dans un OpenAPI 3.1 partagé.
    Les opérations futures sont identifiées comme non implémentées. Le
    chapitre 4 reste la source pour les entrées, quatre horizons et
    l'idempotence des prévisions.
  - Valider automatiquement les schémas, exemples et OpenAPI par
    `contracts/validate_contracts.py`.
- **Incompatibilités constatées :**
  - Le référentiel initial et les DTO actuels utilisent `CHI` pour la
    chirurgie; le contrat canonique demande `SUR`. Le schéma de compatibilité
    `reference-changed.schema.json` accepte provisoirement `CHI` uniquement
    sur `hospital.reference.changed.v1` et impose de le normaliser en `SUR`
    avant un événement métier. Une migration du référentiel doit être planifiée
    explicitement; cette ADR ne modifie pas les données ni l'API existantes.
  - `ReferenceChangedEvent` publie `eventId`, `eventType`, `serviceCode`,
    `sourceCode` facultatif, `version`, `occurredAt` et `payload`. Il manque
    `schemaVersion`, `traceId`, `sourceId` et `sequence`; son `version` est la
    version optimiste de l'agrégat, pas une version de schéma ou séquence. Sa
    forme actuelle est donc documentée séparément et n'est pas déclarée
    conforme à l'enveloppe métier.
  - Les routes `/api/reference/**`, `/internal/reference/snapshot`,
    `/api/dashboard/**`, `/api/history/**`, `/api/events/**` et
    `/api/quality/**` sont les routes existantes de la Gateway. Le contrat
    `/api/services/{code}/forecasts/latest` et les routes internes de
    prédiction ne sont pas encore routés ni implémentés. Aucune route n'est
    ajoutée à la Gateway à cette étape.
- **Conséquences :** Les exemples incluent les messages réellement publiés par
  le référentiel pour rendre l'écart vérifiable. Les consommateurs canoniques
  rejettent les codes hors `MED`/`SUR`/`PED`; le connecteur référentiel doit
  traiter `CHI` comme compatibilité, pas comme code canonique. Aucun
  microservice ni le code de prédiction n'est modifié par cette décision.
- **Évolutions futures :** Résoudre le code chirurgie et migrer l'outbox vers
  l'enveloppe partagée dans une tâche dédiée, puis retirer le schéma legacy
  après déploiement coordonné. Tout changement cassant de contrat passe à un
  topic et un schéma majeurs v2.
