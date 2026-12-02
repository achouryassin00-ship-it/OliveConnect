#!/usr/bin/env bash
set -euo pipefail

if [[ $# -lt 1 ]]; then
  echo "Usage: $0 <chemin/vers/oliveconnect_AAAAMMJJ_HHMM.archive.gz>" >&2
  exit 1
fi

ARCHIVE_PATH="$1"
if [[ ! -f "$ARCHIVE_PATH" ]]; then
  echo "[ERREUR] Archive introuvable : $ARCHIVE_PATH" >&2
  exit 1
fi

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

echo "ATTENTION : cette opération va restaurer $ARCHIVE_PATH dans la base '$MONGO_DB' avec --drop."
read -r -p "Confirmer la restauration ? (tapez OUI) : " CONFIRM
if [[ "$CONFIRM" != "OUI" ]]; then
  echo "Restauration annulée."
  exit 1
fi

docker compose exec -T mongodb mongorestore \
  --username "$MONGO_USER" \
  --password "$MONGO_PASS" \
  --authenticationDatabase admin \
  --nsInclude "${MONGO_DB}.*" \
  --drop \
  --archive \
  --gzip < "$ARCHIVE_PATH"

echo "[OK] Restauration terminée depuis $ARCHIVE_PATH"
