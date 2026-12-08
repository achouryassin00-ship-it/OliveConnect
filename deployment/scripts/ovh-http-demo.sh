#!/usr/bin/env bash
# Active l'acces HTTP TEMPORAIRE http://139.99.171.98:8182 -> 127.0.0.1:8181
# avec protection HTTP Basic Auth (identifiants stockes en 600 dans ~/oliveconnect/.env.demo-http.private).
# - n'ajoute qu'un fichier de site dedie (oliveconnect-http-demo) ;
# - ne modifie ni nginx.conf, ni les sites Pikpok ;
# - sauvegarde la configuration Nginx complete avant changement ;
# - rollback cible (uniquement le site OliveConnect) si nginx -t echoue ;
# - reload gracieux uniquement si la configuration est valide.
set -euo pipefail
cd "$(dirname "$0")/../.."
umask 077
conf=deployment/nginx/ovh-http-demo.conf
site=/etc/nginx/sites-available/oliveconnect-http-demo
enabled=/etc/nginx/sites-enabled/oliveconnect-http-demo
htpasswd_file=/etc/nginx/oliveconnect-demo.htpasswd
creds_file="$PWD/.env.demo-http.private"
origin=http://139.99.171.98:8182

curl -fsS http://127.0.0.1:8181/api/health >/dev/null
sudo nginx -t

backup=/root/nginx-backup-$(date -u +%Y%m%dT%H%M%SZ).tgz
sudo tar -czf "$backup" -C / etc/nginx
echo "Sauvegarde Nginx : $backup"

# Generation idempotente du compte Basic Auth de demonstration (sans afficher le secret).
if [[ ! -s "$creds_file" ]] || ! sudo test -s "$htpasswd_file"; then
    demo_user="olivedemo"
    demo_pass="$(openssl rand -base64 24 | tr -dc 'A-Za-z0-9' | head -c 20)"
    hash="$(printf '%s\n' "$demo_pass" | openssl passwd -apr1 -stdin)"
    printf 'DEMO_BASIC_USER=%s\nDEMO_BASIC_PASSWORD=%s\n' "$demo_user" "$demo_pass" > "$creds_file"
    chmod 600 "$creds_file"
    tmp_ht="$(mktemp)"
    printf '%s:%s\n' "$demo_user" "$hash" > "$tmp_ht"
    sudo install -m 640 -o root -g www-data "$tmp_ht" "$htpasswd_file"
    rm -f "$tmp_ht"
    echo "Identifiants Basic Auth generes dans $creds_file (mode 600)."
fi

had_site=0
if sudo test -e "$site" || sudo test -L "$enabled"; then
    had_site=1
    echo "Site existant : mise a jour du fichier OliveConnect uniquement"
    sudo cp -p "$site" "/root/oliveconnect-http-demo.bak-$(date -u +%Y%m%dT%H%M%SZ)"
else
    if [[ -n "$(ss -H -ltn 'sport = :8182')" ]]; then echo "Port 8182 deja utilise" >&2; exit 1; fi
fi

sudo install -m 644 -o root -g root "$conf" "$site"
sudo ln -sfn "$site" "$enabled"
if ! sudo nginx -t; then
    echo "nginx -t en echec : retrait du site OliveConnect" >&2
    sudo unlink "$enabled" || true
    if [[ "$had_site" -eq 0 ]]; then
        sudo rm -f "$site"
    fi
    sudo nginx -t
    exit 1
fi

# Origine CORS du port temporaire (Spring compare l'Origin du navigateur).
python3 - <<'PY'
from pathlib import Path
p = Path('.env')
s = p.read_text().splitlines()
key = 'CORS_ALLOWED_ORIGINS='
origin = 'http://139.99.171.98:8182'
for i, line in enumerate(s):
    if line.startswith(key):
        origins = [o for o in line[len(key):].split(',') if o]
        if origin not in origins:
            s[i] = key + ','.join(origins + [origin])
            p.write_text('\n'.join(s) + '\n')
        break
else:
    raise SystemExit("CORS_ALLOWED_ORIGINS manquant dans .env")
PY
sudo docker compose stop backend
sudo docker compose rm -f backend
sudo docker compose create --no-build backend
sudo docker start oliveovh-backend-1
for _ in $(seq 1 45); do
    [[ "$(sudo docker inspect --format '{{.State.Health.Status}}' oliveovh-backend-1)" == "healthy" ]] && break
    sleep 2
done
[[ "$(sudo docker inspect --format '{{.State.Health.Status}}' oliveovh-backend-1)" == "healthy" ]]
sleep 5
curl -fsS http://127.0.0.1:8181/api/health >/dev/null

sudo systemctl reload nginx

# Verification : 401 sans Basic Auth, 200 avec Basic Auth.
code_no_auth=$(curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1:8182/api/health)
[[ "$code_no_auth" == "401" ]] || { echo "Attendu 401 sans Basic Auth, recu $code_no_auth" >&2; exit 1; }

demo_u=$(sed -n 's/^DEMO_BASIC_USER=//p' "$creds_file")
demo_p=$(sed -n 's/^DEMO_BASIC_PASSWORD=//p' "$creds_file")
curl -fsS -u "${demo_u}:${demo_p}" http://127.0.0.1:8182/api/health; echo

# Pare-feu : n'ajoute la regle que si UFW est actif.
if sudo ufw status | grep -q '^Status: active'; then
    sudo ufw allow 8182/tcp comment 'OliveConnect HTTP temporaire'
fi
echo "Acces temporaire pret : $origin/connexion (identifiants Basic Auth dans ~/oliveconnect/.env.demo-http.private)."
