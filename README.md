# HospitalFlow

Pour lancer la démonstration locale complète et arrêter ses processus après usage, voir [le guide de présentation](./docs/presentation-realisation.md) et `scripts/run-local.ps1`.

La préparation DevOps académique, les commandes Docker et Terraform et les modèles Git/Trello/Confluence sont décrits dans [le guide DevOps](./docs/devops/GUIDE_DEVOPS.md). Le parcours conteneurisé a été testé avec des données isolées ; la CI distante et les espaces d'équipe restent à connecter.

HospitalFlow est un projet universitaire de fin d’année consacré à la collecte,
au traitement et à la visualisation en temps réel de flux de données
hospitalières. Le périmètre métier couvre la médecine, la chirurgie et la
pédiatrie : admissions, sorties, demandes d’admission, occupation et
disponibilité des lits.

Les événements de démonstration sont destinés à être produits par un
simulateur Python. Ils transitent par Apache Kafka, sont contrôlés par des
applications Spring Boot, puis les données métier sont persistées dans
PostgreSQL. Une interface Angular consulte les API et reçoit les mises à jour
en temps réel via WebSocket.

## Architecture cible

Le backend est constitué de six applications Spring Boot avec Java 21 et
Maven :

| Application | Responsabilité principale |
| --- | --- |
| `api-gateway` | Point d’entrée REST et relais des connexions WebSocket |
| `auth-service` | Utilisateurs, rôles et périmètres d’accès |
| `reference-service` | Référentiel des services hospitaliers et des sources |
| `quality-service` | Validation, normalisation et traçabilité des événements |
| `activity-service` | Mouvements, occupation, historique et diffusion temps réel |
| `alert-service` | Règles, alertes, acquittements et résolution |

Les cinq services métier possèdent chacun leur base PostgreSQL. Un service
n’accède jamais directement à la base d’un autre : les échanges passent par
REST ou Kafka. Kafka fonctionne en mode KRaft dans l’environnement local
Docker Compose.

Le frontend cible Angular avec TypeScript strict, SCSS, PrimeNG et
PrimeIcons. Le simulateur et le service de prédiction sont des applications
Python distinctes. Le service de prédiction communique avec `activity-service`
uniquement par REST selon les contrats du chapitre 4 du cahier des charges ;
il ne communique pas directement avec Kafka ni avec la base d’activité.

Le diagramme et les décisions structurantes sont documentés dans
[`docs/architecture/overview.md`](./docs/architecture/overview.md) et
[`docs/decisions/`](./docs/decisions/). La progression et les critères
d’acceptation sont dans [`docs/roadmap.md`](./docs/roadmap.md).

## Organisation du repository

```text
backend/
  pom.xml                Parent Maven et versions centralisées
  api-gateway/
  auth-service/
  reference-service/
  quality-service/
  activity-service/
  alert-service/
contracts/
  events/                 Schémas et contrats d’événements partagés
  openapi/                Contrats REST
docs/
  architecture/
  decisions/
  mockups/
  specifications/
frontend/                 Application Angular ; Vue en temps réel statique
infrastructure/
  kafka/
  postgres/
  docker-compose.yml
python/
  simulator/              Simulateur MVP Kafka pour les événements hospitaliers
  forecast-service/       Service de prédiction
```

Le backend dispose de six applications Spring Boot indépendantes, d'un parent
Maven et de profils `local`/`docker`. `reference-service` est implémenté pour
la gestion du référentiel hospitalier et des sources, avec PostgreSQL, Flyway,
API REST et publication Kafka via outbox transactionnelle. `quality-service`
valide les événements ; `activity-service` applique l'occupation et expose les
lectures REST de son MVP. `auth-service` et `alert-service` restent des socles.
Consulter
[`backend/README.md`](./backend/README.md) pour les dépendances, les routes,
les endpoints et les commandes de démarrage.

La page Angular Vue en temps réel lit l'état et les mouvements via la Gateway,
et se rafraîchit sur les notifications STOMP. Les pages Flux, Qualité,
Historique et Administration utilisent les API existantes ; la page Alertes
montre l'état courant en attendant les règles d'`alert-service`. Le simulateur
Python MVP publie les événements hospitaliers
locaux ; les autres applications Python restent à compléter ou à localiser. Les
maquettes sont dans `docs/mockups/` et le cahier des charges révisé est dans
`docs/specifications/`.

## État constaté

Lors de la préparation initiale, les répertoires applicatifs et les dossiers
de contrats étaient vides. L’infrastructure Docker locale PostgreSQL/Kafka est
maintenant définie et validée avec Docker Desktop : bases, privilèges, topics,
listeners et persistance ont été testés.

Le dossier `python/forecast-service/` était initialement vide. Il contient
désormais une référence de prévision par persistance, `persistence-v1`, exécutée
sur l'état courant frais fourni par `activity-service`. Les quatre horizons sont
enregistrés séparément des observations et affichés sur la Vue en temps réel.
Le GRU du chapitre 4, l'entrée de 96 observations et l'évaluation chronologique
restent à réaliser.

Les contrats v1 des événements, les responsabilités des neuf topics Kafka et
les spécifications OpenAPI sont maintenant préparés dans [`contracts/`](./contracts/).
Ils distinguent les API existantes des routes REST futures, notamment celles
de la prédiction. Une incompatibilité de code `CHI`/`SUR` dans le référentiel
déjà implémenté est consignée dans
[`ADR-007`](./docs/decisions/ADR-007-contracts-v1.md) et n'est pas masquée par
une modification du service.

Les fonctionnalités métier avancées des services d'authentification et d'alertes restent
à réaliser. Le simulateur Python MVP est présent dans `python/simulator/` ;
ses scénarios avancés restent à faire. La configuration Compose exige un fichier
`.env` local contenant des mots de passe non versionnés ; les applications
lancées depuis Windows doivent recevoir ces variables dans leur environnement
de processus.

## Démarrage

Pour préparer et démarrer l’infrastructure sous Windows PowerShell, consulter
[`infrastructure/README.md`](./infrastructure/README.md). À la racine :

```powershell
if (-not (Test-Path .\.env)) { Copy-Item .\.env.example .\.env } else { Write-Output ".env exists; keeping it unchanged." }
notepad .\.env
docker compose --project-directory . -f .\infrastructure\docker-compose.yml config --quiet
docker compose --project-directory . -f .\infrastructure\docker-compose.yml up -d
```

Remplacer les mots de passe d'exemple avant de démarrer. Cette commande démarre
uniquement PostgreSQL et Kafka ; pour démarrer les applications backend,
consulter [`backend/README.md`](./backend/README.md).

## Confidentialité des données

Le prototype doit utiliser des événements et identifiants fictifs. Ne pas
ajouter de données personnelles ou médicales réelles, ni de secrets, au
repository. Copier `.env.example` vers `.env` uniquement lorsqu’une
configuration locale l’utilisera, puis remplacer les valeurs d’exemple.
