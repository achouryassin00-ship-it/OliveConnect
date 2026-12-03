# Livraison J10 — Yassine Achour

Branche locale `feat/j10-final-integration` issue de `aad30cf` après intégration des neuf PR. Les sections J08 et J09 ci-dessous conservent la passation historique.

La démo personnelle démarre avec `python deployment/scripts/demo-local.py` après préparation du jar, du JDK et des dépendances frontend. Connexion sur http://127.0.0.1:5176/connexion. Les six rôles ont été authentifiés. J10 relie l’inscription, les vergers, l’approbation et la planification aux API. Le parcours complet dans Edge relit les données écrites en MongoDB. Le proxy Nginx suit également les changements d’adresse du backend après redémarrage.

147 tests Maven, 30 tests Vitest, 16 scénarios navigateur et 3 parcours réels réussis. Trois services Docker sains, 11 contrôles smoke réussis et 60 documents restaurés. Les écrans Carte, Administration, Ressources et Statistiques avancées présentent encore des maquettes. Les affectations et la vue générale sont connectées.

[Guide et comptes](docs/TESTING_GUIDE.md) · [Audit final et limites](docs/FINAL_STATUS.md) · [Résumé de PR](docs/PR_J10.md)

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
- Backend (`.\mvnw.cmd -B clean verify -DforkCount=0`) : **147/147 tests réussis** (0 échec, 0 erreur, 0 ignoré) — incluant les 118 tests existants et les 29 tests J09 (`ImportFileParserTest`, `ImportationIntegrationTest`, `P0SecurityAndAccountTest`, `P0BusinessRulesTest`, `P0PressoirAndDashboardTest`).
- Frontend (`npm run build && npm run typecheck && npm run lint && npm test`) : OK (**30/30** Vitest).
- Docker Compose (`docker compose up -d --build` + `docker compose ps`) : 3 services `healthy` (`oliveconnect-mongodb`, `oliveconnect-backend`, `oliveconnect-nginx`).
- Smoke test (`deployment/scripts/smoke-test.sh`) : **11 OK / 0 KO** (`GET /`, `GET /collectes` SPA, `GET /api/health` UP + MongoDB UP, 401 sans jeton, login, 403 admin avec rôle agriculteur, vergers/recoltes/dashboard 200).
- Import/réimport idempotent (`POST /api/admin/imports`) : `varietes` `4 → 6` au premier import (`SUCCES`), puis `DOUBLON_IGNORE` au réimport (`varietes` inchangé à `6`).
- Sauvegarde & restauration (`backup.sh` + `verify-restore.sh`) : archive `6405 octets`, **60/60 documents** restaurés et vérifiés collection par collection (15/15 `OK`), base temporaire supprimée.
- Disponibilité (`healthcheck.sh`) : `UP (HTTP 200) | 100.00% (1/1)`.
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
- Pile complète Docker Compose + Nginx port 80 : `smoke-test.sh` (`11/11 OK`), import/réimport idempotent admin (`SUCCES` → `DOUBLON_IGNORE`), `backup.sh` + `verify-restore.sh` (`15/15` collections `OK`).
Blocages :
- `gh` CLI non installée : PR/issue à créer sur l'interface web GitHub.
Risques :
- Aucun blocage technique restant en local ; en production, penser à définir des secrets forts dans `.env` et `SEED_ENABLED=false`.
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
