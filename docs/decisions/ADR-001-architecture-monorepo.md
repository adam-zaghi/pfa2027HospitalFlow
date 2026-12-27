# ADR-001 — Monorepository et applications séparées

- **Statut :** Acceptée
- **Contexte :** Le projet réunit un frontend, six applications Spring Boot,
  des applications Python, des contrats partagés et une infrastructure de
  développement.
- **Décision :** Conserver ces composants dans un monorepository organisé par
  domaine (`backend/`, `frontend/`, `python/`, `contracts/`,
  `infrastructure/` et `docs/`). Chaque application reste un module
  indépendant avec son propre outillage et son propre cycle de validation.
- **Conséquences :** Les contrats communs sont visibles au même endroit et les
  évolutions de bout en bout peuvent être relues ensemble. La CI devra cibler
  les modules concernés afin de ne pas imposer un couplage de construction.
  Les six modules Spring Boot sont désormais initialisés sous `backend/` ;
  leurs fonctionnalités métier restent à développer.
