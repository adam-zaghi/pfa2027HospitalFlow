# Backlog

## simulator

- Ajouter des scénarios de saturation et de forte affluence.
- Ajouter l'injection contrôlée d'anomalies dans les événements.
- Simuler les demandes de lits et leur annulation.
- Simuler les changements de capacité ouverte.
- Simuler l'interruption d'une source de données.
- Concevoir une reprise avancée après incident au-delà du journal local MVP.

## quality-service

- Publier les accusés de validation et de rejet sur `hospital.quality.result.v1`.
- Ajouter l'imputation avancée et la détection statistique des anomalies.
- Ajouter la gestion avancée des doublons et des conflits métier.
- Ajouter la consultation et le retraitement contrôlé de la quarantaine.
- Ajouter les statistiques avancées et l'API des anomalies de qualité.
- Ajouter la gestion avancée des événements désordonnés.
- Aligner le routage des heartbeats du simulateur avec le topic dédié.

## activity-service

- Gérer les demandes d'admission et les files d'attente.
- Gérer les modifications dynamiques de capacité ouverte.
- Ajouter les agrégations historiques avancées.
- Récupérer automatiquement les séquences manquantes.
- Ajouter les projections avancées du référentiel et les changements de source.
- Intégrer les prédictions via les API internes prévues.
- Ajouter les mécanismes de résilience complémentaires et les résultats d'application Kafka.

## Temps réel et Gateway

- Ajouter l'authentification JWT aux connexions WebSocket.
- Contrôler les autorisations par destination STOMP.
- Synchroniser les notifications entre plusieurs instances d'`activity-service`.
- Permettre la reprise avancée des notifications manquées.
- Superviser les connexions et les abonnements WebSocket.

## alert-service

- Implémenter les règles, la consultation et l'acquittement des alertes dans `alert-service`.

## auth-service

- Protéger les modifications du référentiel par authentification et rôles.

## frontend

- Rendre l'URL de la Gateway configurable hors développement local.
- Brancher la page Alertes sur les règles et notifications du futur `alert-service`.
- Protéger les actions d'administration avec l'authentification et les rôles.

## forecast-service

- Construire les fenêtres fiables de 96 observations sur 24 heures dans `activity-service` et exposer `prediction-input`.
- Entraîner et comparer le GRU, la persistance, le naïf saisonnier, la forêt aléatoire et le LSTM sur une chronologie simulée suffisante.
- Versionner les poids, le normaliseur et le rapport d'évaluation du modèle retenu.
- Exposer le calcul Python via FastAPI et planifier l'inférence toutes les 15 minutes hors du script local.
- Ajouter les droits dédiés du service interne et la notification WebSocket après enregistrement d'une prévision.

## DevOps

- Établir le dépôt Git partagé, le flux de branches et la revue par pull request.
- Mettre en place le suivi Trello et les pages Confluence de l'équipe.
- Vérifier d'autres scénarios métier et la reprise après interruption du parcours Docker avec les données de l'équipe.
- Exécuter la CI sur le dépôt GitHub de l'équipe et valider les tests et les images sur le runner.
- Valider le script de livraison Docker locale sur le poste de démonstration et documenter tout déploiement distant si l'équipe en choisit un.

