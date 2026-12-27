# Socle backend HospitalFlow

Le répertoire contient un agrégateur Maven et six applications Spring Boot
indépendantes. `reference-service`, `quality-service` et le MVP
`activity-service` possèdent leurs traitements métier. `auth-service` et
`alert-service` restent des socles techniques.

## Versions et compatibilité

- Java : 21 (compilation avec `--release 21`).
- Spring Boot : 4.1.3.
- Spring Cloud : 2025.1.2, release train associée à Spring Boot 4.1.x.
- Maven : Maven Wrapper 3.9.9 ; Spring Boot requiert Maven 3.6.3 ou ultérieur.
- Testcontainers : 1.21.4 pour les tests PostgreSQL.

Les versions Spring Boot et Spring Cloud sont gérées par le parent dans
`pom.xml`. Les services héritent de cette gestion et ne redéclarent pas de
versions individuelles.

## Applications et dépendances

| Application | Port | Dépendances spécifiques |
| --- | ---: | --- |
| `api-gateway` | 8080 | Spring Cloud Gateway WebFlux, Actuator |
| `auth-service` | 8081 | Spring MVC, JPA, PostgreSQL, Flyway, Validation, Actuator |
| `reference-service` | 8082 | Spring MVC, JPA, PostgreSQL, Flyway, Validation, Actuator, Spring Kafka |
| `quality-service` | 8083 | Spring MVC, JPA, PostgreSQL, Flyway, Validation, Actuator, Spring Kafka |
| `activity-service` | 8084 | Spring MVC, WebSocket, JPA, PostgreSQL, Flyway, Validation, Actuator, Spring Kafka |
| `alert-service` | 8085 | Spring MVC, JPA, PostgreSQL, Flyway, Validation, Actuator, Spring Kafka |

Chaque service métier ne reçoit que les coordonnées de sa propre base. Les
propriétés JPA/Flyway ciblent le schéma `app` préparé par l'infrastructure.
`reference-service`, `quality-service` et `activity-service` créent leurs tables
avec Flyway. Les migrations des autres applications restent à écrire. Le mode
Hibernate `validate` évite que l'application crée ou modifie implicitement le
schéma.

La Gateway n'a ni driver PostgreSQL ni dépendance de persistance. Elle utilise
WebFlux et des URL de services configurables ; aucun service discovery,
Eureka ou Config Server n'est introduit.

## Profils

`application.yml` contient les réglages partagés, le port par défaut, le nom
de l'application, les sondes Actuator et les logs structurés ECS.
`application-local.yml` vise les processus lancés depuis Windows : PostgreSQL
sur `localhost:5432` et Kafka sur `localhost:9092`. `application-docker.yml`
utilise les noms DNS Compose `postgres:5432` et `kafka:29092`, ainsi que les
URL internes des autres applications.

Le profil `local` est le profil par défaut. Pour Docker, définir
`SPRING_PROFILES_ACTIVE=docker`. Les mots de passe sont obligatoirement fournis
par l'environnement et ne sont pas inclus dans le repository. Le fichier
`.env` de Compose n'est pas automatiquement chargé par un lancement Maven ou
IntelliJ.

Depuis PowerShell, après avoir rempli le `.env` local à la racine, importer
ses variables dans la session courante :

```powershell
Get-Content .\.env | Where-Object { $_ -match '^\s*[^#].*=' } | ForEach-Object {
    $name, $value = $_ -split '=', 2
    Set-Item -Path "Env:$name" -Value $value
}
$env:SPRING_PROFILES_ACTIVE = 'local'
```

Cette importation n'écrit pas les secrets dans les fichiers du projet. Dans
IntelliJ, configurer les mêmes variables dans l'environnement de la
configuration d'exécution locale, sans versionner cette configuration.

## Routes de la Gateway

| Chemin entrant | Propriétaire de la route |
| --- | --- |
| `/api/auth/**`, `/api/users/**` | `auth-service` |
| `/api/reference/**` | `reference-service` |
| `/api/events/**`, `/api/quality/**` | `quality-service` |
| `/api/dashboard/**`, `/api/history/**` | `activity-service` |
| `/api/alerts/**` | `alert-service` |
| `/ws`, `/ws/**` | WebSocket de `activity-service` |

Le référentiel et l'état hospitalier sont séparés explicitement : le chemin
`/api/reference/**` appartient au `reference-service`, tandis que les vues
d'activité et l'historique appartiennent à `activity-service`. La Gateway ne
contient pas de logique métier.

`quality-service` expose aussi `GET /api/events` : cette lecture paginée
retourne les événements réellement contrôlés, avec leur statut `ACCEPTED` ou
`REJECTED`, les erreurs de validation et le message brut. Les filtres du contrat
(`serviceCode`, `sourceId`, `eventId`, `status`, `from`, `to`) sont acceptés.
Un événement validé par la qualité n'est pas nécessairement appliqué par
`activity-service` ; l'historique d'activité reste la source pour ce résultat.

Les URLs cibles peuvent être surchargées par `AUTH_SERVICE_URL`,
`REFERENCE_SERVICE_URL`, `QUALITY_SERVICE_URL`, `ACTIVITY_SERVICE_URL`,
`ALERT_SERVICE_URL` et `ACTIVITY_WEBSOCKET_URL`. En local, les valeurs par
défaut pointent sur `localhost`; avec le profil Docker, elles pointent sur les
noms DNS des services Compose.

## MVP d'activité

`activity-service` consomme `hospital.validated.v1` et le topic de heartbeat,
applique les initialisations, admissions et sorties dans `hf_activity`, puis
expose `GET /api/dashboard`, `GET /api/dashboard/services/{code}/state` et
`GET /api/history/services/{code}`. Le dashboard accepte `from` inclus et `to`
exclu pour compter les mouvements appliqués. Le snapshot HTTP interne de
`reference-service` fournit la capacité physique lors de l'initialisation ;
ce service doit donc être disponible. Les demandes, capacités dynamiques,
résultats Kafka d'application restent hors de ce MVP. Pour le temps réel,
le frontend ouvre `ws://localhost:8080/ws` via la Gateway et s'abonne avec
STOMP à `/topic/activity`. Un mouvement appliqué est diffusé après commit avec
`serviceCode`, `stateVersion` et l'occupation. Le broker simple convient à
une seule instance ; aucune reprise des messages manqués n'est fournie.
En profil `local`, `ANGULAR_LOCAL_ORIGIN` configure l'origine Angular autorisée
(par défaut `http://localhost:4200`) pour REST et WebSocket.

## API de `reference-service`

Le service possède uniquement les données descriptives du référentiel ; il ne
gère pas les mouvements ni l'occupation des lits.

| Méthode | Route | Fonction |
| --- | --- | --- |
| `GET` | `/api/reference/services` | Liste des services hospitaliers |
| `GET` | `/api/reference/services/{code}` | Détail par code |
| `PUT` | `/api/reference/services/{code}` | Modification du nom avec `{ "name": "...", "version": 0 }` |
| `GET` | `/api/reference/sources` | Liste des sources |
| `GET` | `/api/reference/sources/{sourceCode}` | Détail par code source |
| `PATCH` | `/api/reference/sources/{sourceCode}` | Activation avec `{ "active": true, "version": 0 }` |
| `GET` | `/internal/reference/snapshot` | Snapshot destiné aux échanges internes |

La version envoyée pour modifier un nom ou l'état d'une source est celle du
service hospitalier (le champ `version` de sa représentation). La réponse
retourne la nouvelle version. Une version périmée renvoie `409 Conflict` sous
forme `ProblemDetail`. La liste initiale est `MED` (Médecine, 35 lits), `CHI`
(Chirurgie, 30) et `PED` (Pédiatrie, 25), avec `SIM-MED`, `SIM-CHI` et
`SIM-PED`. Le nombre de lits physiques est immuable après l'initialisation ;
les lits ouverts et occupés relèvent d'`activity-service`.

Une modification effective et une ligne de l'outbox sont validées dans la
même transaction PostgreSQL. Le relais envoie ensuite l'événement sur
`hospital.reference.changed.v1`, avec `serviceCode` comme clé Kafka. En cas
d'échec, la ligne reste en attente. Un `eventId` stable permet aux
consommateurs de dédupliquer une éventuelle répétition après une panne survenue
entre l'accusé Kafka et la validation PostgreSQL.

## Compiler et tester

Depuis `backend/` :

```powershell
.\mvnw.cmd clean verify
```

L'agrégateur compile les six modules. Les tests de la Gateway vérifient les
cibles de ses routes. Les tests de `reference-service` exercent son API,
Flyway, ses contraintes PostgreSQL et les reprises de l'outbox sur un
PostgreSQL Testcontainers. Un test d'intégration démarre également un broker
Apache Kafka Testcontainers, déclenche une mise à jour REST et vérifie que le
message publié porte la clé `serviceCode` attendue. Les tests des autres
services chargent leurs contextes sur PostgreSQL Testcontainers. Docker doit
être disponible pour ces tests.

## Lancer une application indépendamment

Démarrer l'infrastructure locale en suivant
[`../infrastructure/README.md`](../infrastructure/README.md), puis importer les
variables du `.env` comme indiqué ci-dessus. Depuis `backend/`, la commande
suivante lance la Gateway :

```powershell
.\mvnw.cmd -pl api-gateway spring-boot:run
```

Pour lancer un service métier, remplacer `api-gateway` par le module concerné,
par exemple pour le référentiel :

```powershell
.\mvnw.cmd -pl reference-service spring-boot:run
```

Chaque application démarre indépendamment, mais un service métier nécessite
que sa base dédiée soit accessible et que son mot de passe soit défini. Les
endpoints de santé sont disponibles sur `http://localhost:<port>/actuator/health`.
Pour le profil Docker, exécuter le JAR depuis un conteneur sur le réseau
Compose ou fournir explicitement les URL Docker ; ne pas utiliser `localhost`
pour joindre un autre conteneur. Le profil est prêt à employer les DNS du
réseau, mais les applications backend ne sont pas encore déclarées comme
services dans `infrastructure/docker-compose.yml` et ne disposent pas encore
de Dockerfiles.

## Tests

Exécuter les tests d'un seul module depuis `backend/` :

```powershell
.\mvnw.cmd -pl api-gateway test
.\mvnw.cmd -pl activity-service test
```

Les tests PostgreSQL sont de véritables tests d'intégration et requièrent
Docker ; les tests ne désactivent pas les auto-configurations pour simuler un
démarrage réussi sans base.

Des requêtes exemples à exécuter dans IntelliJ sont fournies dans
[`../requests/reference-service.http`](../requests/reference-service.http).
