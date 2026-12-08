#!/usr/bin/env bash
# Attribue un ou plusieurs roles cooperatifs a un compte existant (inscrit via /inscription).
# Usage : sudo bash deployment/scripts/ovh-grant-role.sh email@domaine.tn ROLE1 [ROLE2 ...]
# Roles valides : AGRICULTEUR RESPONSABLE_COLLECTE CHEF_EQUIPE RESPONSABLE_LOGISTIQUE RESPONSABLE_PRESSOIR ADMINISTRATEUR
set -euo pipefail
cd "$(dirname "$0")/../.."

if [[ $# -lt 2 ]]; then
    echo "Usage: $0 <email> <ROLE1> [ROLE2 ...]" >&2
    exit 1
fi

email="$1"
shift

valid_roles=" AGRICULTEUR RESPONSABLE_COLLECTE CHEF_EQUIPE RESPONSABLE_LOGISTIQUE RESPONSABLE_PRESSOIR ADMINISTRATEUR "
roles_json="["
first=1
for role in "$@"; do
    [[ "$valid_roles" == *" $role "* ]] || { echo "[ERREUR] Role invalide : $role" >&2; exit 1; }
    if [[ "$first" -eq 1 ]]; then
        roles_json+="\"$role\""
        first=0
    else
        roles_json+=",\"$role\""
    fi
done
roles_json+="]"

sudo docker compose exec -T -e EMAIL="$email" -e ROLES_JSON="$roles_json" mongodb sh -ec '
  mongosh --norc --quiet -u olive_app -p "$MONGO_APP_PASSWORD" --authenticationDatabase "$MONGO_INITDB_DATABASE" "$MONGO_INITDB_DATABASE" \
    --eval "
      const roles = JSON.parse(process.env.ROLES_JSON);
      const res = db.users.updateOne({email: process.env.EMAIL}, {\$set: {roles}});
      if (res.matchedCount !== 1) { print(\"Utilisateur introuvable : \" + process.env.EMAIL); quit(2); }
      print(\"Roles mis a jour pour \" + process.env.EMAIL + \" : \" + roles.join(\", \"));
    "
' </dev/null
