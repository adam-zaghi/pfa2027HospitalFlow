# Contrats des topics Kafka

Les topics sont initialisés par
[`infrastructure/docker-compose.yml`](../../infrastructure/docker-compose.yml)
avec trois partitions et un facteur de réplication de 1. Ces paramètres sont
adaptés au développement local, pas à une haute disponibilité. Pour les
événements métier, `serviceCode` est la clé Kafka : tous les événements d'un
même service arrivent dans la même partition, dans l'ordre de publication du
broker.

Les propriétaires et consommateurs ci-dessous décrivent les contrats cibles.
À ce stade, le seul producteur métier implémenté est `reference-service` sur
`hospital.reference.changed.v1`; les autres applications n'ont pas encore
leurs consommateurs Kafka métier.

Il n'existe aucun topic de prédiction : `forecast-service` communiquera
exclusivement avec `activity-service` par les trois API REST du chapitre 4.

| Topic | Producteur → consommateurs | Clé Kafka | Structure / responsabilité |
| --- | --- | --- | --- |
| `hospital.raw.v1` | `simulator` → `quality-service` | `serviceCode` si l'enveloppe est lisible ; sinon clé source existante | Événements métier bruts : `business-event.schema.json`. Point d'entrée des `INITIAL_STATE`, `ADMISSION`, `DISCHARGE`, `REQUEST_CREATED`, `REQUEST_CANCELLED` et `CAPACITY_CHANGED`. Les heartbeats passent par leur topic dédié. |
| `hospital.validated.v1` | `quality-service` → `activity-service` | `serviceCode` | Même enveloppe canonique v1, après validation technique et normalisation. Ce topic ne signifie pas que l'événement a été appliqué à l'état métier. |
| `hospital.quality.result.v1` | `quality-service` → `simulator`, `alert-service` et observabilité | `serviceCode` si connu, sinon clé d'origine ou `eventId` | Accusé de validation/rejet avec `resultId`, l'`eventId` source quand décodable, `receivedAt`, état et codes d'erreur : `quality-result.schema.json`. |
| `hospital.reference.changed.v1` | `reference-service` → `quality-service`, `activity-service` | `serviceCode` | Changements du référentiel nécessaires à la validation et à l'état : `reference-changed.schema.json`. Le format actuel est un contrat de compatibilité, pas l'enveloppe métier commune. |
| `hospital.application.result.v1` | `activity-service` → `quality-service`, `simulator` et observabilité | `serviceCode` | Résultat métier `APPLIED`, `DUPLICATE`, `REJECTED` ou `DEFERRED`, lié à l'événement source : `application-result.schema.json`. |
| `hospital.state.changed.v1` | `activity-service` → `alert-service` et diffuseur WebSocket interne | `serviceCode` | État observé après commit PostgreSQL, identifié par `stateVersion` : `state-changed.schema.json`. Le navigateur ne consomme pas Kafka directement. |
| `hospital.heartbeat.v1` | `simulator` → surveillance de `quality-service` et `alert-service` | `serviceCode` | Signal de disponibilité, validé par `business-event.schema.json` avec `eventType=HEARTBEAT` et `sequence=null`. Il ne passe pas dans l'application d'activité et ne change jamais l'occupation. |
| `hospital.alert.changed.v1` | `alert-service` → diffuseur WebSocket interne et consommateurs d'alertes | `serviceCode` | Ouverture, acquittement ou résolution d'une alerte : `alert-changed.schema.json`. |
| `hospital.dead-letter.v1` | Producteur du pipeline en échec (`quality-service` ou `activity-service`) → outil d'exploitation/rejeu | `serviceCode` si décodable ; sinon clé d'origine, puis `deadLetterId` | Copie technique de la valeur d'origine et métadonnées source, étape, tentative et erreur : `dead-letter.schema.json`. Pas de consommation automatique qui réapplique silencieusement le message. |

## Déduplication et erreurs par topic

- **`hospital.raw.v1`** — `quality-service` mémorise `eventId` avant d'émettre
  un résultat; une redélivrance identique ne crée pas une seconde validation
  métier. JSON mal formé, champs absents, code inconnu ou version inconnue
  donnent un résultat `REJECTED` et une trace dead-letter si le message est
  inexploitable. Seuls les événements canoniques v1 sont admis.
- **`hospital.validated.v1`** — conserve l'`eventId` d'origine; `activity-service`
  déduplique transactionnellement avant toute modification d'état. Un trou de
  séquence donne `DEFERRED`, pas une application hors ordre. Un schemaVersion
  inconnu est mis en quarantaine.
- **`hospital.quality.result.v1`** — chaque résultat a son `resultId` et
  référence l'`eventId` source quand il est décodable. Les consommateurs
  idempotents enregistrent `resultId`; les erreurs du consommateur n'effacent
  pas l'anomalie d'origine. Une évolution incompatible nécessite un topic
  majeur suivant.
- **`hospital.reference.changed.v1`** — la ligne d'outbox garde le même
  `eventId` lors des retries; les consommateurs mémorisent cet identifiant et
  la version agrégat `version`. Les erreurs de publication laissent l'outbox
  en attente. Le schéma de compatibilité décrit la forme existante; migration
  vers l'enveloppe canonique et code `SUR` requiert une évolution coordonnée.
- **`hospital.application.result.v1`** — `resultId` déduplique le message de
  résultat et `eventId` rattache la décision au fait source. `DUPLICATE` ne
  rejoue pas l'état; `REJECTED` est terminal tant qu'une correction explicite
  n'est pas émise. Les retries de publication gardent le même `resultId`.
- **`hospital.state.changed.v1`** — `eventId` identifie le message et
  `stateVersion` permet au consommateur d'ignorer un état déjà observé ou plus
  ancien. Après une erreur de publication, l'état reste récupérable par REST;
  la diffusion temps réel reprend après commit et n'est jamais présentée comme
  un état durable avant ce commit.
- **`hospital.heartbeat.v1`** — le moniteur déduplique par `eventId` et ne
  fait qu'actualiser la dernière réception de la source. Il n'y a pas de
  séquence métier à restaurer après retry. Un heartbeat invalide produit une
  anomalie de source, jamais un changement d'occupation.
- **`hospital.alert.changed.v1`** — le diffuseur et les consommateurs
  mémorisent `eventId`; la transition d'alerte est ordonnée par le propriétaire
  `alert-service`. Les duplications ne rouvrent ni ne résolvent une alerte.
  Une incompatibilité de schéma est mise en quarantaine et le statut reste
  consultable par REST.
- **`hospital.dead-letter.v1`** — `deadLetterId` déduplique l'enregistrement
  technique; le rejeu conserve l'`eventId` original pour préserver
  l'idempotence métier. Aucune boucle de rejeu automatique n'est autorisée.
  Si la donnée ne peut être réparée, elle demeure en quarantaine avec son code
  d'erreur et ses métadonnées Kafka.

## Déduplication et échecs

- Dans les messages canoniques, `eventId` est la clé d'idempotence métier ;
  `traceId` sert à corréler les journaux d'une chaîne distribuée et ne doit
  jamais servir de clé de déduplication.
- `quality-service` conserve l'identifiant reçu et distingue un nouvel
  événement d'une redélivrance. `activity-service` enregistre l'application
  et son `eventId` dans la même transaction que l'évolution d'état.
- Le résultat d'application `DUPLICATE` ne réapplique pas l'événement. Un
  même `eventId` associé à un contenu différent est un conflit et une anomalie,
  pas une mise à jour.
- Les erreurs permanentes de syntaxe, de schéma ou de domaine sont consignées
  et dirigées vers le résultat de rejet/anomalie ; les messages poison peuvent
  être copiés dans le dead-letter après capture de la valeur et des métadonnées
  originales. Les erreurs transitoires sont réessayées avec délai borné puis
  exposées explicitement. Les dead-letters ne sont jamais supprimées sans
  conservation de la raison.
- Une erreur de validation n'est pas un événement appliqué. Un rejet
  sémantique ne modifie pas l'occupation et ne doit pas être « corrigé » par
  une transformation silencieuse du consommateur.

## Compatibilité des contrats

- Le suffixe du topic exprime la version majeure. Le champ `schemaVersion`
  canonique est `1.0.0` pour les schémas de `events/v1/`.
- Les schémas v1 sont fermés (`additionalProperties: false`). Toute évolution
  modifiant les champs acceptés, leur type, leur caractère obligatoire ou
  leur signification nécessite de publier un contrat et un topic majeurs v2,
  puis de migrer producteurs et consommateurs. Ne pas réinterpréter un ancien
  champ sous une nouvelle signification.
- Un consommateur qui reçoit une version inconnue la met en quarantaine et
  émet une erreur explicite ; il ne tente pas de la traiter comme v1.
- Le topic de dead-letter conserve la version et les octets/texte d'origine
  autant que possible pour permettre une analyse et un rejeu contrôlé.

Le traitement du désordre, des corrections, des timestamps et des erreurs est
détaillé dans
[`event-processing.md`](./event-processing.md).
