# HospitalFlow : guide DevOps académique

## Périmètre et architecture

Le MVP relie le simulateur à Kafka, puis `quality-service` et `activity-service` à PostgreSQL. La Gateway expose REST et WebSocket à Angular ; le worker de prévision utilise REST. Authentification, règles d'alertes et modèle GRU ne sont pas terminés. Le chemin Windows éprouvé est décrit dans `../presentation-realisation.md`.

## Git et GitHub

Le dépôt officiel est [adam-zaghi/pfa2027HospitalFlow](https://github.com/adam-zaghi/pfa2027HospitalFlow), dont la branche principale actuelle est `master`. Travailler dans un clone et comparer les changements avant intégration. Ne pas pousser `.env`, données, `node_modules`, `.venv`, volumes ou état Terraform ; `.gitignore` les exclut.

Flux proposé : `master` stable, une branche `feature/description` par sujet, petits commits décrivant les changements, pull request vers `master`, CI verte et revue par un membre avant fusion. Exemple depuis un clone :

```powershell
git switch master
git pull --ff-only
git switch -c feature/devops-ci
git status
# Vérifier les changements, puis sélectionner explicitement les fichiers.
git add .github/workflows/ci.yml
git commit -m "ci: ajouter les vérifications automatiques"
git push -u origin feature/devops-ci
```

Ces commandes de commit et push nécessitent une décision de l'équipe. Créer ensuite une pull request sur GitHub ; ne pas initialiser un nouveau dépôt à l'aveugle.

## Docker

`infrastructure/docker-compose.yml` conserve son rôle initial. Le second fichier ajoute les quatre services Java fonctionnels, Angular et le worker de prévision. Les images Java et Angular utilisent deux étapes ; Python est exécuté par un utilisateur non root. Le navigateur utilise `localhost:4200` et la Gateway `localhost:8080` ; les services utilisent les noms DNS Docker. Les profils Docker autorisent l'origine locale Angular.

Le simulateur est un profil séparé : il vérifie son état et celui de l'activité avant toute publication et refuse les événements en attente. Ne jamais exécuter simultanément le simulateur Windows et celui du conteneur. Les contrôles de santé attendent la disponibilité des services Java avant de lancer leurs dépendants. Vérifier les ports 4200 et 8080 et la disponibilité de PostgreSQL/Kafka avant tout essai.

Exemple PowerShell depuis la racine, avec `.env` local déjà configuré :

```powershell
$env:FORECAST_INTERNAL_TOKEN = [guid]::NewGuid().ToString('N')
docker compose --env-file .env --project-directory . -f infrastructure/docker-compose.yml -f infrastructure/docker-compose.apps.yml config --quiet
docker compose --env-file .env --project-directory . -f infrastructure/docker-compose.yml -f infrastructure/docker-compose.apps.yml --profile simulation up -d --build
docker compose --env-file .env --project-directory . -f infrastructure/docker-compose.yml -f infrastructure/docker-compose.apps.yml ps
```

Le token est transmis au worker et à activity-service dans cette session, sans le versionner. Le simulateur réutilise `python/simulator/.simulator-demo-state.json` et refuse de démarrer en cas de désaccord ou d'événement en attente. Consulter ses logs et réconcilier les états sans supprimer les données si nécessaire. Ouvrir `http://localhost:4200/`. Pour arrêter les services :

```powershell
docker compose --env-file .env --project-directory . -f infrastructure/docker-compose.yml -f infrastructure/docker-compose.apps.yml --profile simulation stop
```

Ne pas supprimer les volumes. Un essai isolé a vérifié le dashboard des trois services, une prévision, une notification STOMP, la reprise du simulateur et les contrôles de santé. Les volumes de cet essai sont distincts des volumes existants. L'essai ne constitue pas une validation de chaque scénario métier ni de la CI GitHub distante.

## CI GitHub Actions

Le fichier `.github/workflows/ci.yml` lance sur push et pull request : contrats et tests Python, compilation Angular, tests Maven avec Testcontainers, construction des images et validation Terraform. Les jobs frontend et backend conservent leurs résultats comme artefacts téléchargeables dans GitHub Actions pendant sept jours. Chaque échec rend le job concerné rouge. Le déploiement local est déclenché manuellement après une CI réussie ; il n'y a ni publication d'image ni déploiement distant automatique. Consulter l'onglet Actions pour vérifier le résultat effectif de chaque exécution.

### Livraison sur Docker local

Depuis un clone Git propre au commit testé, avec Docker Desktop démarré, GitHub CLI (`gh`) authentifié et `.env` configuré, le script ci-dessous vérifie que l'exécution CI demandée a réussi pour exactement ce commit. Il construit ensuite les images **localement à partir de ce commit** et démarre Compose. Les images ne proviennent pas des artefacts GitHub ; aucun runner distant n'accède au poste local. Par défaut le simulateur ne démarre pas. L'option `-WithSimulator` exige un état cohérent avec la base ; ne jamais lancer en parallèle le simulateur Windows.

```powershell
# Remplacer 123456 par l'identifiant numérique d'une exécution CI réussie.
.\scripts\deploy-local.ps1 -RunId 123456 -VerifyOnly
.\scripts\deploy-local.ps1 -RunId 123456 -WithSimulator
```

Par défaut le résultat est recherché dans `elarabisamir/pfa2027HospitalFlow`. Pour utiliser une exécution d'un autre dépôt, ajouter `-GitHubRepository 'proprietaire/depot'`. Le script refuse un clone modifié, une CI en échec ou un commit différent. `-VerifyOnly` vérifie ces conditions et Compose sans démarrer de conteneur. L'arrêt est identique à celui décrit ci-dessus et ne supprime pas les volumes. Cette livraison est déclenchée manuellement sur le poste, après la CI ; elle ne configure pas un déploiement distant automatique.

## Terraform isolé

L'exemple `terraform/` crée un conteneur nginx avec une petite page HospitalFlow sur `127.0.0.1:8099`. Il ne déploie pas l'application, ne possède ni les volumes ni le réseau Compose, et ne demande pas de cloud. Docker Desktop et l'accès au registre Terraform sont nécessaires.

```powershell
Push-Location terraform
terraform fmt -check
terraform init
terraform validate
terraform plan
terraform apply
terraform output
# Après vérification de l'URL et du plan de destruction :
terraform destroy
Pop-Location
```

`apply` et `destroy` demandent confirmation. Avant `destroy`, vérifier que le plan ne concerne que `docker_container.preview` et `docker_image.preview` de cet exemple ; conserver le fichier d'état local jusqu'à la fin du nettoyage. L'image reste en cache. Ne pas importer les ressources du projet dans cet état.

## Trello : contenu à créer

Créer les listes **Backlog**, **À faire**, **En cours**, **En revue**, **Terminé**. Sur chaque carte : attribuer un membre réel, ajouter le lien de la PR et de la page Confluence, puis déplacer la carte après revue. Suggestions :

| Carte | Critère d'acceptation |
| --- | --- |
| Git et branches | Dépôt officiel identifié, `master` et une PR revue |
| Images Docker | Images des composants utiles construites et vérifiées |
| Compose | Services accessibles et événements cohérents, volumes conservés |
| CI | Jobs GitHub verts pour une PR réelle |
| Terraform | `fmt`, `validate`, `plan`, aperçu et nettoyage vérifiés |
| Documentation | Pages Confluence relues et liées aux cartes |

## Confluence : pages à préparer

1. **Accueil HospitalFlow** : objectif, équipe, liens vers GitHub, Trello et les pages ci-dessous.
2. **Architecture** : diagramme de `../../tech.md`, responsabilités, ports, état réel des fonctionnalités.
3. **Installation et conteneurs** : prérequis, `.env` local, script Windows, commandes Docker ci-dessus et procédure d'arrêt.
4. **Pipeline CI** : déclencheurs, jobs, tests et résultat du dernier passage GitHub.
5. **Décisions DevOps** : branches courtes, volumes conservés, Terraform isolé, et limites du MVP.

Les liens, responsables, captures et résultats doivent provenir des espaces réels de l'équipe. Ce document est un modèle prêt à copier ; aucune carte ou page distante n'a été créée ici.
