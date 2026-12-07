#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
archive=${1:?donner le chemin de la sauvegarde}
test -s "$archive"
# The scratch daemon has no network, host port or production volume.
image=$(docker compose images -q mongodb | head -1)
test -n "$image"
id=$(docker run -d --network none --memory 480m "$image" mongod --wiredTigerCacheSizeGB 0.25)
trap 'docker rm -fv "$id" >/dev/null' EXIT
for attempt in {1..45}; do
  docker exec "$id" mongosh --quiet --eval 'db.adminCommand({ping:1}).ok' >/dev/null 2>&1 && break
  sleep 1
done
docker exec -i "$id" mongorestore --archive --gzip --stopOnError --nsFrom='oliveconnect.*' --nsTo='restore_check.*' < "$archive"
docker exec "$id" mongosh restore_check --quiet --eval 'const c=db.getCollectionNames(); if (!c.length) quit(1); print(c.length+" collections restaurées"); for (const n of c.sort()) print(n+" "+db.getCollection(n).countDocuments({})+" documents");'
