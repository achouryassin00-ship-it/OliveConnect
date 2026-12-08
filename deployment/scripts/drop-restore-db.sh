#!/usr/bin/env bash
# Supprime UNIQUEMENT une base temporaire creee par restore.sh.
# Garde-fous : le nom doit suivre le motif restore_AAAAMMJJTHHMMSSZ_xxxxxxxx
# et ne peut jamais etre la base active ni une base systeme.
set -euo pipefail
cd "$(dirname "$0")/../.."
db=${1:?Usage: $0 restore_AAAAMMJJTHHMMSSZ_xxxxxxxx}
[[ "$db" =~ ^restore_[0-9]{8}T[0-9]{6}Z_[0-9a-f]{8}$ ]] || { echo "[REFUS] nom non conforme : $db" >&2; exit 1; }
active=$(sed -n 's/^MONGO_INITDB_DATABASE=//p' .env | tail -1)
[[ "$db" != "${active:-oliveconnect}" ]] || { echo "[REFUS] base active" >&2; exit 1; }
read -r -p "Supprimer definitivement la base temporaire $db ? (tapez $db) : " confirm
[[ "$confirm" == "$db" ]] || { echo "Annule."; exit 1; }
docker compose exec -T -e DB="$db" mongodb sh -ec '
  mongosh --norc --quiet -u "$MONGO_INITDB_ROOT_USERNAME" -p "$MONGO_INITDB_ROOT_PASSWORD" --authenticationDatabase admin --eval "
    const n = process.env.DB;
    if (!/^restore_[0-9]{8}T[0-9]{6}Z_[0-9a-f]{8}$/.test(n)) quit(3);
    if (!db.getMongo().getDBNames().includes(n)) { print(\"base absente\"); quit(4); }
    printjson(db.getSiblingDB(n).dropDatabase());"
'
