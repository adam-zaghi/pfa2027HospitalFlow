# Règles d'intégration des événements

## Identifiants et temps

- **`eventId`** identifie une occurrence métier unique. Il reste inchangé
  lors d'une redélivrance exacte et sert à l'idempotence.
- **`traceId`** relie les appels, validations, écritures et publications d'un
  même parcours distribué. Plusieurs événements peuvent partager un `traceId`.
  Un retry conserve le `traceId` du message; une nouvelle trace locale de
  traitement peut être liée dans les journaux sans réécrire le message.
- **`occurredAt`** est l'instant auquel la source affirme que le fait métier
  s'est produit. Il est émis en ISO 8601/RFC 3339 avec fuseau et ne change pas
  lors d'un retry.
- **`receivedAt`** est l'instant auquel le service consommateur a reçu pour la
  première fois le record. Il est posé côté serveur, distinct de `occurredAt`,
  et sert à mesurer le retard ou une interruption de flux. Un rejeu peut
  produire une nouvelle tentative de réception, mais ne réécrit pas l'heure de
  première réception historique.

Une réception Kafka atteste uniquement que le broker a accepté ou conservé un
record. Elle ne prouve ni sa conformité, ni sa prise en compte métier, ni une
mise à jour PostgreSQL. Ces étapes ont des résultats séparés et traçables.

## Séquences, partitions et désordre

- Pour chaque couple `(sourceId, serviceCode)`, `sequence` augmente strictement
  de 1 pour chaque événement métier, y compris `INITIAL_STATE`. Un nouveau
  flux ou une nouvelle source doit publier un état initial explicite avant les
  mouvements.
- `serviceCode` est la clé Kafka. Cela préserve l'ordre accepté par un broker
  pour un service et répartit les trois services dans leurs partitions.
  Plusieurs producteurs/sources d'un service restent des séquences
  indépendantes ; Kafka ne constitue donc pas une séquence globale commune.
- À la réception d'un numéro déjà appliqué avec le même `eventId`, le
  consommateur retourne `DUPLICATE` sans changer l'état. Même séquence avec un
  autre identifiant, ou même identifiant avec un contenu divergent, est un
  conflit de données à mettre en anomalie.
- Une séquence supérieure à la prochaine attendue est `DEFERRED` : elle ne
  change pas l'occupation tant que le trou n'est pas expliqué ou réparé. Le
  service peut attendre une fenêtre bornée, demander un nouvel état initial ou
  produire une anomalie. Il ne supprime pas le trou en sautant silencieusement
  l'événement manquant.
- Une séquence inférieure déjà dépassée est rejetée comme ancienne, sauf
  redélivrance exacte reconnue par `eventId`. L'ordre final d'application et
  l'ordre source sont tous deux conservés dans l'historique.

`HEARTBEAT` est publié sur `hospital.heartbeat.v1`, porte `sequence: null` et
ne participe jamais au compteur métier. Son `sourceId` et son `occurredAt`
indiquent qui a émis le signal et quand. Il mesure la fraîcheur de la source ;
il ne représente aucune entrée/sortie de patient et n'altère ni lits occupés
ni demandes.

## Validation et application

1. **Validation technique (`quality-service`)** : décodage JSON, présence des
   champs, JSON Schema v1, version connue, codes canoniques, source reconnue et
   cohérence structurelle. Un message illisible ne reçoit pas de valeur par
   défaut ; les octets/texte et métadonnées Kafka sont conservés dans
   l'anomalie ou le dead-letter. Un champ obligatoire manquant ou une version
   inconnue n'est pas envoyé comme événement validé.
2. **Application métier (`activity-service`)** : après validation technique,
   vérification transactionnelle de l'état courant, de l'idempotence, de
   l'existence des séjours/demandes, de la séquence et des règles de capacité.
   Une validation de schéma réussie ne garantit donc pas que le mouvement soit
   applicable. Seul `APPLIED` confirme une modification d'état.
3. **Persistance et résultat** : l'état, l'historique et la clé d'idempotence
   sont validés atomiquement par `activity-service`. Il publie ensuite un
   résultat d'application et un changement d'état après commit. Une défaillance
   avant le commit ne doit pas produire un `APPLIED`.

Exemples de distinction :

- une admission avec `stayId` absent est techniquement invalide ;
- une admission correcte selon le schéma mais déjà appliquée est un doublon
  sémantique ;
- une sortie conforme dont le `stayId` n'existe pas est rejetée à
  l'application ;
- un `openedBeds` négatif est invalide dès la validation de schéma ;
- le nombre de lits physiques est une propriété du référentiel, tandis que
  `openedBeds` est une capacité opérationnelle provenant d'un événement.

## Événements corrigés et rejoués

- Une redélivrance due à Kafka reprend exactement le même `eventId`, le même
  contenu, le même `sequence` et le même `occurredAt`; elle est idempotente.
- Une correction n'écrase jamais un record déjà publié et n'en réutilise
  jamais l'`eventId`. La source émet un nouvel événement avec nouvel
  `eventId`, prochain `sequence`, `occurredAt` de l'action de correction et
  `traceId` relié au parcours de correction. Le champ facultatif
  `correctsEventId` référence l'événement concerné. Si l'événement erroné
  n'a pas été appliqué, le consommateur peut le mettre en quarantaine et
  traiter la correction après vérification.
- Une erreur découverte après application est réparée par un événement
  compensatoire explicite ou une procédure de réconciliation auditée ; un
  consommateur ne réécrit pas l'historique. L'événement compensatoire garde
  son propre identifiant et référence le fait concerné par `correctsEventId`.
- Un rejeu d'exploitation conserve l'`eventId` s'il s'agit de la même
  occurrence. Le rejeu est contrôlé, audité et limité ; un nouvel événement
  métier n'est créé que si le fait lui-même est nouveau ou compensatoire.

## Exemple de parcours d'admission

1. La source `SIM-MED` génère un JSON `ADMISSION` avec `serviceCode=MED`,
   `stayId`, `eventId`, `traceId`, `sequence` et `occurredAt`, puis le produit
   sur `hospital.raw.v1` avec clé Kafka `MED`.
2. `quality-service` reçoit le record et pose `receivedAt`. Il valide le JSON
   contre `business-event.schema.json`, confirme le code et la source, puis
   publie l'événement inchangé ou normalisé sur `hospital.validated.v1` et un
   résultat `ACCEPTED` sur `hospital.quality.result.v1`.
3. `activity-service` reçoit le record validé. Dans une transaction, il vérifie
   que `eventId` n'a pas été appliqué, que la séquence suit celle de cette
   source et que le séjour n'est pas déjà actif. Il ajoute le séjour, met à
   jour l'état et l'historique, puis commit.
4. Après le commit, le service publie `APPLIED` sur
   `hospital.application.result.v1` et `state.changed` sur
   `hospital.state.changed.v1`. La Gateway/WebSocket peut alors informer le
   frontend. Si Kafka redélivre l'admission, l'identifiant déjà enregistré
   produit `DUPLICATE` sans incrémenter à nouveau l'occupation.

Cet exemple décrit le contrat cible ; le pipeline complet n'est pas encore
implémenté.
