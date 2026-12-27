# Vue d’ensemble de l’architecture

Le système suit les mouvements hospitaliers des services de médecine,
chirurgie et pédiatrie. Le simulateur publie des événements bruts dans Kafka ;
`quality-service` les contrôle et publie les événements acceptés. Les services
métier communiquent par événements Kafka ou par API, sans accès direct aux
bases appartenant à d’autres services.

```mermaid
flowchart LR
    SIM["Simulateur Python"] -->|événements bruts| KRAW[("Kafka — événements bruts")]
    KRAW --> QUALITY["quality-service"]
    QUALITY -->|événements acceptés| KVALID[("Kafka — événements validés")]
    KVALID --> ACTIVITY["activity-service"]

    REF["reference-service"] -->|référentiel versionné| KREF[("Kafka — référentiel")]
    KREF --> QUALITY
    KREF --> ACTIVITY
    ACTIVITY -->|signaux métier| KALERT[("Kafka — signaux")]
    QUALITY -->|anomalies et qualité| KALERT
    KALERT --> ALERT["alert-service"]

    GATEWAY["api-gateway"] --> AUTH["auth-service"]
    GATEWAY --> REF["reference-service"]
    GATEWAY --> QUALITY
    GATEWAY --> ACTIVITY
    GATEWAY --> ALERT["alert-service"]
    WEB["Frontend Angular"] <-->|REST et WebSocket| GATEWAY

    AUTH --> DBA[("PostgreSQL — hf_auth")]
    REF --> DBR[("PostgreSQL — hf_reference")]
    QUALITY --> DBQ[("PostgreSQL — hf_quality")]
    ACTIVITY --> DBAC[("PostgreSQL — hf_activity")]
    ALERT --> DBAL[("PostgreSQL — hf_alert")]

    FORECAST["forecast-service Python"] <-->|REST interne seulement| ACTIVITY
```

## Propriété et échanges

- `auth-service`, `reference-service`, `quality-service`, `activity-service`
  et `alert-service` possèdent chacun leur base (`hf_auth`, `hf_reference`,
  `hf_quality`, `hf_activity` et `hf_alert`). Dans le prototype, ces bases
  peuvent résider sur une même instance PostgreSQL.
- Un service ne lit ni n’écrit directement dans la base d’un autre service.
  Les événements Kafka et API REST sont les frontières d’intégration.
- Le navigateur passe par `api-gateway`. Les calculs métier restent côté
  backend ; les notifications temps réel sont relayées après enregistrement de
  l’état correspondant.
- `forecast-service` demande à `activity-service` ses entrées de prédiction et
  lui transmet ses résultats par REST. Il n’utilise ni Kafka ni un accès direct
  à `hf_activity`. Les prévisions restent des estimations séparées des
  observations.

## État du repository

Ce diagramme décrit l’architecture cible, pas un système applicatif déjà
déployable fonctionnellement. L’infrastructure locale PostgreSQL/Kafka est
définie dans `infrastructure/docker-compose.yml` et a été validée avec Docker
Desktop. `reference-service` possède ses migrations, son API de référentiel et
son outbox Kafka transactionnel. `quality-service` valide et relaie les
événements acceptés ; `activity-service` possède l'état courant et les lectures
REST de son MVP. Les parcours complets restent à réaliser. Aucun code Python de prédiction n’a été trouvé ; ses contrats REST
sont décrits au chapitre 4 du cahier des charges.

Les contrats d'événements JSON Schema v1 et les API OpenAPI partagées sont
décrits dans [`contracts/`](../../contracts/), avec les responsabilités des
topics et les règles d'idempotence dans
[`docs/integration/`](../integration/). Les opérations qui n'ont pas encore
de service ou de route configurée y sont explicitement signalées comme
contrats futurs.
