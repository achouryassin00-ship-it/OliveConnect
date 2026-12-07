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
- **Premier administrateur** · En production, provisionner un compte avec un hachage BCrypt via la procédure d’administration MongoDB. Le seeder de démonstration est réservé aux profils dev et test et exclut le profil prod.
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

## 8. Raccorder un domaine .tn au VPS OVHcloud

1. Dans la zone DNS qui fait autorité pour le domaine, créer ou modifier l’enregistrement `A` à la racine pour le faire pointer vers l’IPv4 publique du VPS. Si un enregistrement `AAAA` existe, vérifier qu’il pointe vers une IPv6 fonctionnelle du même serveur.
2. Sur le VPS, reprendre les prérequis de la section 4. Installer Caddy sur l’hôte suivant le [guide Ubuntu de Caddy](https://caddyserver.com/docs/install#debian-ubuntu-raspbian). Caddy utilisera les ports publics 80 et 443.
3. Dans le fichier `.env` du projet, renseigner les secrets de la section 2 et les valeurs suivantes en remplaçant `votre-domaine.tn` par le nom acheté.

```dotenv
FRONTEND_BIND=127.0.0.1
FRONTEND_PORT=8081
CORS_ALLOWED_ORIGINS=https://votre-domaine.tn
SPRING_PROFILES_ACTIVE=prod
SEED_ENABLED=false
```

4. Depuis la racine du projet, lancer `docker compose up -d --build`, vérifier `docker compose ps` puis `curl -f http://127.0.0.1:8081/api/health`.
5. Dans `/etc/caddy/Caddyfile`, configurer le domaine. Caddy obtient et renouvelle son certificat HTTPS.

```caddyfile
votre-domaine.tn {
    reverse_proxy 127.0.0.1:8081
}
```

6. Valider la configuration et tester l’adresse publique.

```bash
sudo caddy validate --config /etc/caddy/Caddyfile
sudo systemctl reload caddy
curl -f https://votre-domaine.tn/api/health
```

7. Provisionner le premier administrateur selon la section 6. Vérifier sa connexion et le journal des imports sur `/administration`. Programmer une sauvegarde MongoDB et conserver une copie hors du VPS.

---

## 9. Limites de production connues

- MongoDB déployé en nœud unique (pas de replica set) : les transactions multi-documents ne sont pas utilisées ; la sauvegarde `mongodump` s'effectue hors pic ou avec arrêt bref si cohérence stricte requise (`DEP-06`).
- Pas d'envoi d'e-mail/SMS automatique pour les alertes d'échec d'import (`IMP-09` journalise en `ERROR` dans les logs).
- `HTTP` uniquement par défaut sur le port `80` (TLS à terminer via Certbot ou reverse proxy frontal).
