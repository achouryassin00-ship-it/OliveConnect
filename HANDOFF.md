# Passation — Jour 8 vers Jour 9

- **Auteur sortant (Jour 8)** : Ben Ayed (Pressoir, Pesée, Qualité, Indicateurs MongoDB & Alerte de maturité).
- **Prochain responsable (Jour 9)** : Ben Slima (Tests globaux, audit sécurité/résilience, finalisation / déploiement ou bonus).
- **Branche** : `feat/j08-pressoir-indicateurs`, créée depuis `origin/feat/j07-field-operations` (`5e1acc8`), **car la PR #7 J07 n'était pas encore fusionnée dans `origin/main` (`785aed6`)**. Cette dépendance est explicitement documentée dans [docs/PR_J08.md](docs/PR_J08.md).
- **Archives** : [docs/HANDOFF_J07.md](docs/HANDOFF_J07.md), [docs/HANDOFF_J06.md](docs/HANDOFF_J06.md).

---

## 1. Travail livré au Jour 8

### A. Rapprochement J05 / J07 / J08 & Cycle de vie
- Chaque `ReceptionPressoir` relie sa `Tournee` (`TERMINEE` ou `INTERROMPUE` avec au moins 1 collecte déclarée dans `tournees.operations`), les `benneIds` validées et une liste de `LigneReception`.
- Chaque ligne conserve séparément les **trois valeurs distinctes** : `quantiteEstimeeKg` (J05), `quantiteDeclareeTerrainKg` (J07) et `poidsMesurePressoirKg` (J08).
- **Transitions `Recolte` (`RecolteService`)** :
  - `PLANIFIEE`/`EN_COURS` → **`LIVREE`** lors de la confirmation de réception au pressoir (`POST /api/pressoir/receptions`).
  - `LIVREE` → **`PESEE`** lors de l'enregistrement de la pesée (`POST /api/pressoir/receptions/{id}/pesees`).
  - **Tournée interrompue avec collecte partielle** : seules les récoltes ayant une quantité déclarée dans `tournees.operations` sont réceptionnées (`LIVREE` puis `PESEE`) ; les récoltes non collectées passent à **`INTERROMPUE`**.

### B. Parcours Pressoir (`/api/pressoir/**`)
- **Sécurité** : JWT + `@PreAuthorize("hasAnyRole('RESPONSABLE_PRESSOIR', 'ADMINISTRATEUR')")` sur toutes les écritures et consultations de registre pressoir (`403 ACCESS_DENIED` pour `CHEF_EQUIPE`, `AGRICULTEUR`, etc.).
- **Capacité atomique** : réservation/ajustement atomique sur `pressoirs.capaciteUtiliseeKg` via `MongoTemplate.findAndModify` avec `$expr` (`capaciteUtiliseeKg + charge <= capaciteTotaleKg`), garantissant qu'aucune course concurrente entre deux réceptions simultanées ne dépasse la capacité.
- **Anti-doublon & Idempotence** : index uniques `receptions.tourneeId` et `pesees.(receptionId, recolteId)` + gestion `Idempotency-Key` (`200 OK` + `X-Idempotent-Replay: true`).
- **Validation & Règles d'écart** (paramétrées dans `application.yml` ; documentées comme hypothèses en l'absence du PDF maître) :
  - Unité `KG` obligatoire, `poidsNetKg > 0`, fini, `≤ 500 000 kg`, `≤ 3` décimales.
  - Écart terrain : `≤ 5 %` (`CONFORME`), `5 %..10 %` (`ECART_MODERE`), `> 10 %` (`motifEcart` obligatoire → `400`), `> 50 %` (`ECART_CRITIQUE` → exige `confirmationEcart = true`, sinon `409`).
- **Corrections tracées & Qualité** : aucune suppression physique ; `POST /api/pressoir/pesees/{id}/corriger` préserve `poidsInitialKg` et ajoute une `CorrectionPesee` (`valeurInitialeKg`, `nouvelleValeurKg`, `motif`, auteur, heure UTC) sous `@Version`. `PUT /api/pressoir/pesees/{id}/qualite` trace l'évaluation qualité (`EXTRA_VIERGE`, `VIERGE`, `COURANTE`, `LAMPANTE`).
- **Bonus implémenté** : `GET /api/pressoir/orientation?tourneeId=...` recommande le meilleur pressoir ouvert (capacité suffisante + distance Haversine depuis les vergers collectés).

### C. Indicateurs MongoDB (`/api/dashboard/indicateurs`) & Alerte `@Scheduled`
- Agrégations MongoDB réelles (`$match`, `$unwind`, `$group`, `$dateToString` en `Africa/Tunis`) sur `recoltes`, `tournees`, `receptions`, `pesees`, `pressoirs` et `alertes`.
- Gère explicitement les périodes vides (`0.0` sans erreur/NaN), les tournées `INTERROMPUE` partielles et les corrections de pesée (via `poidsNetKg` courant).
- **Alerte automatique de maturité (`MaturiteAlertService`)** : `@Scheduled` (cron 15 min, fuseau `Africa/Tunis`, désactivé dans le profil `test`) comparant `parcelles.indiceMaturite >= varietes.seuilMaturite`.
  - **Absence de doublon garantie** : verrou distribué MongoDB (`scheduler_locks`) + index unique partiel `idx_alertes_parcelle_categorie_ouverte_unique` (`statut == "OUVERTE"`) + cooldown de 24 h après traitement (`TRAITEE`).

### D. Interface React connectée
- `PressoirPage` (`/pressoir`), `AlertsPage` (`/alertes`) et `Dashboard` (`/dashboard`) connectés en mode `VITE_API_ENABLED=true`, tout en conservant intact le mode démo hors API (`VITE_API_ENABLED=false`).

---

## 2. Vérifications exécutées après les dernières modifications

- **Maven (`cd backend && ./mvnw -B -ntp package`)** : **118/118 tests JUnit réussis** (0 échec, 0 erreur, 0 ignoré), incluant `PressoirControllerTest`, `DashboardAndAlerteControllerTest`, `PressoirIntegrationTest` (parcours complet, tournée interrompue partielle, écarts, anti-doublon, concurrence sur capacité) et `DashboardAndMaturiteIntegrationTest` (totaux calculés à la main, `Africa/Tunis`, période vide, concurrence scheduler).
- **Frontend (`cd frontend`)** : `npm run typecheck`, `npm run lint`, `npm run build` et `npm test` (**30/30 Vitest**) réussis ; `npm run test:e2e` (**16/16 Playwright locaux**) réussis.
- **Parcours réel live (`python3 scripts/verify-live.py`)** : **3/3 scénarios Playwright réels** réussis sur base MongoDB isolée (`oliveconnect_j05_qa_*`) avec le JAR packagé (`live.ts`, `terrain.live.ts`, `pressoir.live.ts`).

---

## 3. Compte de test & Points d'attention pour J09

- **Nouveau compte seedé (`DataSeeder`)** : `pressoir@oliveconnect.tn` (`RESPONSABLE_PRESSOIR`, mot de passe `SEED_DEFAULT_PASSWORD` = `Password123!` par défaut).
- **Correctif concurrence J05 inclus** : correction d'une course dans `RecolteService.createRecolte` lorsque plusieurs requêtes simultanées arrivent avec la même `Idempotency-Key`.
- **Dépendance PR #7** : la branche `feat/j08-pressoir-indicateurs` inclut le commit J07 `5e1acc8`. Fusionner PR #7 avant d'ouvrir/fusionner PR #8 vers `main` (ou rebaser `feat/j08-pressoir-indicateurs` sur `main` après fusion de #7).
