# ADR-004 — Infrastructure locale Docker

- **Statut :** Acceptée
- **Contexte :** Les microservices nécessitent un PostgreSQL local et un
  transport événementiel communs pour le développement ; l’environnement cible
  ne doit pas introduire ZooKeeper ni mutualiser la propriété des bases.
- **Décision :** Utiliser une instance PostgreSQL 17.12 et l’image officielle
  `apache/kafka:4.1.1` en mode KRaft combiné pour le développement local. Une
  base et un rôle applicatif distincts sont prévus pour chacun des cinq
  microservices métier. Les données persistent dans des volumes nommés.
  PostgreSQL initialise les bases et schémas au premier démarrage ; Flyway
  créera ultérieurement les tables métier. Un service éphémère Kafka crée
  idempotemment les neuf topics documentés, chacun à trois partitions et avec
  réplication à un.
- **Réseau :** Un bridge Compose dédié fournit le DNS de service aux
  conteneurs. Deux listeners client distincts annoncent des adresses adaptées
  à leur contexte : `localhost:<port hôte>` pour les clients Windows et
  `kafka:29092` pour les conteneurs. Les ports hôtes sont liés à `127.0.0.1`.
  Le listener contrôleur KRaft n’est pas publié. Le réseau Docker
  `internal: true` n’est pas utilisé, car il empêche les clients Windows
  d’accéder aux ports publiés.
- **Conséquences :** Un seul broker et un facteur de réplication de 1 ne
  fournissent aucune haute disponibilité ; cela convient uniquement au
  développement local. Les scripts PostgreSQL ne s’exécutent qu’à
  l’initialisation d’un volume vide. Modifier les mots de passe dans `.env`
  n’altère pas les rôles d’un volume existant. Les volumes ne doivent pas être
  supprimés pour appliquer ces changements.
- **Validation :** Les tags et les propriétés KRaft ont été vérifiés dans la
  documentation officielle et dans les métadonnées des images. Docker Compose
  a été validé ; les deux services sont passés healthy. Les cinq bases et leurs
  privilèges ont été vérifiés, l’initialisation répétée des neuf topics a
  réussi, un message Kafka a été produit/consommé avec sa clé, et les données
  PostgreSQL/Kafka ont persisté après arrêt et redémarrage sans suppression de
  volume.
