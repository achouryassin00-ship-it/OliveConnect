#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost}"
LOG_DIR="${LOG_DIR:-./logs}"
LOG_FILE="$LOG_DIR/availability.log"

mkdir -p "$LOG_DIR"
TS=$(date -u +"%Y-%m-%dT%H:%M:%SZ")
HTTP_CODE=$(curl -s -o /dev/null -w "%{http_code}" --max-time 5 "$BASE_URL/api/health" || echo "000")

if [[ "$HTTP_CODE" == "200" ]]; then
  STATUS="UP"
else
  STATUS="DOWN"
fi

echo "$TS status=$STATUS http=$HTTP_CODE" >> "$LOG_FILE"

TOTAL=$(wc -l < "$LOG_FILE" | tr -d ' ')
UP_COUNT=$(grep -c "status=UP" "$LOG_FILE" || true)
AVAILABILITY=$(awk -v up="$UP_COUNT" -v tot="$TOTAL" 'BEGIN { if (tot == 0) printf "0.00"; else printf "%.2f", (up * 100.0) / tot }')

echo "$TS | $STATUS (HTTP $HTTP_CODE) | Disponibilité cumulée : $AVAILABILITY% ($UP_COUNT/$TOTAL)"
[[ "$STATUS" == "UP" ]]
