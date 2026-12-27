# Infrastructure locale

Cette configuration prépare PostgreSQL et Apache Kafka pour le développement
local. Elle ne démarre aucun microservice. Les images sont fixées à
`postgres:17.12` et `apache/kafka:4.1.1`. Kafka fonctionne en mode KRaft
combiné broker/contrôleur, sans ZooKeeper.

## Préparation et démarrage

Depuis la racine du repository, créer une configuration locale ignorée par
Git. Remplacer toutes les valeurs `replace-with-...` par des mots de passe
locaux distincts. Répéter la génération pour le compte d’administration et
chacun des cinq comptes applicatifs. Pour générer une valeur hexadécimale
compatible avec le fichier `.env`, PowerShell peut utiliser Python :

```powershell
if (-not (Test-Path .\.env)) { Copy-Item .\.env.example .\.env } else { Write-Output ".env exists; keeping it unchanged." }
python -c "import secrets; print(secrets.token_hex(24))"
notepad .\.env
docker compose --project-directory . -f .\infrastructure\docker-compose.yml config --quiet
docker compose --project-directory . -f .\infrastructure\docker-compose.yml up -d
docker compose --project-directory . -f .\infrastructure\docker-compose.yml ps
```

Le Compose attend des mots de passe explicites ; ne conservez pas les valeurs
d’exemple. Le fichier `.env` n’est pas à versionner. Les ports hôtes par défaut
sont PostgreSQL `5432` et Kafka `9092`, configurables par `POSTGRES_HOST_PORT`
et `KAFKA_HOST_PORT`.

## Commandes courantes

Les commandes ci-dessous supposent que le terminal est à la racine du
repository et que `.env` a été renseigné.

Arrêter les conteneurs sans supprimer les données :

```powershell
docker compose --project-directory . -f .\infrastructure\docker-compose.yml down
```

Suivre les logs :

```powershell
docker compose --project-directory . -f .\infrastructure\docker-compose.yml logs -f postgres kafka kafka-topics-init
```

Lister l’état et les healthchecks :

```powershell
docker compose --project-directory . -f .\infrastructure\docker-compose.yml ps
```

Lister les bases avec le compte d’administration du conteneur :

```powershell
docker compose --project-directory . -f .\infrastructure\docker-compose.yml exec postgres psql -U hf_admin -d postgres -c "\l"
```

Se connecter depuis Windows avec `psql` installé (remplacer le port ou
l’utilisateur selon `.env`; `-W` demande le mot de passe) :

```powershell
psql -h localhost -p 5432 -U hf_activity_app -d hf_activity -W
```

Contrôler la matrice des permissions `CONNECT` avec le compte d’administration.
Chaque utilisateur applicatif doit avoir `true` uniquement pour sa base :

```powershell
docker compose --project-directory . -f .\infrastructure\docker-compose.yml exec postgres psql -U hf_admin -d postgres -c "SELECT r.rolname, d.datname, has_database_privilege(r.rolname, d.datname, 'CONNECT') AS can_connect FROM pg_roles r CROSS JOIN pg_database d WHERE r.rolname IN ('hf_auth_app','hf_reference_app','hf_quality_app','hf_activity_app','hf_alert_app') AND d.datname IN ('postgres','template1','hf_auth','hf_reference','hf_quality','hf_activity','hf_alert') ORDER BY r.rolname, d.datname"
```

Le compte `hf_activity_app` doit pouvoir utiliser son schéma `app` et ne pas
avoir accès au schéma `public` :

```powershell
docker compose --project-directory . -f .\infrastructure\docker-compose.yml exec postgres psql -U hf_admin -d hf_activity -c "SELECT has_schema_privilege('hf_activity_app', 'app', 'USAGE') AS app_usage, has_schema_privilege('hf_activity_app', 'public', 'USAGE') AS public_usage"
```

Lister les topics Kafka :

```powershell
docker compose --project-directory . -f .\infrastructure\docker-compose.yml exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:29092 --list
```

Produire un événement de démonstration dont la clé est le code du service :

```powershell
'MED:{"eventId":"local-test-001","serviceCode":"MED","eventType":"ADMISSION"}' |
  docker compose --project-directory . -f .\infrastructure\docker-compose.yml exec -T kafka /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server localhost:29092 --topic hospital.raw.v1 --property parse.key=true --property key.separator=:
```

Consommer les messages du topic, clé comprise :

```powershell
docker compose --project-directory . -f .\infrastructure\docker-compose.yml exec kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:29092 --topic hospital.raw.v1 --from-beginning --property print.key=true --property key.separator=:
```

Vérifier le nombre de partitions et les réplicas d’un topic :

```powershell
docker compose --project-directory . -f .\infrastructure\docker-compose.yml exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:29092 --describe --topic hospital.raw.v1
```

Le producteur doit toujours définir `serviceCode` comme clé Kafka pour les
événements métier concernés. Kafka ne valide pas cette règle de contenu : elle
doit être respectée par les producteurs et vérifiée dans leurs tests.

## Configuration et isolation PostgreSQL

Au premier démarrage sur un volume de données vide, le script
`postgres/init/10-create-app-databases.sh` crée cinq bases (`hf_auth`,
`hf_reference`, `hf_quality`, `hf_activity`, `hf_alert`) et un rôle applicatif
distinct pour chacune. Chaque rôle n’est pas superutilisateur et ne peut se
connecter qu’à sa base métier ; il reçoit les privilèges sur son schéma `app`,
mais n’est pas propriétaire de la base. Les droits `PUBLIC` sont retirés de la
connexion aux bases applicatives, à `postgres` et à `template1`, ainsi que du
schéma `public` de chaque base applicative. Le `search_path` de chaque rôle
pointe sur son schéma dédié. Les tables métier restent à créer par les
migrations Flyway des microservices.

Les scripts de `/docker-entrypoint-initdb.d` ne sont exécutés que lors de
l’initialisation d’un répertoire PostgreSQL vide. Modifier `.env` ou le script
ne change donc pas les rôles, mots de passe ou bases d’un volume déjà initialisé.
Pour diagnostiquer ou migrer un volume existant :

1. Arrêter normalement les conteneurs avec `docker compose ... down` (sans
   `-v`).
2. Identifier le volume avec
   `docker volume ls` puis `docker volume inspect hospitalflow_postgres_data`.
3. Sauvegarder les données avant toute modification. Pour un changement de
   mot de passe, appliquer explicitement `ALTER ROLE ... PASSWORD ...` dans
   PostgreSQL. Pour ajouter une base ou un rôle, exécuter une migration
   administrative idempotente et contrôler ses privilèges.
4. Redémarrer avec `docker compose ... up -d` et vérifier la santé ainsi que
   l’accès de chaque rôle à sa seule base.

Ne pas supprimer le volume pour forcer la réexécution des scripts. La commande
`docker compose down -v` est destructive et n’est pas nécessaire au cycle
normal de développement.

Pour vérifier la persistance sans microservice, créer une table de test
temporaire dans le schéma `app` et produire un message Kafka :

```powershell
docker compose --project-directory . -f .\infrastructure\docker-compose.yml exec postgres psql -U hf_admin -d hf_activity -c "CREATE TABLE IF NOT EXISTS app.infrastructure_persistence_check (id integer PRIMARY KEY, marker text NOT NULL); INSERT INTO app.infrastructure_persistence_check (id, marker) VALUES (1, 'persisted') ON CONFLICT (id) DO UPDATE SET marker = EXCLUDED.marker"
'MED:{"eventId":"persistence-check-001","serviceCode":"MED","eventType":"ADMISSION"}' |
  docker compose --project-directory . -f .\infrastructure\docker-compose.yml exec -T kafka /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server localhost:29092 --topic hospital.raw.v1 --property parse.key=true --property key.separator=:
docker compose --project-directory . -f .\infrastructure\docker-compose.yml down
docker compose --project-directory . -f .\infrastructure\docker-compose.yml up -d
docker compose --project-directory . -f .\infrastructure\docker-compose.yml ps
docker compose --project-directory . -f .\infrastructure\docker-compose.yml exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:29092 --list
docker compose --project-directory . -f .\infrastructure\docker-compose.yml exec postgres psql -U hf_admin -d hf_activity -c "SELECT marker FROM app.infrastructure_persistence_check WHERE id = 1"
docker compose --project-directory . -f .\infrastructure\docker-compose.yml exec postgres psql -U hf_admin -d hf_activity -c "DROP TABLE app.infrastructure_persistence_check"
```

`down` sans `-v` conserve les volumes PostgreSQL et Kafka. Rejouer le consumer
Kafka depuis le début et vérifier que le marqueur PostgreSQL est `persisted`.
La table est un artefact temporaire de validation ; elle ne remplace pas les
migrations Flyway et est supprimée à la fin de la procédure.

## Kafka KRaft, listeners et diagnostic réseau

Le listener `HOST` écoute dans le conteneur sur `9092`, est publié sur le port
`KAFKA_HOST_PORT` et annonce `localhost:<port>`. Les applications lancées
directement sous Windows se connectent ainsi avec
`localhost:9092` (ou le port configuré). Le listener `DOCKER` écoute sur
`29092` et annonce `kafka:29092`, nom DNS du service Compose. Les autres
conteneurs doivent utiliser `kafka:29092`, pas `localhost:9092`. Le listener
`CONTROLLER` sur `9093` ne sert qu’au quorum KRaft et n’est pas publié.

Compose place PostgreSQL, Kafka et l’initialiseur de topics sur un réseau bridge
dédié au projet. Les ports PostgreSQL et Kafka sont publiés uniquement sur
l’interface locale `127.0.0.1` pour les outils et applications du poste
Windows. Ne publiez pas le listener contrôleur. Le réseau n’utilise pas
`internal: true` : Docker isole alors les interfaces publiées du poste hôte.

Si une application Windows ne parvient pas à joindre Kafka :

```powershell
Test-NetConnection -ComputerName localhost -Port 9092
docker compose --project-directory . -f .\infrastructure\docker-compose.yml ps
docker compose --project-directory . -f .\infrastructure\docker-compose.yml logs kafka
```

Vérifier que Docker Desktop utilise Linux containers, que le broker est
`healthy`, que le port hôte configuré est celui testé et que l’URL bootstrap de
l’application est `localhost:<port>`. Dans un conteneur, vérifier plutôt
`kafka:29092` et le réseau Compose :

```powershell
docker compose --project-directory . -f .\infrastructure\docker-compose.yml exec kafka /opt/kafka/bin/kafka-broker-api-versions.sh --bootstrap-server kafka:29092
```

Les topics sont créés par `kafka-topics-init` à chaque démarrage Compose avec
`--if-not-exists`, trois partitions et un facteur de réplication de 1. Cette
initialisation est idempotente. Aucun topic de prédiction n’est défini ; le
service Python de prédiction reste un client REST d’`activity-service`.
