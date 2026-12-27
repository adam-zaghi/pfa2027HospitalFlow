# Simulateur HospitalFlow (MVP)

Le simulateur génère des événements fictifs pour `MED`, `SUR` et `PED`, puis
les publie sur `hospital.raw.v1` avec `serviceCode` comme clé Kafka. Au premier
lancement, il envoie un `INITIAL_STATE` par service avec les capacités
physiques du référentiel comme lits ouverts et une occupation initiale de 60 %.
Ensuite, il produit une admission ou une sortie aléatoire à intervalle régulier
(3 secondes par défaut) et un heartbeat par service toutes les 30 secondes.
Les heartbeats n'avancent pas la séquence métier.

Le simulateur utilise le code canonique `SUR` et 30 lits physiques. Le
`reference-service` actuellement livré emploie encore `CHI` pour la chirurgie ;
cette incompatibilité est documentée dans
[`../../docs/decisions/ADR-007-contracts-v1.md`](../../docs/decisions/ADR-007-contracts-v1.md)
et devra être résolue avant de connecter le validateur métier au référentiel.

Le fichier `.simulator-state.json` est créé dans ce dossier. Il conserve les
séquences, les séjours actifs et les événements en attente. L'état et
l'événement sont écrits atomiquement avant la publication ; un message non
confirmé est retenté avec le même `eventId`. Un retry peut donc livrer un
doublon, que le consommateur doit dédupliquer selon le contrat.

## Démarrage avec Windows PowerShell

Depuis la racine du repository, démarrer Kafka selon
[`../../infrastructure/README.md`](../../infrastructure/README.md), puis :

```powershell
python -m venv .\.venv
& .\.venv\Scripts\Activate.ps1
python -m pip install -r .\python\simulator\requirements.txt
$env:KAFKA_BOOTSTRAP_SERVERS = 'localhost:9092'
$env:MOVEMENT_INTERVAL_SECONDS = '3'
$env:HEARTBEAT_INTERVAL_SECONDS = '30'
$env:INITIAL_OCCUPANCY_RATIO = '0.6'
```

Le chemin du fichier d'état est configurable avec `SIMULATOR_STATE_PATH`.
`SIMULATOR_RANDOM_SEED` peut fixer la graine aléatoire pour reproduire une
séquence de tests.

### Démonstration avec une base d'activité déjà remplie

Si le fichier du simulateur contient des séquences ou des séjours différents
de ceux enregistrés dans `hf_activity`, les nouveaux mouvements sont refusés.
Après avoir démarré PostgreSQL et `activity-service`, créer **une fois** un
nouveau fichier de démonstration en lecture seule de la base :

```powershell
& .\python\simulator\prepare_demo_state.ps1
$env:SIMULATOR_STATE_PATH = Join-Path (Get-Location) 'python\simulator\.simulator-demo-state.json'
```

Le script ne modifie ni la base ni `.simulator-state.json`. Il refuse d'écraser
un fichier de démonstration existant. Aux démarrages suivants, réutiliser le
même `SIMULATOR_STATE_PATH` sans relancer le script. Pour une connexion locale
plus rapide sous Windows, utiliser `127.0.0.1:9092` pour
`KAFKA_BOOTSTRAP_SERVERS`.

Ajouter `python` au chemin de recherche des modules et lancer le simulateur :

```powershell
$env:PYTHONPATH = Join-Path (Get-Location) 'python\simulator'
python -m simulator.main
```

Les autres variables facultatives sont `MOVEMENT_INTERVAL_SECONDS`,
`HEARTBEAT_INTERVAL_SECONDS`, `INITIAL_OCCUPANCY_RATIO`,
`SIMULATOR_STATE_PATH` et `SIMULATOR_RANDOM_SEED`. Les intervalles doivent
être positifs et le ratio compris entre 0 et 1. Arrêter proprement avec
`Ctrl+C`.

## Tests

```powershell
$env:PYTHONPATH = Join-Path (Get-Location) 'python\simulator'
python -m unittest discover -s .\python\simulator\tests -v
```

Le MVP ne simule pas encore les admissions en attente, les changements de
capacité, les anomalies ou les pannes ; ces scénarios sont suivis dans
[`../../docs/backlog.md`](../../docs/backlog.md).
