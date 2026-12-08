#!/usr/bin/env bash
# Verifie une archive dans un MongoDB JETABLE (sans reseau, sans volume de production).
# La base de test porte un nom unique ; le conteneur et ses volumes anonymes sont supprimes a la fin.
set -euo pipefail
cd "$(dirname "$0")/../.."
archive=${1:?donner le chemin de la sauvegarde}
test -s "$archive"
gzip -t "$archive"
src_db=$(sed -n 's/^MONGO_INITDB_DATABASE=//p' .env 2>/dev/null | tail -1)
src_db=${src_db:-oliveconnect}
check_db="restore_check_$(date -u +%Y%m%dT%H%M%SZ)_$(openssl rand -hex 4)"
image=$(docker compose images -q mongodb | head -1)
test -n "$image"
name="olive-verify-$(openssl rand -hex 4)"
id=$(docker run -d --name "$name" --network none --memory 480m "$image" mongod --wiredTigerCacheSizeGB 0.25)
trap 'docker rm -fv "$id" >/dev/null' EXIT
for attempt in {1..45}; do
  docker exec "$id" bash -c '</dev/tcp/127.0.0.1/27017' >/dev/null 2>&1 && break
  sleep 1
done
docker exec -i "$id" mongorestore --archive --gzip --stopOnError \
  --nsInclude="${src_db}.*" --nsFrom="${src_db}.*" --nsTo="${check_db}.*" < "$archive"
docker exec "$id" mongosh --norc "$check_db" --quiet --eval 'const c=db.getCollectionNames(); if (!c.length) quit(1); print(c.length+" collections restaurees dans "+db.getName()); for (const n of c.sort()) print(n+" "+db.getCollection(n).countDocuments({})+" documents");'
