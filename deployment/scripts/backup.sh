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
BACKUP_DIR="${BACKUP_DIR:-./backups}"
RETENTION_DAYS="${BACKUP_RETENTION_DAYS:-7}"

mkdir -p "$BACKUP_DIR"
TS=$(date -u +"%Y%m%d_%H%M")
ARCHIVE_PATH="$BACKUP_DIR/oliveconnect_${TS}.archive.gz"

echo "Démarrage sauvegarde MongoDB ($MONGO_DB) -> $ARCHIVE_PATH"
if ! docker compose exec -T mongodb mongodump \
  --username "$MONGO_USER" \
  --password "$MONGO_PASS" \
  --authenticationDatabase admin \
  --db "$MONGO_DB" \
  --archive \
  --gzip > "$ARCHIVE_PATH"; then
  rm -f "$ARCHIVE_PATH"
  echo "[ERREUR] Échec de mongodump" >&2
  exit 1
fi

if [[ ! -s "$ARCHIVE_PATH" ]]; then
  rm -f "$ARCHIVE_PATH"
  echo "[ERREUR] Archive vide" >&2
  exit 1
fi

SIZE=$(wc -c < "$ARCHIVE_PATH" | tr -d ' ')
echo "[OK] Sauvegarde créée : $ARCHIVE_PATH ($SIZE octets)"

# Purge des sauvegardes plus anciennes que RETENTION_DAYS
find "$BACKUP_DIR" -name "oliveconnect_*.archive.gz" -type f -mtime +"$RETENTION_DAYS" -delete || true
