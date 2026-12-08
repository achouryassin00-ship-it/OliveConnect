# Sécurité et Évaluation WAF (ModSecurity + OWASP CRS) — OliveConnect (VPS OVHcloud)

## 1. Garde-fous de sécurité actifs en production

- **Isolation réseau des services** :
  - **MongoDB (`mongo:7`)** : aucun port publié sur l'hôte (`27017` interne uniquement au réseau Docker `oliveovh_default`).
  - **Spring Boot (`oliveconnect-backend`)** : aucun port publié sur l'hôte (`8080` interne uniquement), exécution sous compte non-root `olive` (`USER olive` dans `backend/Dockerfile`), JVM bornée à `MaxRAMPercentage=75.0` dans un conteneur limité à `768m`.
  - **Frontend Nginx (`oliveconnect-frontend`)** : lié exclusivement à la boucle locale `127.0.0.1:8181` (`FRONTEND_BIND=127.0.0.1`, limite `96m`).
- **Profil et données de production** :
  - `SPRING_PROFILES_ACTIVE=prod` et `SEED_ENABLED=false` : `DataSeeder` (`@Profile("(dev | test) & !prod")`) est exclu du contexte Spring. Aucun compte de démonstration à mot de passe connu n'existe.
  - Moindre privilège MongoDB : Spring Boot utilise `olive_app` (`readWrite` sur la seule base `oliveconnect`), distinct du compte d'administration `olive_admin`.
- **Secrets** :
  - Générés aléatoirement sur le serveur via `openssl rand` (`MONGO_INITDB_ROOT_PASSWORD`, `MONGO_APP_PASSWORD`, `JWT_SECRET` 384 bits) dans `~/oliveconnect/.env` (`chmod 600`).
  - Compte `ADMINISTRATEUR` initial stocké uniquement dans `~/oliveconnect/.env.admin.private` (`chmod 600`, ignoré par Git).
  - Jeton JWT HS256 valable 1 heure (`JWT_EXPIRATION_MS=3600000`), conservé en mémoire côté React (jamais dans `localStorage`).
- **Accès HTTP temporaire (`http://139.99.171.98:8182`)** :
  - Réservé à la démonstration temporaire avant l'achat du domaine `.cloud` + HTTPS.
  - Protégé par **HTTP Basic Auth** (`/etc/nginx/oliveconnect-demo.htpasswd`, identifiants dans `~/oliveconnect/.env.demo-http.private` en mode `600`).
  - **Règle d'hygiène obligatoire** : le flux HTTP sur `8182` n'étant pas chiffré par TLS, utiliser le **tunnel SSH** (`ssh -N -L 127.0.0.1:18181:127.0.0.1:8181 ubuntu@139.99.171.98`) pour toute connexion avec le compte administrateur ou saisie sensible jusqu'à l'activation de HTTPS sur le domaine `.cloud`.

---

## 2. Évaluation et architecture recommandée pour ModSecurity + OWASP CRS

### Diagnostic sur ce VPS partagé

1. **Contrainte de cohabitation (Pikpok)** :
   - Le Nginx système sert déjà Pikpok sur les ports `80` et `8080` (SPA Expo + API Fastify `:3000` + Studio Python Uvicorn `:8000` avec `client_max_body_size 64M`).
   - Installer `libnginx-mod-http-modsecurity` sur le **Nginx système** chargerait le moteur ModSecurity dans le processus maître partagé avec Pikpok : toute erreur de directive, surcharge CPU/RAM ou règle globale affecterait Pikpok. **À proscrire.**
2. **Contrainte de ressources (2 vCPU, 3,7 Gio RAM, 0 Mo de swap)** :
   - Pikpok (PostgreSQL 16 + Fastify Node + Uvicorn Python + PM2) + système consomment ~960 Mio.
   - OliveConnect (`mongodb` ≤ 640 Mio + `backend` ≤ 768 Mio + `frontend` ≤ 96 Mio) réserve jusqu'à ~1,5 Gio en pic.
   - Il reste ~1,2 Gio de marge sans swap. Un conteneur WAF dédié `owasp/modsecurity-crs:nginx-alpine` consomme typiquement **80 à 140 Mio** au chargement des règles CRS v4 : c'est **faisable uniquement s'il est isolé au conteneur `frontend` d'OliveConnect** (ou en proxy conteneurisé dédié sur `127.0.0.1`) avec `mem_limit: 192m`, jamais sur le Nginx système.

### Architecture WAF recommandée (100 % isolée à OliveConnect et réversible en 1 commande)

Remplacer uniquement l'image d'exécution Nginx du service `frontend` d'OliveConnect (ou intercaler un conteneur `waf` interne entre `127.0.0.1:8181` et `frontend:80`) par l'image officielle `owasp/modsecurity-crs:4-nginx-alpine` en mode **`DetectionOnly`** :

```text
Nginx système (Pikpok intact, aucun module WAF global)
    ↓
127.0.0.1:8181 → Conteneur WAF/Frontend OliveConnect (ModSecurity + OWASP CRS, SecRuleEngine DetectionOnly)
    ↓
Spring Boot (backend:8080) & SPA statique
```

Avantages :
- **Zéro impact sur Pikpok** : le Nginx système ne charge aucun module ModSecurity.
- **Mode initial non bloquant obligatoire** : `MODSEC_RULE_ENGINE=DetectionOnly` permet d'observer les faux positifs éventuels sur :
  - les imports CSV/JSON multipart (`POST /api/admin/imports`, jusqu'à 10 Mo — souvent signalés par les règles génériques SQLi/XSS `941xxx`/`942xxx` sur du contenu libre),
  - les coordonnées GPS et motifs texte libre (justification d'écart de pesée, refus de collecte).
- **Réversibilité immédiate** : revenir à `oliveconnect-frontend:ovh-pc-01` via `sudo docker compose up -d --no-build frontend` retire instantanément le WAF sans même recharger le Nginx système.
- **Passage en mode blocage (`MODSEC_RULE_ENGINE=On`)** : uniquement après activation du domaine HTTPS, analyse des journaux d'audit sans faux positif sur une campagne complète de tests, et accord explicite du propriétaire.

---

## 3. Durcissement SSH progressif recommandé (à valider avec Ben Ayed)

Le VPS est exposé sur `0.0.0.0:22` avec `fail2ban` inactif, ce qui expose `sshd` (`MaxStartups 10:30:100`, `PerSourcePenalties` OpenSSH 10) aux vagues de scan (ex. `77.239.124.50`). Procédure progressive sans risque de coupure :

1. **Vérifier d'abord que chaque co-administrateur (Ben Ayed + vous) se connecte bien par clé publique** dans une nouvelle fenêtre tout en gardant une session ouverte :
   ```bash
   ssh -o BatchMode=yes ubuntu@139.99.171.98 "whoami"
   ```
2. **Activer Fail2ban sur la prison `sshd` uniquement** (avec liste blanche `ignoreip = 127.0.0.1/8 ::1` + IP fixes éventuelles des administrateurs) :
   ```bash
   sudo apt-get update && sudo apt-get install -y fail2ban
   sudo tee /etc/fail2ban/jail.d/sshd-local.conf >/dev/null <<'EOF'
   [sshd]
   enabled  = true
   maxretry = 5
   findtime = 10m
   bantime  = 1h
   EOF
   sudo systemctl enable --now fail2ban
   sudo fail2ban-client status sshd
   ```
3. **Ajuster OpenSSH dans un fichier drop-in `/etc/ssh/sshd_config.d/90-hardening.conf`** (seulement après confirmation explicite des deux administrateurs que leurs clés SSH fonctionnent) :
   - `PermitRootLogin no`
   - `MaxAuthTries 4`
   - `LoginGraceTime 45` (libère beaucoup plus vite les créneaux pré-authentification occupés par les bots que `120s`)
   - `PasswordAuthentication no` *(uniquement après validation écrite de Ben Ayed qu'aucun accès légitime n'utilise de mot de passe)*
   - Toujours valider avec `sudo sshd -t` avant `sudo systemctl reload ssh`.
