#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
umask 077
# Create private configuration only on a fresh installation.
if [[ -e .env ]]; then echo ".env existe déjà" >&2; exit 1; fi
private=$(mktemp .env.XXXXXXXX)
trap 'rm -f "$private"' EXIT
{
  echo 'COMPOSE_PROJECT_NAME=oliveovh'
  echo 'RELEASE_TAG=ovh-pc-01'
  echo 'MONGO_INITDB_DATABASE=oliveconnect'
  printf 'MONGO_INITDB_ROOT_PASSWORD=%s\n' "$(openssl rand -hex 32)"
  printf 'MONGO_APP_PASSWORD=%s\n' "$(openssl rand -hex 32)"
  printf 'JWT_SECRET=%s\n' "$(openssl rand -hex 48)"
  echo 'CORS_ALLOWED_ORIGINS=http://127.0.0.1:18181,http://localhost:18181'
  echo 'SPRING_PROFILES_ACTIVE=prod'
  echo 'SEED_ENABLED=false'
  echo 'FRONTEND_BIND=127.0.0.1'
  echo 'FRONTEND_PORT=8181'
} > "$private"
ln "$private" .env
