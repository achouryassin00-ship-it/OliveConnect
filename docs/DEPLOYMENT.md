# Guide de Déploiement & Exploitation — OliveConnect (J09)

## 1. Architecture cible

- **Reverse Proxy & SPA** : Nginx (`oliveconnect-nginx`, port `80`) sert le build React (`dist/`) avec repli SPA (`try_files $uri $uri/ /index.html`) et proxifie `/api/` vers `backend:8080`.
- **Backend** : Spring Boot 3.3.5 / Java 21 (`oliveconnect-backend`, profil `prod`, utilisateur non-root `olive`, `TZ=UTC`).
- **Base de données** : MongoDB 7 (`oliveconnect-mongodb`, réseau interne Docker uniquement — port `27017` non exposé publiquement, `DEP-08`).

---

## 2. Prérequis & Variables d'environnement

Copier `.env.example` vers `.env` à la racine et renseigner des valeurs fortes (**ne jamais commiter `.env`**) :

| Variable | Rôle |
|---|---|
| `MONGO_INITDB_ROOT_USERNAME` | Utilisateur root MongoDB |
| `MONGO_INITDB_ROOT_PASSWORD` | Mot de passe root MongoDB (obligatoire) |
| `MONGO_INITDB_DATABASE` | Nom de la base (`oliveconnect`) |
| `JWT_SECRET` | Secret HMAC JWT (≥ 32 caractères aléatoires, obligatoire en `prod`) |
| `SPRING_PROFILES_ACTIVE` | `prod` en production |
| `SEED_ENABLED` | `false` en production (`true` uniquement pour le premier chargement démo) |
| `SEED_DEFAULT_PASSWORD` | Mot de passe des comptes seedés si `SEED_ENABLED=true` |
| `CORS_ALLOWED_ORIGINS` | Origine publique (ex. `http://localhost` ou `http://<IP_SERVEUR>`) |
| `IMPORT_INBOX_DIR` | `/app/imports/inbox` |
| `IMPORT_CRON` | `0 */5 * * * *` |
| `LOG_LEVEL` | `INFO` (`DEBUG` possible temporairement) |

---

## 3. Déploiement local avec Docker Compose

```bash
cp .env.example .env
# Éditer .env avec vos secrets
docker compose up -d --build
docker compose ps
bash deployment/scripts/smoke-test.sh
```

Accès : `http://localhost/` (frontend) et `http://localhost/api/health` (santé backend + MongoDB).

---

## 4. Déploiement sur serveur Linux (Ubuntu)

1. **Installer Docker Engine + Compose plugin** :
   ```bash
   sudo apt-get update && sudo apt-get install -y docker.io docker-compose-plugin curl
   sudo systemctl enable --now docker
   ```
2. **Synchronisation horloge NTP (`DEP-12`)** :
   ```bash
   sudo timedatectl set-ntp true
   timedatectl status
   ```
3. **Pare-feu UFW (`80` et `443` uniquement, MongoDB fermé)** :
   ```bash
   sudo ufw allow OpenSSH
   sudo ufw allow 80/tcp
   sudo ufw allow 443/tcp
   sudo ufw enable
   ```
4. **Cloner, configurer `.env` et démarrer** :
   ```bash
   git clone <URL_REPO> oliveconnect && cd oliveconnect
   cp .env.example .env && nano .env
   docker compose up -d --build
   ```

---

## 5. Mise à jour et Retour arrière (Rollback)

- **Mise à jour** :
  ```bash
  bash deployment/scripts/backup.sh
  git pull --ff-only origin main
  docker compose up -d --build
  bash deployment/scripts/smoke-test.sh
  ```
- **Rollback** :
  ```bash
  git checkout <commit_precedent>
  docker compose up -d --build
  # Si nécessaire, restaurer les données avec deployment/scripts/restore.sh <archive>
  ```

---

## 6. Gestion des utilisateurs et des droits

- **Rôles** : `AGRICULTEUR`, `RESPONSABLE_COLLECTE`, `CHEF_EQUIPE`, `RESPONSABLE_LOGISTIQUE`, `RESPONSABLE_PRESSOIR`, `ADMINISTRATEUR`.
- **Inscription publique (`POST /api/auth/register`)** : force le rôle `AGRICULTEUR` (`403` si rôle privilégié demandé).
- **Premier administrateur** : créé via le seeder initial (`SEED_ENABLED=true` au premier boot, avec un `SEED_DEFAULT_PASSWORD` fort, puis repasser `SEED_ENABLED=false` et redémarrer) ou par insertion MongoDB avec mot de passe haché BCrypt.
- **Protection dernier admin (`CPT-07`)** : la désactivation du dernier `ADMINISTRATEUR` actif renvoie HTTP `409`.

---

## 7. Supervision, Logs et Cache

- **Logs applicatifs (`DEP-04`)** : Logback en profil `prod` écrit dans `/app/logs/oliveconnect.log` (volume `backend_logs`), rotation `10 Mo` / `14 jours` / plafond `1 Go`. Aucun mot de passe, jeton JWT ou URI avec identifiants n'est journalisé.
- **Logs Nginx** : volume `nginx_logs` (`/var/log/nginx/oliveconnect.access.log` et `error.log`).
- **Disponibilité (`cron` Linux toutes les minutes)** :
  ```cron
  * * * * * cd /opt/oliveconnect && BASE_URL=http://localhost bash deployment/scripts/healthcheck.sh >> /var/log/oliveconnect-health.log 2>&1
  ```
- **Ressources** : `docker stats --no-stream` et `df -h`.
- **Cache Nginx (`DEP-10`)** : `no-store` sur `/api/` et `index.html`, `immutable` 1 an sur `/assets/`.

---

## 8. HTTPS (Procédure Let's Encrypt — non activée en local)

Sur serveur avec nom de domaine pointant vers l'IP :
```bash
sudo apt-get install -y certbot python3-certbot-nginx
# Adapter server_name dans deployment/nginx/oliveconnect.conf puis :
sudo certbot --nginx -d votre-domaine.tn
```

---

## 9. Limites de production connues

- MongoDB déployé en nœud unique (pas de replica set) : les transactions multi-documents ne sont pas utilisées ; la sauvegarde `mongodump` s'effectue hors pic ou avec arrêt bref si cohérence stricte requise (`DEP-06`).
- Pas d'envoi d'e-mail/SMS automatique pour les alertes d'échec d'import (`IMP-09` journalise en `ERROR` dans les logs).
- `HTTP` uniquement par défaut sur le port `80` (TLS à terminer via Certbot ou reverse proxy frontal).
