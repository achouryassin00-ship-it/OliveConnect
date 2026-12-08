#!/usr/bin/env bash
# Restauration SURE : l'archive est restauree dans une NOUVELLE base au nom unique
# (restore_AAAAMMJJTHHMMSSZ_xxxxxxxx) sur le MongoDB de production.
# La base active n'est jamais modifiee ni supprimee (aucun --drop sur la base reelle).
# La bascule eventuelle vers la base restauree est une operation manuelle documentee
# dans docs/OVH_BACKUP_RESTORE.md.
set -euo pipefail
cd "$(dirname "$0")/../.."

archive=${1:?Usage: $0 <backups/oliveconnect_AAAAMMJJTHHMMSSZ.archive.gz>}
test -s "$archive" || { echo "[ERREUR] Archive introuvable ou vide : $archive" >&2; exit 1; }
gzip -t "$archive"

src_db=$(sed -n 's/^MONGO_INITDB_DATABASE=//p' .env | tail -1)
src_db=${src_db:-oliveconnect}
target_db="restore_$(date -u +%Y%m%dT%H%M%SZ)_$(openssl rand -hex 4)"
[[ "$target_db" != "$src_db" ]]

echo "Archive      : $archive"
echo "Base active  : $src_db (NON modifiee)"
echo "Base cible   : $target_db (nouvelle)"
read -r -p "Confirmer la restauration dans la nouvelle base ? (tapez OUI) : " confirm
[[ "$confirm" == "OUI" ]] || { echo "Restauration annulee."; exit 1; }

# Refuse si la base cible existe deja (ne devrait jamais arriver avec un nom aleatoire).
docker compose exec -T -e TARGET_DB="$target_db" mongodb sh -ec '
  mongosh --norc --quiet -u "$MONGO_INITDB_ROOT_USERNAME" -p "$MONGO_INITDB_ROOT_PASSWORD" --authenticationDatabase admin --eval "
    if (db.getMongo().getDBNames().includes(process.env.TARGET_DB)) { print(\"base cible deja existante\"); quit(2); }"
'

# Identifiants lus dans le conteneur, jamais passes en ligne de commande cote hote.
docker compose exec -T -e SRC_DB="$src_db" -e TARGET_DB="$target_db" mongodb sh -ec '
  umask 077
  cfg=$(mktemp)
  trap "rm -f $cfg" EXIT
  printf "password: \"%s\"\n" "$MONGO_INITDB_ROOT_PASSWORD" > "$cfg"
  mongorestore --config="$cfg" --username="$MONGO_INITDB_ROOT_USERNAME" --authenticationDatabase=admin \
    --archive --gzip --stopOnError \
    --nsInclude="${SRC_DB}.*" --nsFrom="${SRC_DB}.*" --nsTo="${TARGET_DB}.*"
' < "$archive"

echo "[OK] Archive restauree dans la base $target_db."
echo "Inspection : sudo docker compose exec mongodb mongosh -u olive_admin -p --authenticationDatabase admin $target_db"
echo "Suppression de CETTE base temporaire uniquement, apres verification :"
echo "  sudo bash deployment/scripts/drop-restore-db.sh $target_db"
