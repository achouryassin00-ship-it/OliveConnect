#!/usr/bin/env bash
# Cree de facon idempotente le compte ADMINISTRATEUR initial d'OliveConnect
# via l'API locale (127.0.0.1:8181) puis lui attribue le role ADMINISTRATEUR dans MongoDB.
# Le mot de passe aleatoire est enregistre UNIQUEMENT sur le VPS dans .env.admin.private (mode 600)
# et n'est jamais affiche dans la sortie standard ni les journaux.
set -euo pipefail
cd "$(dirname "$0")/../.."
umask 077

creds_file="$PWD/.env.admin.private"
admin_email="${ADMIN_BOOTSTRAP_EMAIL:-admin.coop@oliveconnect.tn}"
admin_name="${ADMIN_BOOTSTRAP_NAME:-Administrateur Cooperative}"

if [[ -s "$creds_file" ]]; then
    echo "Fichier $creds_file deja present (aucune modification)."
    exit 0
fi

existing=$(sudo docker compose exec -T -e EMAIL="$admin_email" mongodb sh -ec '
  mongosh --norc --quiet -u olive_app -p "$MONGO_APP_PASSWORD" --authenticationDatabase "$MONGO_INITDB_DATABASE" "$MONGO_INITDB_DATABASE" \
    --eval "db.users.countDocuments({email: process.env.EMAIL})"
' </dev/null | tr -d '\r\n ')

if [[ "$existing" != "0" ]]; then
    echo "Le compte $admin_email existe deja dans MongoDB." >&2
    exit 1
fi

admin_pass="$(openssl rand -base64 32 | tr -dc 'A-Za-z0-9' | head -c 24)!"
printf 'ADMIN_EMAIL=%s\nADMIN_PASSWORD=%s\n' "$admin_email" "$admin_pass" > "$creds_file"
chmod 600 "$creds_file"

python3 - "$creds_file" "$admin_name" <<'PY'
import json
import sys
from pathlib import Path
from urllib.request import Request, urlopen

kv = dict(line.split("=", 1) for line in Path(sys.argv[1]).read_text().splitlines() if "=" in line)
payload = json.dumps({
    "name": sys.argv[2],
    "email": kv["ADMIN_EMAIL"],
    "password": kv["ADMIN_PASSWORD"],
}).encode("utf-8")
req = Request(
    "http://127.0.0.1:8181/api/auth/register",
    data=payload,
    headers={"Content-Type": "application/json"},
    method="POST",
)
with urlopen(req, timeout=15) as resp:
    assert resp.status == 201, resp.status
PY

sudo docker compose exec -T -e EMAIL="$admin_email" mongodb sh -ec '
  mongosh --norc --quiet -u olive_app -p "$MONGO_APP_PASSWORD" --authenticationDatabase "$MONGO_INITDB_DATABASE" "$MONGO_INITDB_DATABASE" \
    --eval "const r = db.users.updateOne({email: process.env.EMAIL}, {\$set: {roles: [\"ADMINISTRATEUR\"]}}); if (r.matchedCount !== 1) quit(2);"
' </dev/null >/dev/null

echo "Compte ADMINISTRATEUR initial cree ($admin_email). Identifiants enregistres en mode 600 dans $creds_file."
