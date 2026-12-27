# Frontend HospitalFlow

Le frontend Angular propose six pages : **Vue en temps réel**, **Flux
d’événements**, **Qualité des données**, **Historique**, **Alertes** et
**Administration**. La vue en temps réel lit
`/api/dashboard` et `/api/history/services/{code}` via la Gateway locale. Elle
s'abonne à `/topic/activity` sur `ws://localhost:8080/ws` ; chaque notification
déclenche une nouvelle lecture REST, afin d'afficher uniquement des mouvements
appliqués. Le filtre agit sur l'occupation, le graphique et les mouvements ;
le compteur d'admissions reste global, comme l'indique sa carte. La
courbe utilise les huit derniers mouvements appliqués aujourd'hui et l'état
courant. Les anciennes fixtures restent dans un fichier séparé, mais la page
ne les utilise plus.

Flux d’événements lit `/api/events` (filtres, pagination et détail JSON). Qualité
des données affiche les totaux validés/rejetés et les rejets récents issus de
ce même endpoint. Historique lit les mouvements appliqués de
`/api/history/services/{code}`. Administration lit le référentiel et permet de
renommer un service ou d'activer/désactiver une source avec la version attendue
par l'API. La page Alertes montre uniquement l'état des services ; les règles
et notifications d'alerte attendent l'implémentation d'`alert-service`.
Toutes les lectures et modifications passent par la Gateway. L'URL est locale
pour ce MVP. Aucune authentification n'est encore appliquée à l'administration.

Le projet utilise Angular 21, des composants standalone, TypeScript strict,
SCSS, Angular Router, PrimeNG 21, PrimeIcons et Chart.js. PrimeNG 21 conserve
la licence MIT et n'exige pas de clé pour cette maquette.

Depuis PowerShell, à la racine du repository :

```powershell
cd .\frontend
npm.cmd ci # une fois, ou après modification des dépendances
npm.cmd run start -- --host localhost
```

Ouvrir `http://localhost:4200/`. Cette origine correspond à la configuration
CORS locale de la Gateway et d'`activity-service`. Pour afficher des données,
démarrer aussi PostgreSQL, Kafka, `reference-service`, `quality-service`,
`activity-service`, `api-gateway` et le simulateur. La page signale une Gateway
indisponible ou un service non initialisé ; le bouton **Actualiser** relit les
API si nécessaire. La compilation se vérifie avec `npm.cmd run build`.
Les commandes backend figurent dans `../backend/README.md`, et la préparation
d'un état de simulateur cohérent avec une base existante dans
`../python/simulator/README.md`.
