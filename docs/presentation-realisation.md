# Présentation de la réalisation

## Lancer la démonstration

Prérequis installés une seule fois : Docker Desktop, Java 21, Maven, Node.js/npm et Python. Depuis la racine du projet, préparer les fichiers locaux une seule fois :

```powershell
Copy-Item .env.example .env # seulement si .env n'existe pas ; adapter ses mots de passe locaux
python -m venv .venv
& .\.venv\Scripts\python.exe -m pip install -r .\python\simulator\requirements.txt
Push-Location frontend
npm ci
Pop-Location
```

Démarrer Docker Desktop avant chaque démonstration. Les commandes de préparation ne sont à répéter que si les dépendances changent ou si un environnement local manque.

Dans PowerShell, à la racine du projet :

```powershell
& .\scripts\run-local.ps1
```

Le script démarre PostgreSQL et Kafka avec Docker Compose, puis `reference-service`, `quality-service`, `activity-service`, `api-gateway`, Angular, le simulateur Python et le worker de prévision. Ouvrir `http://localhost:4200/`. Appuyer sur Entrée dans le terminal du script pour arrêter ces processus et les conteneurs Kafka/PostgreSQL. Les données Docker et l'état du simulateur sont conservés. Les journaux sont dans `.local-run/`.

Pour un essai limité à deux minutes :

```powershell
& .\scripts\run-local.ps1 -DurationSeconds 120
```

Le script contrôle la cohérence entre l'état sauvegardé du simulateur et la base d'activité avant de publier de nouveaux mouvements. S'il refuse de démarrer, lire son message et les journaux, puis réconcilier les états ; ne pas supprimer les volumes ni le fichier d'état pour masquer une différence.

## Déroulé conseillé, 8 à 10 minutes

1. **Architecture (1 minute).** Montrer le trajet d'un événement : simulateur Python → Kafka brut → `quality-service` → Kafka validé → `activity-service` → PostgreSQL. Angular interroge les API et reçoit les notifications WebSocket via `api-gateway`. `reference-service` fournit les informations sur les services hospitaliers.
2. **Vue en temps réel (2 minutes).** Présenter les cartes de lits occupés, disponibles et taux d'occupation, le graphique, MED/SUR/PED et les mouvements récents. Montrer que les valeurs changent lorsqu'une admission ou une sortie est effectivement appliquée. Le WebSocket signale la mise à jour ; Angular relit alors l'état depuis l'API.
3. **Flux d'événements (1 minute).** Montrer les événements reçus par `quality-service`, les filtres service/statut/identifiant, le détail lisible et le JSON. La réception d'un événement et son application au nombre de lits sont deux étapes distinctes.
4. **Qualité des données (1 minute).** Montrer les nombres d'événements acceptés et rejetés, le taux de rejet et la liste des rejets. Expliquer qu'un événement rejeté n'est pas appliqué par `activity-service`.
5. **Historique (1 minute).** Choisir MED, SUR ou PED et une période. Montrer les mouvements réellement appliqués, avec leurs dates et la pagination. C'est une lecture de l'historique d'activité, distincte du flux reçu.
6. **Alertes (30 secondes).** Montrer la situation actuelle des services. Préciser que les règles d'alerte et les acquittements ne sont pas encore implémentés dans `alert-service`.
7. **Administration (1 minute).** Montrer les services et sources du référentiel. Modifier au besoin le nom d'un service pour démontrer l'enregistrement via la Gateway. Éviter de désactiver une source pendant la démonstration du simulateur. L'authentification et les rôles restent à réaliser.
8. **Prévisions (1 minute).** Revenir à la Vue en temps réel et cliquer sur « Actualiser » si le worker vient de calculer. Montrer les quatre horizons par service. `persistence-v1` reprend l'occupation observée et fraîche : c'est une référence de comparaison, pas un GRU entraîné. Montrer la date de calcul et le message d'indisponibilité avant la première prévision.
9. **Conclusion (30 secondes).** Résumer la chaîne fonctionnelle. Citer les limites MVP : alertes métier, authentification et GRU non réalisés.

## À montrer sur l'écran

Préparer le navigateur à `http://localhost:4200/` et garder le terminal du script visible. Pour démontrer une évolution, noter une occupation puis attendre un mouvement réellement appliqué et montrer la nouvelle valeur dans **Vue en temps réel**, puis retrouver ce mouvement dans **Historique**. Terminer en appuyant sur Entrée dans le terminal ; le script doit afficher l'arrêt de chaque processus et des conteneurs, sans effacer les données.
