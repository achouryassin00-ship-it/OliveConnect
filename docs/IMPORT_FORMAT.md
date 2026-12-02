# Format des Imports JSON/CSV — OliveConnect (J09)

Ce document spécifie le format, les règles de conformité et le comportement d'idempotence des imports automatiques (`@Scheduled`) et manuels (`POST /api/admin/imports`, rôle `ADMINISTRATEUR`).

---

## 1. Convention de nommage et encodage

- **Nommage attendu** : `<type>_<AAAAMMJJ-HHmm>.csv` ou `<type>_<AAAAMMJJ-HHmm>.json`
- **Encodage** : UTF-8 (avec ou sans BOM) ou repli automatique ISO-8859-1 (`IMP-02`).
- **Séparateur CSV** : `,` (point décimal) ou `;` (virgule décimale acceptée, ex. `0,80`).
- **Horodatages** : **ISO 8601 UTC / offset uniquement** (`2026-12-02T08:30:00Z`), tout format ambigu est rejeté (`IMP-13`).
- **Export CSV** : `CsvSanitizer.neutralize` préfixe par `'` les cellules commençant par `=`, `+`, `-`, `@` (`IMP-12`).

---

## 2. Ordre de dépendance et clés naturelles (upsert)

1. `varietes` → clé naturelle : `code` (majuscules)
2. `vergers` → clé naturelle : `code` (majuscules) ; `proprietaireEmail` doit exister dans `users` (`IMP-05`)
3. `parcelles` → clé naturelle : `(vergerCode, nom)` ; `vergerCode` et `varieteCode` doivent exister (`IMP-05`)
4. `ressources` → clé naturelle : `code` (ex. `TR-04`, `BN-12`)
5. `pressoirs` → clé naturelle : `code`
6. `releves_maturite` → clé naturelle : `(vergerCode, parcelleNom, horodatage, source)`
7. `meteo` → clé naturelle : `(zone, horodatage)`
8. `capacite_pressoirs` → clé naturelle : `(pressoirCode, horodatage)`

---

## 3. Spécification des champs par type

| Type | Champs obligatoires | Champs optionnels | Contrôles clés |
|---|---|---|---|
| `varietes` | `code`, `nom`, `seuilMaturite`, `rendementMoyenTHa` | `actif` | `seuilMaturite` ∈ `[0.0, 1.0]`, `rendementMoyenTHa > 0` |
| `vergers` | `code`, `nom`, `proprietaireEmail`, `longitude`, `latitude`, `surfaceHa` | `commune`, `precisionGpsMetres`, `sourcePosition`, `nombreArbres`, `anneePlantation`, `actif` | Bounding box Sfax, `surfaceHa` ∈ `(0, 1000]`, `VER-12` si récolte active |
| `parcelles` | `vergerCode`, `nom`, `varieteCode`, `surfaceHa` | `actif` | Somme parcelles ≤ surface verger (`VER-07`), variété active (`VER-15`) |
| `ressources` | `code`, `type`, `libelle` | `statut`, `capaciteKg`, `actif` | `capaciteKg > 0` si `BENNE`, `TOU-10` si tournée active |
| `pressoirs` | `code`, `nom`, `longitude`, `latitude`, `capaciteTotaleKg` | `commune`, `statut`, `actif` | `capaciteTotaleKg >= capaciteUtiliseeKg` (`IMP-11`) |
| `releves_maturite` | `vergerCode`, `parcelleNom`, `horodatage`, `indiceMaturite`, `source` | — | `indiceMaturite` ∈ `[0.0, 1.0]` (`IMP-04`), garde d'horodatage atomique (`IMP-07`) |
| `meteo` | `zone`, `horodatage` | `temperatureC`, `humiditePct`, `pluieMm`, `ventKmh` | Plausibilité (`[-20,60]` °C, `[0,100]` %, `[0,500]` mm, `[0,250]` km/h) ; vide = `null` (`IMP-14`) |
| `capacite_pressoirs` | `pressoirCode`, `horodatage`, `capaciteTotaleKg` | `statut` | `capaciteTotaleKg >= capaciteUtiliseeKg` (`IMP-11`), garde d'horodatage (`IMP-07`) |

---

## 4. Politique d'erreur et idempotence

- **Erreur structurelle (`IMP-01`)** : fichier vide, JSON mal formé/tronqué, CSV sans en-tête valide → rejet complet (`statut = ECHEC`), aucune donnée écrite.
- **Erreur de ligne (`IMP-03`)** : ligne rejetée et ajoutée au rapport `import_jobs.erreurs` (borné à 200 entrées + compteur `totalErreurs`), lignes valides importées (`statut = PARTIEL`).
- **Idempotence (`IMP-06`)** : empreinte `SHA-256` calculée sur le fichier ; index unique partiel `idx_import_jobs_sha256_unique` sur `import_jobs`. Un réimport retourne `DOUBLON_IGNORE` sans modifier les données.
- **Concurrence (`IMP-08`)** : verrou distribué MongoDB (`scheduler_locks`, `_id = "import-job"`). Un appel manuel simultané reçoit HTTP `409`.
- **Jeux d'essai** : disponibles dans [database/import-samples/](../database/import-samples/).
