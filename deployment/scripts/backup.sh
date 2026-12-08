#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
umask 077
dir=${BACKUP_DIR:-"$PWD/backups"}
install -d -m 700 "$dir"
exec 9>"$dir/.lock"
flock -n 9 || exit 1
# Keep space for both MongoDB and the other applications on this filesystem.
available=$(df -Pk "$dir" | awk 'END {print $4}')
(( available >= 3145728 )) || { echo "Moins de 3 Gio disponibles" >&2; exit 1; }
tmp=$(mktemp "$dir/.dump.XXXXXXXX")
trap 'rm -f "$tmp"' EXIT
# Limit a single archive to 1 GiB. A failed dump never replaces a good archive.
(ulimit -f 2097152
 docker compose exec -T mongodb sh -ec '
   umask 077
   cfg=$(mktemp)
   trap "rm -f $cfg" EXIT
   printf "password: \"%s\"\n" "$MONGO_APP_PASSWORD" > "$cfg"
   mongodump --config="$cfg" --username=olive_app --authenticationDatabase="$MONGO_INITDB_DATABASE" --db="$MONGO_INITDB_DATABASE" --archive --gzip
 ' > "$tmp")
test -s "$tmp"
gzip -t "$tmp"
archive="$dir/oliveconnect_$(date -u +%Y%m%dT%H%M%SZ).archive.gz"
ln "$tmp" "$archive"
find "$dir" -maxdepth 1 -type f -name 'oliveconnect_*.archive.gz' -mmin +10080 -delete
echo "$archive"
