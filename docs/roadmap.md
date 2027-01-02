# Roadmap de réalisation

Les étapes ci-dessous suivent les dépendances du cahier des charges : établir
les contrats avant les consommateurs, valider une chaîne temps réel minimale,
puis étendre les fonctionnalités. Les prédictions viennent après validation du
socle. Une étape est terminée seulement lorsque ses critères d’acceptation sont
vérifiés.

| ID | Étape | Dépend de | Critères d’acceptation |
| --- | --- | --- | --- |
| 0 | Préparer le repository et ses conventions — **terminé** | Aucune | Documentation d’architecture, décisions, conventions, roadmap et fichiers de préparation présents ; l’absence de code et de configuration exécutable est explicitée. |
| 1 | Définir les contrats métier et d’intégration — **terminé** | 0 | Sept événements métier définis par JSON Schema v1 ; neuf topics documentés ; OpenAPI couvre les routes existantes, les lectures demandées et les contrats REST de prédiction du chapitre 4. Exemples valides, invalides et sémantiquement rejetables vérifiés par `python .\contracts\validate_contracts.py`. Les écarts existants (`CHI`/`SUR`, forme de l'outbox référentiel et routes de prédiction non implémentées) sont documentés dans l'ADR-007 sans modifier les services. |
| 2 | Préparer l’environnement local — **terminé** | 0 | PostgreSQL 17.12 et Kafka KRaft démarrent sains ; les cinq bases et rôles sont isolés ; les neuf topics ont trois partitions et réplication 1, et leur initialisation répétée est idempotente ; production/consommation avec clé `serviceCode` et persistance après redémarrage vérifiées. |
| 3 | Créer les fondations backend — **MVP `reference-service`, `quality-service` et `activity-service` livrés** | 1, 2 | Six applications indépendantes Java 21/Spring Boot ; profils local/Docker ; dépendances adaptées ; Gateway routée par propriété. `reference-service` possède son API et son outbox Kafka. `quality-service` valide les événements et publie les événements acceptés. `activity-service` applique les initialisations, admissions et sorties dans `hf_activity`, suit les heartbeats et expose l'état, l'historique et les indicateurs REST. Ses tests PostgreSQL ciblés passent. `auth-service` et `alert-service` restent à réaliser. |
| 4 | Réaliser le premier parcours d’admission | 3 | Un événement simulé valide est contrôlé, appliqué une seule fois par `activity-service`, persisté et consultable ; doublon et événement invalide n’altèrent pas l’occupation. |
| 5 | Afficher les changements en temps réel — **MVP vérifié localement** | 3, 4 | Angular lit l'état et l'historique appliqué via la Gateway, puis relit ces API après une notification STOMP sur `/topic/activity`. Une admission et une sortie issues du simulateur ont été visibles sans rechargement dans le navigateur. Un état local séparé du simulateur a permis d'aligner les séquences avec `hf_activity` sans modifier les volumes existants. |
| 6 | Étendre les fonctionnalités métier et les accès — **pages Angular MVP livrées, backend partiel** | 3, 4, 5 | Les pages Flux, Qualité, Historique et Administration consultent leurs API via la Gateway ; le référentiel peut être modifié avec contrôle de version. La page Alertes montre l'état courant sans inventer d'alertes. Les demandes, capacités dynamiques, anomalies avancées, règles d'alerte, authentification et rôles restent à réaliser. |
| 7 | Valider le socle et sa résilience | 4, 5, 6 | Tests automatisés couvrent doublons, erreurs, événements manquants ou désordonnés, interruption et reprise ; compilation et parcours de bout en bout réussissent ; les états obsolètes ne sont pas présentés comme des zéros. |
| 8 | Intégrer et évaluer la prédiction | 7 | Après vérification du code Python annoncé comme existant, intégration par les API internes du chapitre 4 seulement ; aucune connexion Kafka ou à `hf_activity` depuis Python ; résultats idempotents, datés et distincts des observations ; protocole d’évaluation chronologique documenté. |

## Dépendances importantes

- L’étape 1 fixe les contrats que le simulateur, les applications Java et le
  frontend doivent partager.
- L’étape 2 prépare les outils d’infrastructure et peut être réalisée en
  parallèle de la définition détaillée des contrats métier.
- L’étape 4 nécessite l’infrastructure et les fondations backend, mais reste
  volontairement limitée à un parcours vertical.
- L’étape 5 dépend du premier parcours pour afficher des changements réels et
  traçables plutôt que des données fictives côté interface.
- L’étape 8 attend la validation du socle et l’historique fiable. Son préalable
  inclut de localiser le code `forecast-service` : aucun fichier source Python
  n’était présent dans le repository lors de son inventaire.
- L’étape 2 a été validée avec un projet Docker Compose isolé ; les volumes
  antérieurs du poste n’ont pas été supprimés ni modifiés.
- Le simulateur Python MVP génère les événements v1 d'initialisation,
  d'admission, de sortie et de heartbeat avec état local reprenable. Les
  scénarios avancés restent listés dans `docs/backlog.md`; l'étape 4 demeure
  inachevée jusqu'à la validation du parcours complet dans les microservices.
- `reference-service` est la première tranche métier terminée : son état
  transactionnel est stocké dans `hf_reference`, puis l'outbox assure une
  publication Kafka reprenable. Le MVP de `quality-service` enregistre chaque
  record, rejette les événements invalides sans les relayer et conserve les
  événements valides dans une outbox jusqu'à leur publication. Les traitements
  avancés de qualité et les autres services métier restent à réaliser.

## Mise à jour

Le lot DevOps dispose de Dockerfiles, d'un Compose applicatif, d'une CI préparée et d'un exemple Terraform. Le parcours Docker et Terraform ont été vérifiés avec des données isolées ; l'exécution distante de la CI et l'intégration au dépôt partagé restent à faire. Voir `docs/devops/GUIDE_DEVOPS.md` et `docs/backlog.md`. Les espaces Trello et Confluence restent à créer ou connecter.

Le parcours local des composants MVP dispose d'un script de démarrage et d'arrêt vérifié (`scripts/run-local.ps1`) et d'un déroulé de présentation (`docs/presentation-realisation.md`). Les volumes PostgreSQL et Kafka sont conservés après l'arrêt.

L'étape 8 commence par une référence de persistance `persistence-v1` : calcul Python sur l'état courant frais via REST, conservation idempotente dans `hf_activity` et affichage daté sur le dashboard. Le GRU et son protocole d'évaluation ne sont pas encore réalisés.

La route de lecture des prévisions dans la Gateway autorise désormais l'origine Angular locale ; l'en-tête CORS a été vérifié avec une instance temporaire sur le port 8180.

Mettre cette roadmap à jour lorsqu’une fonctionnalité est réellement terminée.
Ne marquer un critère comme satisfait qu’après avoir exécuté les vérifications
correspondantes.
