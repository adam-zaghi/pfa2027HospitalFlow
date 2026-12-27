# HospitalFlow - synthèse technique

Ce document décrit **le code présent dans cette copie du projet**. Le cahier des charges et `docs/architecture/overview.md` décrivent aussi une cible plus large : ils ne doivent pas être lus comme une liste de fonctions déjà terminées.

## 1. Architecture et circulation des données

```text
Simulateur Python -> Kafka hospital.raw.v1 -> quality-service
                 -> Kafka hospital.validated.v1 -> activity-service -> PostgreSQL hf_activity
reference-service ------ REST / référentiel ------> activity-service
activity-service ------ STOMP après commit -------> api-gateway -> Angular
Angular ---------------- REST --------------------> api-gateway -> services propriétaires
forecast-service Python <- REST état courant ------ activity-service
forecast-service Python -- REST prévision --------> activity-service -> PostgreSQL hf_activity
```

La Gateway est le point d'entrée du navigateur ; elle relaie REST et WebSocket, sans logique métier ni base de données. Chaque microservice métier ne lit que sa base. Les contrats partagés sont dans `contracts/events/v1/` (JSON Schema) et `contracts/openapi/hospitalflow-api.yaml`. Kafka est utilisé pour les événements métier, avec `serviceCode` comme clé ; le navigateur ne lit jamais Kafka directement. Les neuf topics sont créés par Compose, mais tous les flux décrits dans les contrats ne sont pas encore implémentés.

| Composant | Port local | Rôle actuellement réalisé |
| --- | ---: | --- |
| `api-gateway` | 8080 | Routage REST et WebSocket, CORS Angular local |
| `reference-service` | 8082 | Services hospitaliers, sources, API REST, outbox Kafka |
| `quality-service` | 8083 | Validation des messages bruts, traçabilité, publication des messages acceptés |
| `activity-service` | 8084 | État courant, mouvements appliqués, historique, indicateurs, prévisions enregistrées et notifications STOMP |
| `auth-service` | 8081 | Socle Spring Boot, fonctions métier non réalisées |
| `alert-service` | 8085 | Socle Spring Boot, règles d'alerte non réalisées |
| Angular | 4200 | Six pages de consultation et d'administration MVP |
| PostgreSQL | 5432 | Bases distinctes `hf_reference`, `hf_quality`, `hf_activity` ; bases `hf_auth` et `hf_alert` préparées |
| Kafka | 9092 hôte / 29092 Docker | Transport des événements, mode KRaft local |

Les traitements importants sont transactionnels. `activity-service` enregistre l'événement appliqué et l'évolution de l'occupation ensemble, déduplique par `eventId` et refuse d'appliquer une séquence manquante. Les migrations SQL passent par Flyway dans chaque service concerné. L'état courant et l'historique ne sont pas une seule table. La diffusion STOMP vers `/topic/activity` intervient après commit et utilise le broker simple Spring, adapté à une seule instance.

## 2. Langages, bibliothèques et outils

| Partie | Choix du dépôt | Usage |
| --- | --- | --- |
| Backend | Java 21, Spring Boot 4.1.3, Spring Cloud 2025.1.2, Maven Wrapper 3.9.9 | Applications indépendantes et Gateway WebFlux |
| Backend métier | Spring MVC, Spring Kafka, Spring Data JPA/JDBC, Validation, Actuator | API, événements, transactions, santé |
| Temps réel | Spring WebSocket/STOMP, `@stomp/stompjs` | Signal de changement d'état puis relecture REST |
| Données | PostgreSQL 17.12, Flyway | Une base par service métier, schéma `app`, migrations versionnées |
| Frontend | Angular 21, TypeScript, Angular Router, SCSS, RxJS | Composants, routes, appels HTTP et état de page |
| Interface | PrimeNG 21, PrimeIcons, Chart.js 4 | Sélecteurs, icônes et graphique d'occupation |
| Simulateur | Python, `confluent-kafka`, `jsonschema` | Événements MED/SUR/PED et état local reprenable |
| Prévisions MVP | Python standard library | Référence `persistence-v1` sans modèle entraîné |
| Infrastructure locale | Docker Compose, `postgres:17.12`, `apache/kafka:4.1.1` | Bases, broker, volumes persistants et initialisation des topics |
| Vérifications | JUnit/Spring Test, Testcontainers, `unittest`, build Angular, validation des contrats | Tests ciblés et compilation |

Angular utilise des composants indépendants et le routage différé. Les vérifications TypeScript et du compilateur Angular sont configurées dans `frontend/tsconfig.json` ; le drapeau global `strict` n'y est pas déclaré. Le graphique utilise Chart.js. Les couleurs et dimensions communes sont dans les variables SCSS de `frontend/src/styles/`.

## 3. Pages et API

| Page | Données et fonctionnement MVP |
| --- | --- |
| Vue en temps réel `/` | `GET /api/dashboard`, historique, cartes KPI, graphique et état MED/SUR/PED. Une notification STOMP déclenche une nouvelle lecture REST. La zone prévisions lit `GET /api/services/{code}/forecasts/latest`. |
| Flux d'événements `/events` | `GET /api/events`, filtres et détail des événements reçus et contrôlés par `quality-service`. |
| Qualité des données `/quality` | Comptes acceptés/rejetés et liste des rejets à partir de `GET /api/events`. |
| Historique `/history` | `GET /api/history/services/{code}` ; mouvements réellement appliqués, filtres de dates et pagination. |
| Alertes `/alerts` | Vue de l'état courant ; aucune règle ou notification métier d'`alert-service` n'est encore implémentée. |
| Administration `/administration` | Lecture et modifications simples des services/sources de `reference-service`, sans authentification pour ce MVP. |

La prévision `persistence-v1` reprend le nombre de lits actuellement occupés aux horizons +15, +30, +45 et +60 minutes. Le worker Python interroge `activity-service` par REST, ignore les données marquées obsolètes et soumet son résultat avec un jeton interne. La table `app.forecast` dans `hf_activity` garde la prévision distincte de l'observation, avec une clé unique `(serviceCode, asOf, modelVersion)`. Le script local crée le jeton en mémoire. **Aucun GRU, apprentissage, PyTorch, FastAPI ou fenêtre historique de 96 points n'est encore réalisé.** La méthode est une référence fonctionnelle, pas une preuve de précision clinique.

## 4. Configuration et lancement local

`infrastructure/docker-compose.yml` ne lance aujourd'hui que PostgreSQL, Kafka et l'initialiseur de topics. Le profil Spring `local` vise les ports Windows ; le profil `docker` contient les adresses DNS internes (`postgres`, `kafka`, noms de services). Les Dockerfiles applicatifs et le Compose complet restent à préparer. `.env.example` liste la configuration ; `.env` contient les valeurs locales et doit rester hors Git. Les données PostgreSQL et Kafka sont conservées dans des volumes nommés. Le frontend utilise actuellement `http://localhost:8080` et `ws://localhost:8080/ws`, point à prendre en compte pour la conteneurisation.

Le chemin normal sous Windows PowerShell, après installation unique des prérequis décrits dans `docs/presentation-realisation.md`, est :

```powershell
& .\scripts\run-local.ps1
```

Le script vérifie les ports, démarre l'infrastructure et les composants fonctionnels, puis vérifie l'alignement entre l'état du simulateur et celui d'`activity-service`. Ouvrir `http://localhost:4200/`. Appuyer sur Entrée dans le terminal pour arrêter les processus et les conteneurs **sans supprimer les volumes**. Les journaux sont dans `.local-run/`.

Commandes de vérification utiles, depuis la racine :

```powershell
docker compose --env-file .env.example --project-directory . -f .\infrastructure\docker-compose.yml config --quiet
& .\backend\mvnw.cmd -f .\backend\pom.xml -pl api-gateway,reference-service,quality-service,activity-service test
Push-Location frontend; npm ci; npm run build; Pop-Location
python .\contracts\validate_contracts.py
& .\.venv\Scripts\python.exe -m unittest discover -s .\python\forecast-service -p 'test_*.py'
```

Les tests Java avec Testcontainers demandent Docker Desktop. `contracts/requirements.txt` doit être installé dans l'interpréteur Python utilisé pour la validation des contrats. La compilation, le démarrage et les tests doivent être vérifiés sur la machine où ils sont exécutés ; les commandes ci-dessus sont des procédures, pas un rapport d'exécution.

## 5. Frontières actuelles pour le travail DevOps

Cette copie n'a pas de dossier `.git`, `.github/workflows/`, Dockerfile applicatif ni configuration Terraform. Le Compose existant est **l'infrastructure locale déjà utilisée** : le compléter sans casser `scripts/run-local.ps1` ni effacer les volumes. Les fichiers `.env`, `.local-run/`, `.venv/`, `node_modules/`, `target/`, `dist/` et les états du simulateur sont ignorés par `.gitignore`. Pour le travail d'équipe, distinguer les fonctions réellement livrées des contrats futurs ; voir `docs/backlog.md` et `docs/roadmap.md`.
