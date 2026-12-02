# Sauvegarde et Restauration MongoDB — OliveConnect (J09)

## 1. Scripts disponibles

- **`deployment/scripts/backup.sh`** : exécute `mongodump --archive --gzip` dans le conteneur `mongodb` (`docker compose exec -T mongodb`), lit les identifiants depuis `.env` / variables d'environnement (jamais en dur), produit `backups/oliveconnect_AAAAMMJJ_HHMM.archive.gz`, purge les archives de plus de `BACKUP_RETENTION_DAYS` (défaut `7` jours) et sort avec un code non nul en cas d'échec.
- **`deployment/scripts/restore.sh`** : restaure une archive choisie dans la base cible avec confirmation interactive explicite (`OUI`) avant `--drop`.
- **`deployment/scripts/verify-restore.sh`** (`DEP-05`) :
  1. Restaure la dernière archive dans une base temporaire `oliveconnect_restore_check` (`--nsFrom` / `--nsTo`).
  2. Compare `countDocuments({})` collection par collection avec la base source `oliveconnect`.
  3. Affiche un tableau `OK / KO` et supprime la base temporaire (jamais la base principale).

---

## 2. Planification périodique (`DEP-06`)

### Linux (`cron` quotidien à 02h00 UTC — hors période de pointe)
```cron
0 2 * * * cd /opt/oliveconnect && bash deployment/scripts/backup.sh >> /var/log/oliveconnect-backup.log 2>&1
```

### Windows (Planificateur de tâches)
- Programme : `C:\Program Files\Git\bin\bash.exe`
- Arguments : `-lc "cd '/c/chemin/vers/OliveConnect' && bash deployment/scripts/backup.sh"`
- Déclencheur : Quotidien à `02:00`.

> **Note `DEP-06`** : `--oplog` n'est utilisé qu'avec un replica set. Sur un nœud standalone, la sauvegarde s'effectue hors période de pointe.

---

## 3. Résultat d'exécution et de vérification (`verify-restore.sh`)

> **Statut d'exécution J09** : **Non exécuté en direct** lors de la session du 02/12/2026 en raison d'une saturation disque sur le poste local (`C:` à **0,04 Go** libres), empêchant le démarrage de la pile Docker Compose (`docker compose up -d --build`) et de `mongodump`/`mongorestore`.

### Commande à exécuter dès que l'espace disque est libéré (`>= 5 Go` libres)
```bash
cp .env.example .env
# Renseigner MONGO_INITDB_ROOT_PASSWORD et JWT_SECRET dans .env
docker compose up -d --build
bash deployment/scripts/smoke-test.sh
bash deployment/scripts/backup.sh
bash deployment/scripts/verify-restore.sh
```

Tableau attendu produit par `verify-restore.sh` (à coller ici après exécution) :

| Collection | Source | Restaurée | Statut |
|---|---|---|---|
| `users` | — | — | À vérifier après libération disque |
| `varietes` | — | — | À vérifier après libération disque |
| `vergers` | — | — | À vérifier après libération disque |
| `parcelles` | — | — | À vérifier après libération disque |
| `recoltes` | — | — | À vérifier après libération disque |
| `ressources` | — | — | À vérifier après libération disque |
| `tournees` | — | — | À vérifier après libération disque |
| `pressoirs` | — | — | À vérifier après libération disque |
| `receptions` | — | — | À vérifier après libération disque |
| `pesees` | — | — | À vérifier après libération disque |
| `alertes` | — | — | À vérifier après libération disque |
| `import_jobs` | — | — | À vérifier après libération disque |
