# OliveConnect

## Démonstration connectée J10

Sur ce poste préparé, depuis la racine du dépôt :

```powershell
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-25.0.1.8-hotspot'
python deployment/scripts/demo-local.py
```

Ouvrir [OliveConnect en local](http://127.0.0.1:5176/connexion). Le lanceur utilise le service MongoDB local, une base de démonstration dédiée et l’API sur le port 8086. Le [guide de test](docs/TESTING_GUIDE.md) décrit la première installation, les six comptes et le scénario complet. Consulter le [tableau d’audit et les résultats vérifiés](docs/FINAL_STATUS.md) pour préparer la soutenance.

Plateforme de gestion pour la coopérative oléicole de Sfax (Projet ING INFO 2ème année).

- **Jour 1 (Yassine Achour)** : Socle Frontend React 19, TypeScript, Vite.
- **Jour 2 (Ben Ayed)** : Socle Backend Spring Boot 3.3.5, Spring Security 6, Authentification JWT.
- **Jour 3 (Ben Slima)** : Modélisation MongoDB 7, Indexation explicite (2dsphere, uniques, composés), DataSeeder Sfax et API Vergers/Parcelles/Variétés (52 tests validés).
- **Jour 4 (Yassine Achour)** : Parcours demandes de collecte, connexion JWT et lecture des vergers connectées ; démonstration isolée `/demo/collectes`.
- **Jour 5 (Ben Ayed)** : Sécurisation inscription/vergers, API complète des demandes de collecte (`/api/recoltes` avec pagination, recherche/filtres, idempotence, anti-doublon atomique, historique persisté, annulation, `RecolteVergerUsageChecker`) et intégration complète React → Spring Boot → MongoDB (77 tests backend, 30 tests unitaires frontend, 15 E2E + 1 parcours réel live).
- **Jour 6 (Ben Slima)** : Modélisation et API Ressources (`/api/ressources`) & Tournées (`/api/tournees`), détection des chevauchements et contrôle de capacité, indexation MongoDB explicite (`IXSCAN`), suppression logique protégée, seeder Sfax enrichi (99 tests backend).
- **Jour 7 (Yassine Achour)** : Suivi mobile terrain (`/api/tournees/terrain`, `/tournees`), transitions `EN_COURS` / `INTERROMPUE` / `TERMINEE` et déclarations de quantités dans `tournees.operations` (102 tests backend).
- **Jour 8 (Ben Ayed)** : Parcours Pressoir (`/api/pressoir/**` : réception atomique avec réservation de capacité, pesée, correction tracée, qualité, orientation intelligente, passage à `LIVREE` puis `PESEE`), indicateurs Dashboard par agrégations MongoDB (`/api/dashboard/indicateurs` en `Africa/Tunis`), alerte automatique de maturité (`@Scheduled` + verrou distribué + index partiel unique), intégration UI React connectée (118 tests backend, 30 tests unitaires frontend, 16 E2E + 3 parcours réels live).
- **Jour 9 (Mohamed Ben Slima)** : Imports JSON/CSV idempotents (`com.oliveconnect.importation`, `import_jobs`, SHA-256, verrou distribué, `@Scheduled` + `/api/admin/imports`), résilience (`/api/health` avec ping MongoDB, `503` sur panne DB, `VER-12`, `CPT-07` en `409`), tests P0, Logback avec rotation, Docker Compose + Nginx, scripts sauvegarde/restauration/supervision.

---

## 1. Prérequis & Environnement

- **Java JDK** : Version >= 21 (testé avec OpenJDK 25.0.2).
- **Node.js** : Version >= 22.12 et npm (testé avec Node 26.9.0 / 24.x).
- **MongoDB** : Version 7.x locale sur le port 27017 (ou via Docker).

### Démarrage de MongoDB

**Option A — Service local installé sur la machine** :
Vérifiez que le service MongoDB écoute sur `127.0.0.1:27017`.

**Option B — Via Docker Compose** :
```bash
docker compose up -d
```
Compose démarre MongoDB, Spring Boot et Nginx. MongoDB reste sur le réseau interne Docker. Préparer les variables requises selon [le guide de déploiement](docs/DEPLOYMENT.md).

---

## 2. Lancer le Backend (Spring Boot)

Depuis la racine du projet :

```bash
cd backend
./mvnw spring-boot:run
```
*(Sous Windows PowerShell : `.\mvnw.cmd spring-boot:run`)*

L'API est accessible sur `http://localhost:8080` (paramétrable via `SERVER_PORT`).

### Profils et Seeder automatique
Le profil par défaut est `dev`. Au démarrage en profil `dev` (avec `oliveconnect.seed.enabled=true`) :
- Les index MongoDB sont créés ou vérifiés de manière explicite et idempotente (`MongoIndexConfig`), y compris les index uniques partiels de la collection `recoltes`.
- Le seeder Sfax (`DataSeeder`) peuple automatiquement les 4 variétés tunisiennes (`Chemlali`, `Chétoui`, `Zalmati`, `Oueslati`), 8 utilisateurs de démonstration (admin, collecte, logistique, chef d'équipe, responsable pressoir `pressoir@oliveconnect.tn`, 3 agriculteurs), 5 vergers avec leurs parcelles (dont relevés de maturité), 3 demandes de collecte initiales (`REC-SFX-001`..`003`), 20 ressources (10 ouvriers, 4 tracteurs, 6 bennes), 2 tournées (`T-001`, `T-002`), 3 pressoirs Sfax (`PRS-SFX-01`..`03`) et les alertes de maturité initiales.
- Le mot de passe par défaut des comptes seedés est configuré via `SEED_DEFAULT_PASSWORD` (par défaut `Password123!` en local).

---

## 3. Lancer le Frontend (React / Vite)

Depuis la racine du projet :

```bash
cd frontend
npm ci
npm run dev
```

L'interface est accessible sur [http://127.0.0.1:5173](http://127.0.0.1:5173).

### Mode connecté des parcours agriculteur et terrain

Sans configuration, `/collectes` utilise la démonstration en mémoire. Pour la connexion réelle à Spring Boot + MongoDB, créer un `.env` à la **racine** contenant uniquement :

```dotenv
VITE_API_ENABLED=true
VITE_API_BASE_URL=/api
API_PROXY_TARGET=http://127.0.0.1:8080
```

Ouvrir `/connexion`, utiliser un compte agriculteur (ex. `ali.benmbarek@sfax.tn`), puis naviguer sur `/collectes` :
- **Liste paginée & filtrée** : chargement réel depuis `GET /api/recoltes` avec recherche, filtre statut et type (normale/urgente).
- **Création réelle** : `POST /api/recoltes` avec en-tête `Idempotency-Key` et blocage des doubles clics ; conservation de la saisie après erreur ou reconnexion 401.
- **Détail, historique & annulation** : consultation `GET /api/recoltes/{id}` avec chronologie persistée et annulation confirmée (`POST /api/recoltes/{id}/annuler`) tant que la demande est `DEMANDEE` ou `VALIDEE`.
- **Démonstration isolée** : `/demo/collectes` conserve un jeu de données fictives séparé, même en mode connecté.

Le JWT reste en mémoire. Un rechargement nécessite une reconnexion.

Pour le parcours mobile J07, utiliser le compte `chef@oliveconnect.tn`. Pour le parcours pressoir J08, utiliser `pressoir@oliveconnect.tn` (la connexion ouvre `/pressoir`) pour réceptionner une tournée clôturée/interrompue, peser, corriger avec motif, saisir la qualité et consulter les indicateurs temps réel sur `/dashboard` et `/alertes`. Les écrans autonomes de ressources, carte, statistiques avancées et administration restent des aperçus.

---

## 4. Vérification et Tests

### Backend
```bash
cd backend
./mvnw test
```

Packaging de l'application :
```bash
cd backend
./mvnw -B -ntp package
```

### Frontend
Depuis le dossier `frontend/` :
```bash
npm run build
npm run typecheck
npm run lint
npm test
npm run test:e2e
```

La suite navigateur (`test:e2e`) lance Vite sur 5173 (démo) et 5174 (API avec réponses HTTP interceptées). Ses 16 tests couvrent la navigation, les formulaires, les réponses HTTP, le parcours terrain après une panne réseau et les écrans mobiles.

Pour le **parcours réel React → Spring Boot → MongoDB** dans une base QA isolée (`oliveconnect_j05_qa_*`) :
```bash
cd backend && ./mvnw -B -ntp package -DskipTests
cd ../frontend && JAVA_HOME=/chemin/vers/jdk21+ python3 scripts/verify-live.py
```

---

## 5. Visualisation dans MongoDB Compass

1. Ouvrir **MongoDB Compass** et se connecter à `mongodb://localhost:27017/oliveconnect`.
2. Vérifier les collections créées : `users`, `varietes`, `vergers`, `parcelles`, `recoltes`, `ressources`, `tournees`, `pressoirs`, `receptions`, `pesees`, `alertes`, `scheduler_locks`.
3. Dans l'onglet **Indexes** :
   - `vergers` : `idx_vergers_code_unique`, `idx_vergers_localisation_2dsphere`, `idx_vergers_owner_actif`.
   - `recoltes` : `idx_recoltes_reference_unique`, `idx_recoltes_owner_statut_date`, `idx_recoltes_verger_statut`, `idx_recoltes_verger_date_active_unique` (partiel unique), `idx_recoltes_owner_idempotency_unique` (partiel unique).
   - `ressources` : `idx_ressources_code_unique`, `idx_ressources_type_actif_statut`.
   - `tournees` : `idx_tournees_code_unique`, `idx_tournees_tracteur_debut_fin`, `idx_tournees_benne_debut_fin`, `idx_tournees_ouvrier_debut_fin`, `idx_tournees_statut_debut`, `idx_tournees_recolte`.

---

## 6. Documentation du Projet

- [Schéma et modèle MongoDB](docs/MONGODB_SCHEMA.md)
- [Contrat d'API validé](docs/API_CONTRACT.md)
- [Rapport de passation du Jour 8 au Jour 9](HANDOFF.md)
- [Passation Jour 7 vers Jour 8](docs/HANDOFF_J07.md)
- [Archives des passations précédentes](docs/HANDOFF.md)
- [Audit et frontières d’intégration Jour 4](docs/J04_INTEGRATION.md)
- [Fixtures JSON exportées](database/seed/)
- [Guide de déploiement Docker & Linux](docs/DEPLOYMENT.md)
- [Guide de sauvegarde et restauration](docs/BACKUP.md)
- [Format des imports JSON/CSV](docs/IMPORT_FORMAT.md)
- [Jeux d'essai d'import](database/import-samples/)
