#!/usr/bin/env bash
# Sync local OliveConnect config and source files to the OVH VPS and reload Nginx cleanly.
# Uses a single SSH ControlMaster connection so you only authenticate once.
# Usage:
#   bash deployment/scripts/sync-ovh.sh            # syncs config/docs + source (excludes build artifacts & secrets)
#   bash deployment/scripts/sync-ovh.sh --no-app   # syncs only deployment/, docs/, and docker-compose.yml
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
VPS_HOST="${VPS_HOST:-ubuntu@139.99.171.98}"
REMOTE_DIR="${REMOTE_DIR:-/home/ubuntu/oliveconnect}"
SYNC_APP=1

for arg in "$@"; do
    case "$arg" in
        --no-app) SYNC_APP=0 ;;
        *) echo "Unknown option: $arg" >&2; exit 1 ;;
    esac
done

CTRL_SOCK="/tmp/olive-sync-$$.sock"
SSH_OPTS=(-o "ControlPath=${CTRL_SOCK}" -o ConnectTimeout=30)
cleanup() {
    ssh -o "ControlPath=${CTRL_SOCK}" -O exit "$VPS_HOST" >/dev/null 2>&1 || true
    rm -f "$CTRL_SOCK"
}
trap cleanup EXIT

echo "Opening SSH session to ${VPS_HOST} ..."
ssh -fN -o ControlMaster=yes -o ControlPersist=5m "${SSH_OPTS[@]}" "$VPS_HOST"

RSYNC_SSH="ssh -o ControlMaster=no -o ControlPath=${CTRL_SOCK}"
RSYNC_OPTS=(-az --delete --inplace --itemize-changes -e "$RSYNC_SSH")

echo "Syncing deployment/, docs/, and docker-compose.yml to ${VPS_HOST}:${REMOTE_DIR} ..."
rsync "${RSYNC_OPTS[@]}" "${REPO_ROOT}/deployment/" "${VPS_HOST}:${REMOTE_DIR}/deployment/"
rsync "${RSYNC_OPTS[@]}" "${REPO_ROOT}/docs/" "${VPS_HOST}:${REMOTE_DIR}/docs/"
rsync -az -e "$RSYNC_SSH" "${REPO_ROOT}/docker-compose.yml" "${VPS_HOST}:${REMOTE_DIR}/docker-compose.yml"

if [[ "$SYNC_APP" -eq 1 ]]; then
    echo "Syncing backend/ and frontend/ source files (excluding node_modules, target, dist, .env*) ..."
    rsync "${RSYNC_OPTS[@]}" \
        --exclude 'target/' \
        --exclude '.env*' \
        --exclude '.DS_Store' \
        "${REPO_ROOT}/backend/" "${VPS_HOST}:${REMOTE_DIR}/backend/"
    rsync "${RSYNC_OPTS[@]}" \
        --exclude 'node_modules/' \
        --exclude 'dist/' \
        --exclude '.env*' \
        --exclude '.DS_Store' \
        "${REPO_ROOT}/frontend/" "${VPS_HOST}:${REMOTE_DIR}/frontend/"
fi

echo "Applying Nginx configs on ${VPS_HOST} ..."
ssh -o ControlMaster=no "${SSH_OPTS[@]}" "$VPS_HOST" "bash -s" <<EOF
set -euo pipefail
cd "${REMOTE_DIR}"
sudo install -m 644 -o root -g root deployment/nginx/modsecurity.conf /etc/nginx/modsecurity.conf
sudo install -m 644 -o root -g root deployment/nginx/modsecurity_includes.conf /etc/nginx/modsecurity_includes.conf
sudo install -m 644 -o root -g root deployment/nginx/olveconnect.cloud.conf /etc/nginx/sites-available/olveconnect.cloud
sudo ln -sfn /etc/nginx/sites-available/olveconnect.cloud /etc/nginx/sites-enabled/olveconnect.cloud
sudo nginx -t
sudo systemctl reload nginx

if sudo docker ps --format '{{.Names}}' | grep -qx 'oliveovh-frontend-1'; then
    sudo docker compose up -d --no-build --no-deps --force-recreate frontend
    sudo docker compose exec -T frontend nginx -t
fi
EOF

echo "Sync and Nginx reload complete."
