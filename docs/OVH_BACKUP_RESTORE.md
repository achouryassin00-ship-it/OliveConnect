# Guide MongoDB, Sauvegarde et Restauration — OliveConnect (VPS OVHcloud)

## 1. Architecture et sécurité MongoDB

- **Image & conteneur** : `mongo:7` (projet Compose `oliveovh`, limite mémoire `640m`, cache WiredTiger `0.25 Go`).
- **Réseau** : aucun port publié sur l'hôte (`27017` accessible uniquement sur le réseau interne Docker Compose).
- **Volume persistant** : `oliveovh_mongo_data` monté sur `/data/db`. **Ne jamais exécuter `docker compose down -v` ni `docker volume rm`.**
- **Comptes séparés** :
  - `olive_admin` (base `admin`) : réservé à l'initialisation et aux opérations d'administration/restauration.
  - `olive_app` (base `oliveconnect`) : compte applicatif non-root utilisé par Spring Boot et les sauvegardes, limité au rôle `readWrite` sur la seule base `oliveconnect` (`deployment/mongodb/init-app.js`).
- **Index** : `auto-index-creation` est désactivé (`false`) en production ; tous les index métier et géospatiaux (`2dsphere`) sont garantis au démarrage par `MongoIndexConfig.java`.

Commandes utiles d'inspection MongoDB (sans exposer les mots de passe dans l'historique shell) :

```bash
cd ~/oliveconnect

# Vérifier l'état de santé MongoDB
sudo docker compose exec -T mongodb mongosh --quiet --eval "db.adminCommand('ping')"

# Lister les collections et le nombre de documents avec le compte applicatif
sudo docker compose exec -T mongodb sh -ec '
  mongosh --quiet -u olive_app -p "$MONGO_APP_PASSWORD" \
    --authenticationDatabase "$MONGO_INITDB_DATABASE" "$MONGO_INITDB_DATABASE" \
    --eval "for (const c of db.getCollectionNames().sort()) print(c + \": \" + db.getCollection(c).countDocuments({}))"
'

# Vérifier les privilèges non-root de olive_app
sudo docker compose exec -T mongodb sh -ec '
  mongosh --quiet -u olive_app -p "$MONGO_APP_PASSWORD" \
    --authenticationDatabase "$MONGO_INITDB_DATABASE" "$MONGO_INITDB_DATABASE" \
    --eval "printjson(db.runCommand({connectionStatus: 1}).authInfo)"
'
```

---

## 2. Sauvegarde MongoDB (`backup.sh`) et rotation

Le script `deployment/scripts/backup.sh` :
- crée le dossier privé `~/oliveconnect/backups` (`chmod 700`) et les archives en `chmod 600` (`umask 077`) ;
- utilise un verrou exclusif `flock` (`backups/.lock`) pour empêcher deux sauvegardes simultanées ;
- vérifie qu'au moins **3 Gio** d'espace disque sont libres avant de lancer `mongodump` (protection du VPS partagé avec Pikpok) ;
- plafonne la taille d'une archive à **1 Gio** (`ulimit -f 2097152` blocs de 512 octets) ;
- écrit d'abord dans un fichier temporaire `.dump.XXXXXXXX`, vérifie qu'il est non vide et valide l'intégrité `gzip -t` avant de publier `oliveconnect_AAAAMMJJTHHMMSSZ.archive.gz` (un échec ne remplace jamais une bonne archive) ;
- applique une **rotation automatique de 7 jours** (`-mmin +10080 -delete`) uniquement après réussite d'une nouvelle sauvegarde.

Exécution manuelle et vérification immédiate dans un conteneur jetable isolé :

```bash
cd ~/oliveconnect
archive=$(sudo bash deployment/scripts/backup.sh)
echo "Archive créée : $archive"
sudo bash deployment/scripts/verify-restore.sh "$archive"
```

### Planification automatique quotidienne (cron)

Le fichier `deployment/ovh-backup.cron` programme la sauvegarde chaque nuit à **02h15 UTC** et envoie les journaux dans `systemd-journald` sous l'étiquette `oliveconnect-backup` :

```bash
cd ~/oliveconnect
sudo install -o root -g root -m 644 deployment/ovh-backup.cron /etc/cron.d/oliveconnect-backup
journalctl -t oliveconnect-backup -n 30 --no-pager
ls -lh ~/oliveconnect/backups/
```

---

## 3. Vérification et restauration sûres (base temporaire unique)

Aucun script ne fait de `--drop` sur la base active `oliveconnect`. Deux niveaux de restauration non destructifs sont fournis :

### A. Test de restauration isolé hors production (`verify-restore.sh`)

Lance un conteneur `mongo:7` éphémère **sans réseau (`--network none`)** et **sans volume de production**, restaure l'archive dans une base au nom unique `restore_check_AAAAMMJJTHHMMSSZ_xxxxxxxx`, compte les collections et documents, puis détruit automatiquement le conteneur éphémère à la sortie (`trap EXIT`) :

```bash
cd ~/oliveconnect
sudo bash deployment/scripts/verify-restore.sh backups/oliveconnect_AAAAMMJJTHHMMSSZ.archive.gz
```

### B. Restauration dans une base temporaire unique sur l'instance MongoDB (`restore.sh`)

Restaure une archive dans une **nouvelle base dédiée** nommée `restore_AAAAMMJJTHHMMSSZ_xxxxxxxx` à côté de `oliveconnect`, sans modifier ni écraser aucune donnée réelle :

```bash
cd ~/oliveconnect
sudo bash deployment/scripts/restore.sh backups/oliveconnect_AAAAMMJJTHHMMSSZ.archive.gz
```

Le script affiche le nom exact de la base créée (`restore_...`), permettant d'inspecter ou d'extraire des documents précis avant toute décision.

### C. Nettoyage sûr d'une base temporaire (`drop-restore-db.sh`)

Après inspection, supprimer **uniquement** la base temporaire `restore_...` grâce au script garde-fou (qui refuse tout nom ne respectant pas le motif exact `^restore_[0-9]{8}T[0-9]{6}Z_[0-9a-f]{8}$`, refuse la base active et exige de retaper le nom complet) :

```bash
cd ~/oliveconnect
sudo bash deployment/scripts/drop-restore-db.sh restore_AAAAMMJJTHHMMSSZ_xxxxxxxx
```

---

## 4. Copie chiffrée hors site (recommandé)

Chiffrer l'archive avec `age` à l'aide d'une clé publique dont la clé privée reste uniquement sur le PC d'administration :

```bash
umask 077
read -rp "Destinataire age public : " RECIPIENT
sudo age -r "$RECIPIENT" "$archive" > ~/oliveconnect-backup.age
sha256sum ~/oliveconnect-backup.age
```

Depuis PowerShell sur le PC :

```powershell
scp ubuntu@139.99.171.98:oliveconnect-backup.age .
Get-FileHash .\oliveconnect-backup.age -Algorithm SHA256
```
