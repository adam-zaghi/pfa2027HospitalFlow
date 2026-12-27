# ADR-006 — Outbox transactionnelle du référentiel

- **Statut :** Acceptée
- **Contexte :** `reference-service` doit publier les modifications effectives
  sur `hospital.reference.changed.v1`. Une écriture PostgreSQL suivie d'un
  envoi Kafka direct pourrait laisser les bases désynchronisées si l'un des
  deux systèmes échoue.
- **Décision :**
  - Enregistrer la modification du référentiel et l'événement JSON dans
    `app.reference_outbox`, au sein de la même transaction PostgreSQL.
  - Un relais planifié sélectionne les événements non publiés avec
    `FOR UPDATE SKIP LOCKED`, attend l'accusé du broker, puis date leur
    publication avant de valider la transaction.
  - La sélection ne livre que le plus ancien événement en attente de chaque
    `serviceCode`. Une séquence PostgreSQL d'insertion départage les
    événements même si leurs horodatages ont la même précision. La clé Kafka
    reste `serviceCode`.
  - `eventId` est créé une seule fois et sérialisé dans l'outbox. Une reprise
    renvoie le même identifiant et le même événement ; les consommateurs
    doivent dédupliquer par `eventId`.
- **Conséquences :** La livraison est au moins une fois. Si Kafka accepte un
  message mais que le processus s'arrête avant la validation de
  `published_at`, le message sera renvoyé ; l'identifiant stable rend cette
  répétition détectable par les consommateurs. Les erreurs d'envoi sont
  consignées et la ligne reste en attente pour la prochaine tentative.
- **Limites :** Cette outbox appartient uniquement à `reference-service`.
  Aucun accès direct aux bases d'autres services n'est introduit. La politique
  de rétention des lignes publiées et le chiffrement/authentification Kafka
  seront décidés selon les exigences du déploiement.
