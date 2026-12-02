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

Exécuté le **02/12/2026 à 22:02 UTC** sur la pile Docker Compose (`oliveconnect-mongodb` seedée + import de test) :
- Sauvegarde créée : `./backups/oliveconnect_20261202_2202.archive.gz` (`6405 octets`)
- Restauration dans `oliveconnect_restore_check` : `60 document(s) restored successfully. 0 document(s) failed to restore.`
- Base temporaire supprimée : `{ ok: 1, dropped: 'oliveconnect_restore_check' }`

| Collection | Source | Restaurée | Statut |
|---|---|---|---|
| `alertes` | 2 | 2 | OK |
| `import_jobs` | 2 | 2 | OK |
| `meteo` | 0 | 0 | OK |
| `parcelles` | 7 | 7 | OK |
| `pesees` | 0 | 0 | OK |
| `pressoirs` | 3 | 3 | OK |
| `receptions` | 0 | 0 | OK |
| `recoltes` | 3 | 3 | OK |
| `releves_maturite` | 0 | 0 | OK |
| `ressources` | 20 | 20 | OK |
| `scheduler_locks` | 2 | 2 | OK |
| `tournees` | 2 | 2 | OK |
| `users` | 8 | 8 | OK |
| `varietes` | 6 | 6 | OK |
| `vergers` | 5 | 5 | OK |
