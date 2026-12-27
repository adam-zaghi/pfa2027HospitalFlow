# Contrats partagés HospitalFlow

Ce répertoire contient les contrats d'intégration versionnés, pas des
implémentations de services. Les contrats métier canoniques sont sous
`events/v1/`; les API REST sont décrites dans `openapi/hospitalflow-api.yaml`.
Le cahier des charges révisé reste la référence fonctionnelle, en particulier
son chapitre 4 pour la prédiction.

## Événements

`business-event.schema.json` définit l'enveloppe commune et les sept types
métier. `reference-changed.schema.json` décrit séparément la forme réellement
publiée aujourd'hui par `reference-service`. Les schémas de résultats et de
changements d'état décrivent les messages internes des topics correspondants.
Les exemples `valid/` et `invalid/` sont vérifiés automatiquement ; les cas de
`semantic/` sont valides selon JSON Schema mais illustrent un rejet qui dépend
de l'état métier ou du registre d'idempotence.

Un contrat de schéma `1.0.0` correspond au majeur `v1`. Les objets sont fermés
pour repérer les champs inattendus. En conséquence, une modification de forme,
de sémantique ou de validation impose une nouvelle version majeure et un
nouveau topic `v2`; un changement de documentation sans effet sur la
validation peut rester dans `v1`.

Les événements métier canoniques n'acceptent que `MED`, `SUR` et `PED`.
`CHI` n'est accepté que par le schéma de compatibilité de l'outbox référentiel
actuelle ; il doit être normalisé en `SUR` avant d'entrer dans les topics
d'événements métier.

## API REST

L'OpenAPI regroupe les API existantes et les contrats futurs, avec `x-owner`
sur chaque opération. Les routes `/api/reference/**` et
`/internal/reference/snapshot` reflètent `reference-service`. Les routes
d'activité et `GET /api/events` sont implémentées. La consultation des anomalies
de qualité et les routes de prévision restent des contrats futurs. En
particulier, la route publique des prévisions et les deux routes internes de
prédiction ne sont pas encore implémentées ni routées.

## Validation locale sous Windows PowerShell

Depuis la racine du repository, créer un environnement Python local si
souhaité, installer les dépendances de validation, puis vérifier les schémas,
les exemples et les documents OpenAPI :

```powershell
if (-not (Test-Path .\.venv\Scripts\python.exe)) { python -m venv .venv }
& .\.venv\Scripts\python.exe -m pip install -r .\contracts\requirements.txt
& .\.venv\Scripts\python.exe .\contracts\validate_contracts.py
```

Le script confirme les sept types canoniques, les cas négatifs attendus,
l'exemple legacy du référentiel, les cas sémantiquement rejetables et la
validité structurelle de chaque document OpenAPI.

Voir aussi :

- [`../docs/integration/kafka-topics.md`](../docs/integration/kafka-topics.md)
- [`../docs/integration/event-processing.md`](../docs/integration/event-processing.md)
- [`../docs/decisions/ADR-007-contracts-v1.md`](../docs/decisions/ADR-007-contracts-v1.md)
