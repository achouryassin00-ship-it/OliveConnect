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

---

# Passation — Jour 9 vers Jour 10

Jour : J09 (prévu le dimanche 29/11)
Auteur : Mohamed Ben Slima
Branche : `feat/j09-tests-import-deploiement`
PR : À ouvrir sur GitHub vers `main` (non fusionnée)
État des tests :
- Avant ajouts J09 sur `main` : backend `118/118` (`mvnw -B clean verify`), frontend `build/typecheck/lint` OK + `30/30` Vitest.
- Tests unitaires parseur d'import (`ImportFileParserTest`) : `4/4` compilés et exécutés OK (`IMP-01`, `IMP-02`, `IMP-12`, `IMP-13`).
- Tests d'intégration J09 (`ImportationIntegrationTest`, `P0SecurityAndAccountTest`, `P0BusinessRulesTest`, `P0PressoirAndDashboardTest`) : compilés avec succès ; **exécution bloquée** par saturation disque de `C:` (`0,04 Go` libres) empêchant le démarrage de MongoDB (`WiredTiger: No space left on device`) et de Docker Desktop.
Fichiers modifiés :
- Résilience & métier : `HealthController.java`, `GlobalExceptionHandler.java`, `VergerService.java`, `UserService.java`, `MongoIndexConfig.java`
- Module d'importation : `backend/src/main/java/com/oliveconnect/importation/**`, `database/import-samples/**`
- Configuration & logs : `application.yml`, `application-prod.yml`, `logback-spring.xml`, `.env.example`, `.gitignore`
- Tests J09 : `ImportFileParserTest.java`, `ImportationIntegrationTest.java`, `P0SecurityAndAccountTest.java`, `P0BusinessRulesTest.java`, `P0PressoirAndDashboardTest.java`
- Docker, Nginx & scripts : `backend/Dockerfile`, `frontend/Dockerfile`, `docker-compose.yml`, `deployment/nginx/oliveconnect.conf`, `deployment/scripts/{smoke-test,healthcheck,backup,restore,verify-restore}.sh`
- Documentation : `docs/DEPLOYMENT.md`, `docs/BACKUP.md`, `docs/IMPORT_FORMAT.md`, `docs/API_CONTRACT.md`, `README.md`, `HANDOFF.md`
API ajoutées :
- `POST /api/admin/imports` (ADMIN, multipart)
- `GET /api/admin/imports` (ADMIN, paginé)
- `GET /api/admin/imports/{id}` (ADMIN)
- `GET /api/health` mis à jour avec ping MongoDB réel (`503` si indisponible)
Collections et index modifiés :
- `import_jobs` (`idx_import_jobs_sha256_unique` partiel unique sur `EN_COURS, SUCCES, PARTIEL`, `idx_import_jobs_debut`)
- `releves_maturite` (`idx_releves_maturite_unique` sur `(parcelleId, horodatage, source)`)
- `meteo` (`idx_meteo_zone_horodatage_unique` sur `(zone, horodatage)`)
- `scheduler_locks` réutilisé pour le verrou distribué `import-job`
Parcours utilisateur validés :
- Vérification `/api/health` sur JAR local + suite `main` (`118/118` backend, `30/30` Vitest) avant ajout Docker/tests P0.
- Parcours complet Docker Compose (`smoke-test.sh`, import/réimport live, `backup.sh` + `verify-restore.sh`) **non exécuté** faute d'espace disque sur `C:`.
Blocages :
- Disque `C:` saturé (`0,04 Go` libres) : bloque Docker Desktop, `mongod.exe` et le fichier de pagination JVM.
- `gh` CLI non installée : PR/issue à créer sur l'interface web GitHub.
Risques :
- Les nouvelles suites d'intégration J09 (`ImportationIntegrationTest`, `P0SecurityAndAccountTest`, `P0BusinessRulesTest`, `P0PressoirAndDashboardTest`) compilent mais n'ont pas encore été exécutées contre une instance MongoDB active.
- La pile `docker-compose.yml` et les scripts `backup.sh`/`verify-restore.sh`/`smoke-test.sh` n'ont pas encore été exécutés en réel.
Instructions de reprise :
- **Limites de production** : MongoDB standalone (pas de replica set / `--oplog`), HTTP port 80 sans TLS activé (Certbot documenté dans `docs/DEPLOYMENT.md`), pas de notification e-mail/SMS en cas d'échecs répétés d'import (logs `ERROR` uniquement).
- **Secrets à définir** dans `.env` (jamais commité, voir `.env.example`) : `MONGO_INITDB_ROOT_USERNAME`, `MONGO_INITDB_ROOT_PASSWORD`, `JWT_SECRET`, `SEED_DEFAULT_PASSWORD`.
- **Déploiement** : suivre [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md).
- **Démonstration locale fiable pour J10 (Yassine Achour)** dès que `>= 5 Go` sont libérés sur `C:` :
  1. `docker compose up -d --build` (ou en local sans Docker : `mongod` + `cd backend && .\mvnw.cmd spring-boot:run` + `cd frontend && npm run dev`).
  2. `bash deployment/scripts/smoke-test.sh`
  3. `cd backend && .\mvnw.cmd -B clean verify`
  4. `bash deployment/scripts/backup.sh && bash deployment/scripts/verify-restore.sh`
Prochaine issue :
- J10 (Yassine Achour) : libérer l'espace disque, exécuter `mvn verify` + `docker compose up -d --build` + `smoke-test.sh` + `verify-restore.sh`, puis test bout en bout, captures, rapport et démonstration finale.
