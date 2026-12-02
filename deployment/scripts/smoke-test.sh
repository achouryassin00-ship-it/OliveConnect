#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost}"
TEST_EMAIL="${SMOKE_EMAIL:-ali.benmbarek@sfax.tn}"
TEST_PASSWORD="${SMOKE_PASSWORD:-${SEED_DEFAULT_PASSWORD:-Password123!}}"

PASS=0
FAIL=0

check_status() {
  local label="$1"
  local expected="$2"
  local actual="$3"
  if [[ "$actual" == "$expected" ]]; then
    echo "[OK] $label (HTTP $actual)"
    PASS=$((PASS + 1))
  else
    echo "[KO] $label (attendu HTTP $expected, reçu HTTP $actual)"
    FAIL=$((FAIL + 1))
  fi
}

echo "=== OliveConnect Smoke Test ($BASE_URL) ==="

# 1. Frontend racine
code_root=$(curl -s -o /dev/null -w "%{http_code}" "$BASE_URL/")
check_status "GET /" "200" "$code_root"

# 2. Route profonde SPA rafraîchie (DEP-01)
code_deep=$(curl -s -o /dev/null -w "%{http_code}" "$BASE_URL/collectes")
check_status "GET /collectes (repli SPA)" "200" "$code_deep"

# 3. Santé backend + MongoDB (DEP-09)
health_body=$(curl -s -w "\n%{http_code}" "$BASE_URL/api/health")
health_code=$(echo "$health_body" | tail -n1)
health_json=$(echo "$health_body" | sed '$d')
check_status "GET /api/health" "200" "$health_code"
if echo "$health_json" | grep -q '"status":"UP"' && echo "$health_json" | grep -q '"mongodb":"UP"'; then
  echo "[OK] /api/health signale status=UP et mongodb=UP"
  PASS=$((PASS + 1))
else
  echo "[KO] /api/health incomplet : $health_json"
  FAIL=$((FAIL + 1))
fi

# 4. Endpoint protégé sans jeton -> 401
code_unauth=$(curl -s -o /dev/null -w "%{http_code}" "$BASE_URL/api/vergers")
check_status "GET /api/vergers sans jeton -> 401" "401" "$code_unauth"

# 5. Connexion avec compte seedé
login_resp=$(curl -s -w "\n%{http_code}" -X POST "$BASE_URL/api/auth/login" \
  -H "Content-Type: application/json" \
  -d "{\"email\":\"$TEST_EMAIL\",\"password\":\"$TEST_PASSWORD\"}")
login_code=$(echo "$login_resp" | tail -n1)
login_json=$(echo "$login_resp" | sed '$d')
check_status "POST /api/auth/login ($TEST_EMAIL)" "200" "$login_code"

TOKEN=$(echo "$login_json" | sed -n 's/.*"token":"\([^"]*\)".*/\1/p')
if [[ -n "$TOKEN" ]]; then
  echo "[OK] Jeton JWT extrait"
  PASS=$((PASS + 1))

  # 6. Endpoint admin avec compte agriculteur -> 403
  code_forbidden=$(curl -s -o /dev/null -w "%{http_code}" \
    -H "Authorization: Bearer $TOKEN" "$BASE_URL/api/admin/imports")
  check_status "GET /api/admin/imports avec rôle AGRICULTEUR -> 403" "403" "$code_forbidden"

  # 7. Endpoints du parcours métier (lecture vergers, récoltes, dashboard)
  code_vergers=$(curl -s -o /dev/null -w "%{http_code}" \
    -H "Authorization: Bearer $TOKEN" "$BASE_URL/api/vergers")
  check_status "GET /api/vergers authentifié" "200" "$code_vergers"

  code_recoltes=$(curl -s -o /dev/null -w "%{http_code}" \
    -H "Authorization: Bearer $TOKEN" "$BASE_URL/api/recoltes")
  check_status "GET /api/recoltes authentifié" "200" "$code_recoltes"

  code_dash=$(curl -s -o /dev/null -w "%{http_code}" \
    -H "Authorization: Bearer $TOKEN" "$BASE_URL/api/dashboard/indicateurs")
  check_status "GET /api/dashboard/indicateurs authentifié" "200" "$code_dash"
else
  echo "[KO] Impossible d'extraire le jeton JWT"
  FAIL=$((FAIL + 1))
fi

echo "=== Résultat Smoke Test : $PASS OK / $FAIL KO ==="
[[ "$FAIL" -eq 0 ]]
