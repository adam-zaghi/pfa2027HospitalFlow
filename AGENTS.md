# HospitalFlow — consignes pour les agents

## Contexte du projet

HospitalFlow est une plateforme de collecte, de traitement et de visualisation
en temps réel des flux hospitaliers de médecine, chirurgie et pédiatrie.
L’architecture cible et l’état constaté du repository sont décrits dans
[`README.md`](./README.md) et [`docs/architecture/overview.md`](./docs/architecture/overview.md).

## Règles de développement

- Examiner le code existant avant toute modification.
- Respecter les responsabilités des microservices.
- Utiliser une base de données distincte par microservice métier.
- Interdire les accès directs aux bases des autres services.
- Utiliser des DTO pour les échanges REST.
- Ne jamais exposer directement les entités JPA.
- Utiliser l’injection par constructeur.
- Utiliser Flyway pour les migrations.
- Utiliser des transactions pour les opérations métier atomiques.
- Garantir l’idempotence des traitements Kafka.
- Centraliser la gestion des exceptions dans chaque service.
- Éviter les abstractions inutiles et les dépendances superflues.
- Respecter les principes SOLID sans surarchitecture.
- Utiliser des noms de classes et variables en anglais.
- Rédiger la documentation fonctionnelle en français.
- Ne jamais stocker de secrets dans le repository.
- Ne pas écraser les modifications existantes.
- Ne pas modifier les modules hors du périmètre demandé.
- Ne jamais faire de commit ou de push sans instruction explicite.
- Exécuter les tests et compilations pertinents après modification.
- Ne jamais déclarer un test réussi sans l’avoir exécuté.
- Documenter les décisions techniques importantes.
- Mettre à jour la roadmap après chaque fonctionnalité terminée.

## Mode de développement MVP

- Ce projet académique vise une application fonctionnelle, facile à démarrer et
  à démontrer avec des résultats cohérents. Choisir l'implémentation la plus
  simple qui satisfait ce besoin.
- Avant d'ajouter des fonctions ou des pages, vérifier le parcours complet
  simulateur → Kafka → services → Gateway → Angular et la cohérence des états
  et des séquences entre ses étapes.
- Implémenter uniquement les fonctionnalités explicitement demandées.
- Privilégier une solution simple, lisible et maintenable.
- Respecter les contrats et l'architecture existants.
- Ne pas anticiper les fonctionnalités futures.
- Ne pas introduire de dépendances ou de patterns inutiles.
- Lire uniquement les fichiers pertinents pour la tâche.
- Éviter les analyses exhaustives du repository.
- Ne pas modifier les autres microservices sans nécessité.
- Ne pas générer de documentation volumineuse.
- Exécuter uniquement les tests et compilations nécessaires au module.
- Privilégier quelques tests métier ciblés.
- Ne pas effectuer de refactoring hors périmètre.
- Ne pas effectuer de commit ou push automatiquement.
- Ne jamais supprimer les données ou volumes existants.
- Pour chaque fonctionnalité reportée, ajouter une ligne concise dans
  `docs/backlog.md`, dans une section correspondant au module concerné.
- Ne pas ajouter de classes vides ou de méthodes fictives pour les
  fonctionnalités futures.

## Frontières d’architecture

- `api-gateway` est le point d’entrée des appels du frontend et relaie les
  connexions temps réel vers le service propriétaire des données concernées.
- `auth-service` gère les utilisateurs, rôles et périmètres d’accès.
- `reference-service` possède le référentiel des services hospitaliers et des
  sources.
- `quality-service` contrôle, normalise et trace les événements entrants ainsi
  que leurs anomalies.
- `activity-service` applique les mouvements valides, possède l’état et
  l’historique d’activité, et diffuse les mises à jour correspondantes.
- `alert-service` possède les règles, alertes et acquittements.
- Chaque service métier accède uniquement à sa base. Les échanges entre
  services passent par des API ou des événements Kafka, jamais par des
  jointures ou accès directs à la base d’un autre service.
- `forecast-service` communique avec `activity-service` par les contrats REST
  définis au chapitre 4 du cahier des charges. Il ne communique pas avec Kafka
  et ne lit pas directement la base d’activité.
- Les estimations de prédiction restent distinctes des observations et ne
  déclenchent aucune décision hospitalière automatique.

## Façon de travailler

Pour chaque tâche, commencer par présenter un plan court, puis réaliser les
modifications autorisées. Garder les changements ciblés et respecter les
fichiers existants. Avant de conclure, exécuter les vérifications pertinentes
et distinguer clairement les vérifications réellement exécutées de celles qui
restent à faire.

À la fin de chaque tâche, indiquer :

- les fichiers créés et modifiés ;
- les choix techniques et leur justification ;
- les vérifications réellement exécutées ;
- les commandes de lancement adaptées à Windows PowerShell ;
- les problèmes restants ;
- une explication pédagogique du fonctionnement du code concerné.

Ne pas déclarer une application lançable lorsqu’elle n’a pas encore été
implémentée ou configurée. En particulier, préserver tout code de prédiction
existant et vérifier son emplacement avant d’y toucher.
