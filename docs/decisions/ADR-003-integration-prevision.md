# ADR-003 — Frontière REST du service de prédiction

- **Statut :** Acceptée
- **Contexte :** La prédiction est un lot distinct du socle de visualisation et
  doit exploiter un historique dont la qualité a été validée.
- **Décision :** `forecast-service` Python récupère les séries et indicateurs
  auprès d’`activity-service` et lui transmet les résultats exclusivement par
  API REST interne authentifiée, selon le chapitre 4 du cahier des charges.
  `activity-service` demeure propriétaire des données de prévision persistées
  dans `hf_activity`. Le service Python ne communique pas avec Kafka et ne lit
  aucune base de données de microservice.
- **Conséquences :** L’enregistrement d’un résultat doit être idempotent selon
  la clé `(serviceCode, asOf, modelVersion)`. Une indisponibilité de la
  prédiction ne doit pas masquer les observations. Les prévisions restent
  explicitement datées et ne sont jamais présentées comme des faits ou des
  décisions automatiques.
- **Note d’inventaire :** Aucun fichier source Python n’a été trouvé dans
  `python/forecast-service/` lors de la préparation de cette décision. Le code
  annoncé comme existant doit être localisé avant toute modification ou
  intégration.

## Étape MVP de démonstration

Le dossier Python ne contenait que `.gitkeep` avant cette étape. Faute de 24 heures de données fiables et de modèle entraîné, le premier calcul opérationnel est la **persistance** : l'occupation observée et fraîche est reportée aux horizons 15, 30, 45 et 60 minutes. Il porte la version explicite `persistence-v1`. Python lit l'état par REST directement dans `activity-service`, sans Kafka ni accès SQL, puis soumet les estimations via le contrat interne. `activity-service` conserve les prévisions dans une table distincte et contrôle la clé d'idempotence. Le navigateur lit la dernière prévision via la Gateway et affiche sa date et sa méthode. Le GRU, l'entrée de 96 observations et la validation chronologique restent des étapes ultérieures ; aucune précision de prédiction n'est revendiquée pour cette référence.
