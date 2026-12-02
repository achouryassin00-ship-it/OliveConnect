#!/usr/bin/env bash
set -euo pipefail

if [[ -f ".env" ]]; then
  set -f
  set -a
  source .env
  set +a
  set +f
fi

MONGO_USER="${MONGO_INITDB_ROOT_USERNAME:-olive_admin}"
MONGO_PASS="${MONGO_INITDB_ROOT_PASSWORD:?MONGO_INITDB_ROOT_PASSWORD doit etre defini}"
MONGO_DB="${MONGO_INITDB_DATABASE:-oliveconnect}"
TEMP_DB="${MONGO_DB}_restore_check"
BACKUP_DIR="${BACKUP_DIR:-./backups}"

LATEST_ARCHIVE="${1:-$(ls -1t "$BACKUP_DIR"/oliveconnect_*.archive.gz 2>/dev/null | head -n1 || true)}"
if [[ -z "$LATEST_ARCHIVE" || ! -f "$LATEST_ARCHIVE" ]]; then
  echo "[ERREUR] Aucune archive trouvée dans $BACKUP_DIR" >&2
  exit 1
fi

echo "=== Vérification de restauration (DEP-05) ==="
echo "Archive : $LATEST_ARCHIVE"
echo "Base source : $MONGO_DB | Base temporaire : $TEMP_DB"

docker compose exec -T mongodb mongorestore \
  --username "$MONGO_USER" \
  --password "$MONGO_PASS" \
  --authenticationDatabase admin \
  --nsFrom "${MONGO_DB}.*" \
  --nsTo "${TEMP_DB}.*" \
  --drop \
  --archive \
  --gzip < "$LATEST_ARCHIVE"

COMPARE_JS="
const src = db.getSiblingDB('${MONGO_DB}');
const dst = db.getSiblingDB('${TEMP_DB}');
const cols = src.getCollectionNames().sort();
let failures = 0;
print('Collection | Source | Restaurée | Statut');
print('---|---|---|---');
for (const c of cols) {
  const s = src.getCollection(c).countDocuments({});
  const d = dst.getCollection(c).countDocuments({});
  const ok = (s === d);
  if (!ok) failures++;
  print(c + ' | ' + s + ' | ' + d + ' | ' + (ok ? 'OK' : 'KO'));
}
dst.dropDatabase();
if (failures > 0) quit(2);
"

docker compose exec -T mongodb mongosh --quiet \
  -u "$MONGO_USER" -p "$MONGO_PASS" --authenticationDatabase admin \
  --eval "$COMPARE_JS"

echo "[OK] Vérification terminée et base temporaire '$TEMP_DB' supprimée."
