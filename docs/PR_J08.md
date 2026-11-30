# J08 — Pressoir, indicateurs MongoDB et alerte automatique de maturité

**Branche** : `feat/j08-pressoir-indicateurs` (créée depuis `origin/feat/j07-field-operations` au commit `5e1acc8`, PR #7 encore ouverte au moment de la création ; ne pas fusionner avant intégration de #7 dans `main`).

## Changements principaux

- **Modèle & Index MongoDB (`MongoIndexConfig`)** : collections `pressoirs`, `receptions`, `pesees`, `alertes`, `scheduler_locks`, champ optionnel `parcelles.indiceMaturite`, index uniques anti-doublon et géospatial `2dsphere`.
- **Parcours Pressoir (`/api/pressoir/**`)** :
  - Réception liée à la tournée J07 et aux récoltes/bennes avec conservation des 3 mesures (`quantiteEstimeeKg`, `quantiteDeclareeTerrainKg`, `poidsMesurePressoirKg`).
  - Contrôle atomique de capacité (`findAndModify` + `$expr`) résistant aux réceptions simultanées.
  - Passage de `Recolte` à `LIVREE` à la réception puis `PESEE` à la pesée ; gestion des tournées `INTERROMPUE` à collecte partielle (`INTERROMPUE` sur les récoltes non collectées).
  - Validation poids net / unité `KG` / précision 3 décimales, règles d'écart paramétrées, protection anti-doublon + `Idempotency-Key`, corrections tracées (`valeurInitialeKg`, `nouvelleValeurKg`, `motif`), saisie qualité et historique unifié.
  - Bonus : orientation intelligente (`GET /api/pressoir/orientation`).
- **Indicateurs & Alertes** :
  - `GET /api/dashboard/indicateurs` par agrégations MongoDB en `Africa/Tunis` (périodes vides, interruptions et corrections gérées).
  - `MaturiteAlertService` (`@Scheduled`) avec verrou distribué MongoDB, index unique partiel et cooldown 24 h ; endpoints `/api/alertes/**`.
- **Frontend connecté** : `PressoirPage`, `AlertsPage` et `Dashboard` branchés en mode API (démonstration J01 préservée hors API).

## Vérifications

- `cd backend && ./mvnw -B -ntp package` : **118/118 tests JUnit réussis**.
- `cd frontend && npm run typecheck && npm run lint && npm run build && npm test` : **30/30 Vitest réussis**.
- `cd frontend && npm run test:e2e` : **16/16 Playwright locaux réussis**.
- `cd frontend && JAVA_HOME=... python3 scripts/verify-live.py` : **3/3 scénarios Playwright réels réussis** sur base MongoDB isolée.

## Essai en revue

1. Démarrer MongoDB et le backend (`cd backend && ./mvnw spring-boot:run`), puis le frontend (`cd frontend && npm run dev`) avec `VITE_API_ENABLED=true`.
2. Clôturer `T-001` avec `chef@oliveconnect.tn`, puis se connecter avec `pressoir@oliveconnect.tn` : réceptionner `T-001` sur `PRS-SFX-01`, enregistrer la pesée, tester une correction tracée, saisir la qualité et vérifier `/dashboard` et `/alertes`.
