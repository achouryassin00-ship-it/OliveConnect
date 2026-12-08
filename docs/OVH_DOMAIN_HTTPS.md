# Guide Domaine (`.cloud` OVHcloud ou Sous-domaine Gratuit DuckDNS) et HTTPS — OliveConnect

## 1. Architecture cible et cohabitation avec Pikpok

```text
Sous-domaine gratuit DuckDNS (ex. oliveconnect-sfax.duckdns.org) OU Domaine .cloud (ex. oliveconnect.cloud)
    ↓
DNS A → 139.99.171.98
    ↓
Nginx système (ports 80 / 443, server_name dédié OliveConnect)
    ↓
OliveConnect Frontend Nginx (127.0.0.1:8181)
    ↓
Spring Boot Backend (réseau Docker interne :8080)
    ↓
MongoDB 7 (réseau Docker interne :27017, volume persistant)
```

**Pourquoi Pikpok n'est pas perturbé :**
- La configuration actuelle de Pikpok (`/etc/nginx/sites-enabled/pikpok`) écoute sur `80 default_server` (`server_name _;`) et `8080`.
- Lorsqu'un second fichier `/etc/nginx/sites-available/oliveconnect` déclare un `server_name` explicite (votre sous-domaine `*.duckdns.org` ou votre domaine `.cloud`), Nginx route **uniquement** les requêtes HTTP/HTTPS portant cet en-tête `Host` vers OliveConnect (`127.0.0.1:8181`).
- Toutes les autres requêtes sur le port `80` (IP directe `139.99.171.98` ou domaine Pikpok) continuent d'être servies par Pikpok.
- Le port `443` est libre sur le VPS.

---

## 2. Étape 1 — Choisir et pointer le nom DNS vers `139.99.171.98`

### Option A — Sous-domaine gratuit DuckDNS (immédiat, compatible Let's Encrypt)

1. Se connecter sur **https://www.duckdns.org** (GitHub / Google / etc.).
2. Créer un sous-domaine libre (ex. `votre-sous-domaine.duckdns.org`).
3. Renseigner **`139.99.171.98`** dans **current ip** (laisser **ipv6** vide), puis cliquer sur **update ip**.
4. La propagation DNS prend généralement moins de 2 minutes.

### Option B — Domaine `.cloud` chez OVHcloud

1. Dans l'espace client **OVHcloud → Noms de domaine**, rechercher le domaine `.cloud` souhaité (vérifier le prix initial et le tarif de renouvellement annuel) et finaliser la commande.
2. Ouvrir **Zone DNS** du domaine acheté :
   - Ajouter (ou modifier) l'enregistrement **`A`** à la racine (`@` / sous-domaine vide) vers **`139.99.171.98`**.
   - Optionnel : ajouter un enregistrement `A` (ou `CNAME`) pour `www` vers `139.99.171.98` uniquement si vous souhaitez aussi utiliser `www.<domaine>.cloud`.
   - Vérifier s'il existe un enregistrement **`AAAA`** (IPv6) par défaut pointant vers un parking OVH : si oui, le supprimer (ou le faire pointer vers l'IPv6 réelle du VPS), sinon Let's Encrypt interrogera le parking OVH lors de la validation HTTP-01 et échouera.

3. **Vérifier la résolution DNS depuis le VPS** (pour DuckDNS comme pour `.cloud`) avant toute demande de certificat :

```bash
read -rp "Domaine .cloud acheté : " DOMAIN
dig @1.1.1.1 +short A "$DOMAIN"
dig @8.8.8.8 +short A "$DOMAIN"
dig @1.1.1.1 +short AAAA "$DOMAIN"
```

Les deux premières commandes doivent afficher `139.99.171.98` et la troisième doit être vide (ou afficher l'IPv6 exacte du VPS).

---

## 3. Étape 2 — Hôte virtuel Nginx dédié sur le port 80

Sauvegarder d'abord `/etc/nginx`, puis créer le fichier dédié `/etc/nginx/sites-available/oliveconnect` sans toucher à `/etc/nginx/sites-available/pikpok` ni remplacer `/etc/nginx/nginx.conf` :

```bash
sudo tar -czf "/root/nginx-pre-domain-$(date -u +%Y%m%dT%H%M%SZ).tgz" -C / etc/nginx
sudo install -d -m 755 /var/www/oliveconnect-acme/.well-known/acme-challenge

sudo tee /etc/nginx/sites-available/oliveconnect >/dev/null <<EOF
server {
    listen 80;
    listen [::]:80;
    server_name $DOMAIN;
    server_tokens off;

    access_log /var/log/nginx/oliveconnect.access.log;
    error_log  /var/log/nginx/oliveconnect.error.log warn;

    client_max_body_size 10m;

    location /.well-known/acme-challenge/ {
        root /var/www/oliveconnect-acme;
    }

    location / {
        proxy_pass http://127.0.0.1:8181;
        proxy_http_version 1.1;
        proxy_set_header Connection "";
        proxy_set_header Host \$host;
        proxy_set_header X-Real-IP \$remote_addr;
        proxy_set_header X-Forwarded-For \$proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto \$scheme;
        proxy_connect_timeout 5s;
        proxy_send_timeout 60s;
        proxy_read_timeout 60s;
    }
}
EOF

sudo ln -s /etc/nginx/sites-available/oliveconnect /etc/nginx/sites-enabled/oliveconnect
sudo nginx -t && sudo systemctl reload nginx

# Vérifier OliveConnect par nom d'hôte ET vérifier que Pikpok répond toujours par défaut
curl --fail --resolve "$DOMAIN:80:127.0.0.1" "http://$DOMAIN/api/health"
curl -I http://127.0.0.1/
```

---

## 4. Étape 3 — Certificat TLS Let's Encrypt (HTTPS) et renouvellement automatique

Ouvrir le port `443/tcp` dans UFW (en conservant `22`, `80` et `8080`), installer Certbot et émettre le certificat **uniquement** pour `$DOMAIN` (ne jamais modifier d'éventuels certificats Pikpok) :

```bash
sudo ufw allow 443/tcp comment 'HTTPS'
sudo apt-get update
sudo apt-get install -y certbot python3-certbot-nginx

sudo certbot --nginx -d "$DOMAIN" --redirect
sudo nginx -t && sudo systemctl reload nginx

# Activer et tester le renouvellement automatique
sudo systemctl enable --now certbot.timer
sudo systemctl status certbot.timer --no-pager
sudo certbot renew --dry-run
```

---

## 5. Étape 4 — Mise à jour CORS Spring Boot et fermeture du port temporaire 8182

1. Mettre à jour `CORS_ALLOWED_ORIGINS` dans `~/oliveconnect/.env` pour n'autoriser que l'origine HTTPS (et le tunnel local si souhaité) :

```text
CORS_ALLOWED_ORIGINS=https://votre-domaine.cloud
```

Puis recréer uniquement le conteneur `backend` (aucun rebuild React n'est nécessaire car `VITE_API_BASE_URL=/api` est relatif) :

```bash
cd ~/oliveconnect
sudo docker compose up -d --no-build --wait backend
```

2. Vérifier le site HTTPS et la redirection HTTP → HTTPS :

```bash
curl -I "http://$DOMAIN/connexion"
curl -fsS "https://$DOMAIN/api/health"
```

3. Désactiver proprement l'accès HTTP temporaire sur le port `8182` :

```bash
sudo unlink /etc/nginx/sites-enabled/oliveconnect-http-demo
sudo nginx -t && sudo systemctl reload nginx
sudo ufw delete allow 8182/tcp
```

---

## 6. Rollback de la configuration domaine

En cas d'anomalie sur le bloc domaine OliveConnect :

```bash
sudo unlink /etc/nginx/sites-enabled/oliveconnect
sudo nginx -t && sudo systemctl reload nginx
```

Les certificats dans `/etc/letsencrypt` et les données MongoDB restent intacts, et Pikpok n'est jamais affecté.
