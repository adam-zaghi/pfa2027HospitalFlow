# ADR-005 — Socle des applications Spring Boot

- **Statut :** Acceptée
- **Contexte :** Les six applications doivent être compilables séparément et
  ensemble, avec Java 21, une Gateway réactive, des services métier isolés et
  une configuration adaptée au poste Windows et au réseau Docker.
- **Décision :**
  - Utiliser un parent Maven agrégateur basé sur Spring Boot 4.1.3 et le BOM
    Spring Cloud 2025.1.2. La matrice officielle Spring Cloud associe la
    release train 2025.1.x à Spring Boot 4.0.x et 4.1.x (à partir de 2025.1.2).
    Les exigences Spring Boot sont Java 17+ et Maven 3.6.3+ ; Java 21 et le
    Maven Wrapper 3.9.9 satisfont ces minima.
  - Chaque application possède son module Maven, sa classe de démarrage, ses
    ressources de configuration et ses tests. Les versions transitives sont
    gérées par les BOM Spring Boot/Spring Cloud ; Testcontainers est centralisé
    dans son BOM.
  - La Gateway utilise Spring Cloud Gateway Server WebFlux et des routes
    statiques configurées par propriétés. Elle n'utilise ni Eureka ni Config
    Server et ne porte aucune règle métier.
  - Les cinq services métier utilisent chacun PostgreSQL, JPA et Flyway, avec
    le schéma `app` comme périmètre. Aucun module métier ne reçoit les
    identifiants d'une autre base.
  - Les profils `local` et `docker` distinguent respectivement `localhost`
    depuis Windows des DNS Compose `postgres`, `kafka` et les noms de services.
    Les secrets sont injectés depuis l'environnement.
  - Les tests des services métier démarrent un PostgreSQL Testcontainers ;
    celui de la Gateway vérifie les destinations déclarées. À cette étape,
    aucune entité, migration ni règle métier vide n'a été créée.
- **Conséquences :** Les applications compilent séparément avec leurs
  dépendances propres. Les cinq services métier ne sont exécutables en
  environnement réel qu'avec leur base accessible. Le périmètre d'origine de
  cette décision était le socle ; l'implémentation ultérieure du référentiel
  et de son outbox est documentée dans l'ADR-006.
- **Sources de compatibilité :**
  - [Spring Boot 4.1 - exigences système](https://docs.spring.io/spring-boot/4.1/system-requirements.html)
  - [Spring Cloud - compatibilité des release trains](https://spring.io/projects/spring-cloud#overview)
  - [Spring Cloud Gateway Server WebFlux - démarrage](https://docs.spring.io/spring-cloud-gateway/reference/spring-cloud-gateway-server-webflux/starter.html)
