# ADR-008 — État d'activité MVP

`activity-service` conserve deux tables dans `hf_activity` : l'état courant par
service et les mouvements réellement appliqués. La liste des séjours actifs est
stockée dans l'état pour contrôler les sorties sans ajouter une troisième table.
Une transaction verrouille la ligne d'état, vérifie la séquence et l'`eventId`,
puis écrit l'état et le mouvement ensemble. Un trou de séquence est signalé
`DEFERRED_SEQUENCE_GAP` sans modifier l'occupation ; sa récupération automatique
reste au backlog.

La capacité physique provient du snapshot HTTP de `reference-service`, mis en
cache cinq minutes et consulté lors d'une première initialisation, jamais pour
chaque mouvement. Le code historique `CHI` du référentiel est traduit en `SUR`
à cette frontière, conformément aux événements v1. Une indisponibilité HTTP
fait réessayer le record Kafka ; aucune capacité fictive n'est utilisée.

La fraîcheur compare l'horodatage du dernier événement ou heartbeat reçu à
deux minutes. Les événements anciens restent visibles avec `STALE`. Les
compteurs REST proviennent exclusivement des admissions et sorties appliquées,
filtrées sur `appliedAt` entre `from` inclus et `to` exclu. Le taux d'occupation
est exprimé en pourcentage des lits ouverts.
