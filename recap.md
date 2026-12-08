# OliveConnect Production Architecture, Performance & Security Guide

**Domain:** `https://olveconnect.cloud` (`www.olveconnect.cloud`)  
**VPS:** `139.99.171.98` (`ubuntu@139.99.171.98`, Ubuntu 26.04 LTS, Nginx `1.28.3`, Docker Compose project `oliveovh` in `/home/ubuntu/oliveconnect`)

---

## 1. Architecture Overview

Two separate Nginx instances work together—one on the **VPS host** (SSL, domain routing, WAF) and one **inside Docker** (serving the React build and proxying `/api/` to Spring Boot):

```mermaid
flowchart TD
    Browser["User Browser"] -->|"HTTP :80"| Host80["Host Nginx :80 (olveconnect.cloud.conf)"]
    Browser -->|"HTTPS :443"| Host443["Host Nginx :443 (olveconnect.cloud.conf)"]

    Host80 -->|"Unknown Host or Direct IP"| Drop80["Close Connection (444)"]
    Host80 -->|"/.well-known/acme-challenge/"| Certbot["Certbot Webroot (/var/www/oliveconnect-acme)"]
    Host80 -->|"olveconnect.cloud"| Redirect["301 Redirect to HTTPS"]

    Host443 -->|"Unknown Host or Direct IP"| Reject443["Reject TLS Handshake (444)"]
    Host443 -->|"olveconnect.cloud (TLS 1.2 / 1.3)"| WAF["ModSecurity WAF + OWASP CRS"]

    WAF -->|"Attack Detected"| Block403["403 Forbidden (modsec_audit.log)"]
    WAF -->|"Allowed -> 127.0.0.1:8181"| DockerFE["Docker Frontend Nginx (oliveovh-frontend-1 :80)"]

    DockerFE -->|"Static /assets & SPA Routes"| React["React/Vite Build (/usr/share/nginx/html)"]
    DockerFE -->|"/api/* (Docker DNS 127.0.0.11)"| DockerBE["Docker Spring Boot API (oliveovh-backend-1 :8080)"]
    DockerBE -->|"Internal Network (oliveovh_default)"| Mongo["Docker MongoDB 7 (oliveovh-mongodb-1 :27017)"]
```

### Why 2 Nginx Config Files?
- **[`deployment/nginx/olveconnect.cloud.conf`](deployment/nginx/olveconnect.cloud.conf)** runs on the **host VPS**. It owns ports `80`/`443`, Let's Encrypt TLS certificates, catch-all hostname blocking, and ModSecurity WAF. It cannot directly serve React files inside the container or resolve Docker's internal `backend` hostname.
- **[`deployment/nginx/oliveconnect.conf`](deployment/nginx/oliveconnect.conf)** runs **inside the `frontend` container**. It owns the compiled React static files, cache headers for Vite hashed assets, and Docker DNS resolution (`127.0.0.11`) to reach `backend:8080`. It also keeps `docker compose up` working standalone in local development.

---

## 2. Config & Sync Code Reference

### Host Nginx (`deployment/nginx/olveconnect.cloud.conf`)
- **Block 1 (`listen 80 default_server`):** Closes any HTTP request to an unknown domain or direct IP (`139.99.171.98`) with Nginx status `444` (drops TCP connection without sending a response).
- **Block 2 (`listen 80`, `olveconnect.cloud`):** Serves `/.well-known/acme-challenge/` from `/var/www/oliveconnect-acme` so Certbot can issue/renew certificates automatically, and redirects all other HTTP requests (`301`) to `https://$host$request_uri`.
- **Block 3 (`listen 443 ssl default_server`):** Uses `ssl_reject_handshake on;` (with dummy `/etc/ssl/selfsigned.{crt,key}` required by Nginx syntax) so direct IP or unknown-SNI HTTPS requests fail at TLS handshake without leaking your certificate.
- **Block 4 (`listen 443 ssl`, `olveconnect.cloud`):** Terminates TLS 1.2/1.3 using Let's Encrypt certificates (`/etc/letsencrypt/live/olveconnect.cloud/`), runs ModSecurity (`/etc/nginx/modsecurity_includes.conf`), enforces `client_max_body_size 10m;`, adds `Strict-Transport-Security`, and proxies to `http://127.0.0.1:8181`.

### Container Nginx (`deployment/nginx/oliveconnect.conf`)
- **`map $uri $olive_cache`:** Sets `Cache-Control` per path (`public, max-age=31536000, immutable` for `/assets/`, `no-store` for `index.html` and `/api/`) while allowing all `add_header` directives to stay at `server` level without duplication.
- **`gzip on;`:** Compresses HTML, CSS, JS, JSON, XML, and SVG responses larger than `1024` bytes.
- **`location /api/`:** Uses Docker's embedded DNS `resolver 127.0.0.11 valid=5s ipv6=off;` + variable `set $api_backend backend:8080;` so Nginx re-resolves `backend` dynamically if the backend container restarts with a new IP.
- **`location /assets/`:** Uses `try_files $uri =404;` so missing hashed JS/CSS files return `404` instead of silently returning `index.html` with `200 OK`.
- **`location /`:** Uses `try_files $uri $uri/ /index.html;` so React Router client-side routes (`/dashboard`, `/vergers`, `/connexion`, etc.) work on refresh.

### ModSecurity Loader (`/etc/nginx/modsecurity_includes.conf` on VPS)
```nginx
include /etc/nginx/modsecurity.conf
include /etc/modsecurity/crs/crs-setup.conf
include /usr/share/modsecurity-crs/rules/*.conf
```
Loads ModSecurity core engine settings (`/etc/nginx/modsecurity.conf`, `SecRuleEngine On`, `SecRequestBodyLimit 13107200`, audit log `/var/log/nginx/modsec_audit.log`) and OWASP Core Rule Set (`modsecurity-crs` `3.3.8-1`).

### Keeping Local & Server Files in Sync (`deployment/scripts/sync-ovh.sh`)
- Opens **one** SSH `ControlMaster` session (single authentication prompt).
- Uses `rsync -az --delete --inplace` to sync `deployment/`, `docs/`, `docker-compose.yml` (and `backend/` + `frontend/` source unless `--no-app` is passed), without touching server secrets (`.env`, `.env.*.private`) or `backups/`.
- `--inplace` + `docker compose up -d --no-build --no-deps --force-recreate frontend` ensures the container always binds the updated `oliveconnect.conf` inode.
- Installs `deployment/nginx/olveconnect.cloud.conf` to `/etc/nginx/sites-available/olveconnect.cloud`, validates with `nginx -t`, and reloads Nginx.

**Sync commands (run from local repo root):**
```bash
# Sync configs, docs, and source code + reload Nginx
bash deployment/scripts/sync-ovh.sh

# Sync only deployment/, docs/, and docker-compose.yml + reload Nginx
bash deployment/scripts/sync-ovh.sh --no-app
```

---

## 3. Part 1 — Performance

### What Is Configured
1. **Immutable Long-Term Asset Caching (`oliveconnect.conf`):**
   - `/assets/*` (Vite content-hashed JS/CSS bundles) → `Cache-Control: public, max-age=31536000, immutable` (cached in browser for 1 year).
   - `index.html` & `/api/*` → `Cache-Control: no-store` (always fetches latest HTML entrypoint on deploy so users never load stale bundles).
2. **Gzip Compression (`oliveconnect.conf`):**
   - `gzip on;`, `gzip_vary on;`, `gzip_min_length 1024;` across `text/plain`, `text/css`, `application/json`, `application/javascript`, `text/xml`, `application/xml`, `text/javascript`, `image/svg+xml`.
3. **Fast-Fail Missing Assets (`oliveconnect.conf`):**
   - `location /assets/ { try_files $uri =404; }` avoids wasting browser parse/cache cycles on `index.html` fallback for missing chunks.
4. **TLS Session Reuse (`olveconnect.cloud.conf`):**
   - `ssl_session_cache shared:SSL:10m;` and `ssl_session_timeout 1d;` reuse TLS session state across connections (~10 MB cache ≈ 40,000 sessions) to reduce handshake CPU overhead.
5. **Fast Upstream Timeouts & Upload Headroom:**
   - `proxy_connect_timeout 5s;` (host Nginx) and `10s` (container Nginx) fail fast if an upstream container is down.
   - `client_max_body_size 10m;` matches backend photo (`5 MB`) and CSV/JSON import (`10 MB`) limits.
6. **Container Resource Guardrails (`docker-compose.yml`):**
   - `mongodb`: `mem_limit: 640m`, `--wiredTigerCacheSizeGB 0.25`
   - `backend`: `mem_limit: 768m`
   - `frontend`: `mem_limit: 96m`

### Performance Test Commands

#### From your Mac (quick checks)

**1. Check that the main page is NOT cached (`no-store`)**
```bash
curl -I https://olveconnect.cloud/
```
- `-I` asks Nginx for the response headers only (without downloading the whole page).
- **Expected:** `HTTP/1.1 200 OK` and `Cache-Control: no-store` (so users always get the newest `index.html` after a deploy).

**2. Check that JS/CSS assets ARE cached for 1 year and compressed with gzip**
```bash
curl -I --compressed https://olveconnect.cloud/assets/index-BzJCPihn.js
```
*(If you rebuild the frontend later, check the new `.js` filename in `curl https://olveconnect.cloud/`.)*
- `--compressed` tells the server *"my browser supports gzip"*.
- **Expected:** `Cache-Control: public, max-age=31536000, immutable` and `Content-Encoding: gzip`.

**3. Check that missing asset files return `404` (not a broken `200` page)**
```bash
curl -I https://olveconnect.cloud/assets/does-not-exist.js
```
- **Expected:** `HTTP/1.1 404 Not Found`.

**4. Check response speed**
```bash
time curl -s https://olveconnect.cloud/api/health
```
- `time` measures how long the request took; `-s` hides the progress bar.
- **Expected:** prints `{"status":"UP","mongodb":"UP"}` and total time (typically ~0.1–2s depending on VPS load).

#### On the VPS (`ssh ubuntu@139.99.171.98`)

**5. Check container health and RAM/CPU usage**
```bash
cd ~/oliveconnect
sudo docker compose ps
sudo docker stats --no-stream
```
- `docker compose ps` shows if all 3 containers say `(healthy)`.
- `docker stats --no-stream` prints a one-time snapshot of how much RAM and CPU each container uses (instead of streaming live).

---

## 4. Part 2 — Security

### What Is Configured
1. **Default-Deny Catch-All Virtual Hosts (`olveconnect.cloud.conf`):**
   - Port `80` unknown host/IP → `return 444;` (silent connection drop).
   - Port `443` unknown SNI/IP → `ssl_reject_handshake on;` + `return 444;` (prevents certificate/domain disclosure via direct IP scans).
2. **HTTPS Encryption, HSTS & Auto-Renewal:**
   - All `http://olveconnect.cloud` requests redirect `301` → `https://olveconnect.cloud` (except Let's Encrypt ACME path).
   - `ssl_protocols TLSv1.2 TLSv1.3;` and `ssl_session_tickets off;` (preserves Perfect Forward Secrecy).
   - `Strict-Transport-Security "max-age=31536000; includeSubDomains" always;` enforces HTTPS in browsers.
   - `certbot.timer` automatically renews `/etc/letsencrypt/live/olveconnect.cloud/` and reloads Nginx via `--deploy-hook "systemctl reload nginx"`.
3. **ModSecurity WAF + OWASP CRS 3.3.8 (`olveconnect.cloud.conf` & `/etc/nginx/modsecurity_includes.conf`):**
   - `modsecurity on;` with `SecRuleEngine On` blocks common SQLi, XSS, path traversal, RCE, and protocol attacks (`403 Forbidden`) and logs matches to `/var/log/nginx/modsec_audit.log`.
4. **Hardening & Information Hiding:**
   - `server_tokens off;` hides the Nginx version in headers/error pages.
   - `X-Content-Type-Options: nosniff` prevents browser MIME-sniffing.
   - `Referrer-Policy: strict-origin-when-cross-origin` limits cross-origin referrer leakage.
   - Removed HTTP Basic Auth (`oliveconnect-http-demo` on port `8182`) in favor of HTTPS + Spring Boot JWT authentication.
5. **Network & Backend Isolation:**
   - `oliveovh-frontend-1` binds only to `127.0.0.1:8181` (unreachable directly from the internet).
   - `oliveovh-backend-1` (`:8080`) and `oliveovh-mongodb-1` (`:27017`) have zero host ports exposed.
   - `CORS_ALLOWED_ORIGINS` in `~/oliveconnect/.env` restricts browser origins to `https://olveconnect.cloud`, `https://www.olveconnect.cloud`, and local SSH tunnel origins.

### Security Test Commands

Run from your **Mac**:

```bash
# 1. HTTP -> HTTPS redirect (301)
curl -I http://olveconnect.cloud/

# 2. Verify HTTPS works, HSTS & security headers are set, and no Basic Auth popup (no 401)
curl -sI https://olveconnect.cloud/ | grep -iE 'HTTP/|strict-transport-security|x-content-type-options|referrer-policy|server:'

# 3. Verify backend & MongoDB are reachable via API healthcheck
curl -fsS https://olveconnect.cloud/api/health; echo

# 4. Verify direct IP is blocked on HTTP (empty reply / 444) and HTTPS (TLS handshake rejected)
curl -i --max-time 5 http://139.99.171.98/ || true
curl -ik --max-time 5 https://139.99.171.98/ || true

# 5. Verify ModSecurity + OWASP CRS actively blocks XSS & SQLi probes (expect HTTP 403)
curl -s -o /dev/null -w "XSS probe HTTP status: %{http_code}\n" "https://olveconnect.cloud/?test=%3Cscript%3Ealert(1)%3C/script%3E"
curl -s -o /dev/null -w "SQLi probe HTTP status: %{http_code}\n" "https://olveconnect.cloud/?id=1%20OR%201=1"

# 6. Inspect TLS certificate issuer and expiration date
echo | openssl s_client -servername olveconnect.cloud -connect olveconnect.cloud:443 2>/dev/null | openssl x509 -noout -subject -issuer -dates
```

Run on the **VPS** (`ssh ubuntu@139.99.171.98`):

```bash
# 1. Verify ModSecurity mode (On) and inspect recent WAF blocks
grep '^SecRuleEngine' /etc/nginx/modsecurity.conf
sudo tail -n 40 /var/log/nginx/modsec_audit.log

# 2. Verify Certbot auto-renewal timer & dry-run
sudo systemctl status certbot.timer --no-pager
sudo certbot renew --dry-run

# 3. Verify firewall rules & Nginx syntax
sudo ufw status numbered
sudo nginx -t
```
