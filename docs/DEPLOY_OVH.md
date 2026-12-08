# Guide d'Exploitation OliveConnect sur VPS OVHcloud Partagé

## 1. Vue d'ensemble du VPS partagé

- **Serveur** : VPS OVHcloud (`139.99.171.98`, hôte `vps-ec2869aa`), Ubuntu 26.04 LTS (`x86_64`), 2 vCPU, 3,7 Gio de RAM (sans swap), ~38 Gio de disque.
- **Utilisateur SSH** : `ubuntu` (authentification par clé SSH uniquement).
- **Services existants à ne jamais perturber (Pikpok)** :
  - Nginx système sur `0.0.0.0:80` (`default_server`, `/etc/nginx/sites-enabled/pikpok`) et `0.0.0.0:8080`.
  - API Fastify Node (`127.0.0.1:3000`, gérée par PM2) et Studio Python Uvicorn (`127.0.0.1:8000`, gérée par PM2).
  - Conteneur `pikpok-postgres` (`postgres:16` sur `127.0.0.1:5432`, volume `pikpok_pikpok_postgres_data`).
- **Services OliveConnect (projet Compose isolé `oliveovh`, dossier `~/oliveconnect`)** :
  - `oliveovh-frontend-1` (`oliveconnect-frontend:ovh-pc-01`, `mem_limit: 96m`) : publié uniquement sur **`127.0.0.1:8181`**.
  - `oliveovh-backend-1` (`oliveconnect-backend:ovh-pc-01`, `mem_limit: 768m`) : réseau Docker interne uniquement (`:8080`).
  - `oliveovh-mongodb-1` (`mongo:7`, `mem_limit: 640m`) : réseau Docker interne uniquement (`:27017`), volume persistant `oliveovh_mongo_data`.
  - Relais Nginx système temporaire dédié (`/etc/nginx/sites-enabled/oliveconnect-http-demo`) : écoute sur **`8182`**, protégé par **HTTP Basic Auth**, relaie vers `127.0.0.1:8181`.

---

## 2. Guide de connexion au VPS et tunnel SSH

### Connexion SSH depuis PowerShell (Windows)

```powershell
# Tester la connexion non interactive
ssh -o BatchMode=yes ubuntu@139.99.171.98 "whoami && hostname"

# Ouvrir une session interactive sur le VPS
ssh ubuntu@139.99.171.98
```

### Tunnel SSH chiffré (recommandé pour toute session authentifiée avant HTTPS)

Laisser cette fenêtre PowerShell ouverte pendant l'utilisation :

```powershell
ssh -N -o ExitOnForwardFailure=yes -L 127.0.0.1:18181:127.0.0.1:8181 ubuntu@139.99.171.98
```

Puis ouvrir dans le navigateur du PC : **`http://127.0.0.1:18181/connexion`** (le trafic traverse le tunnel SSH chiffré et contourne le port HTTP public 8182).

---

## 3. Commandes Docker Compose (démarrage, arrêt, statut, logs)

Toutes les commandes s'exécutent depuis le dossier `~/oliveconnect` sur le VPS (le fichier `.env` fixe `COMPOSE_PROJECT_NAME=oliveovh`, ce qui isole totalement OliveConnect de `pikpok`).

### Vérifier l'état des conteneurs et des health checks

```bash
cd ~/oliveconnect
sudo docker compose ps
bash deployment/scripts/ovh-check.sh
```

### Démarrer OliveConnect

```bash
cd ~/oliveconnect
# Créer les conteneurs si nécessaire (sans --wait, qui peut se figer sur Compose v5.8.0) :
sudo docker compose up -d --no-build
# Ou démarrer directement les conteneurs existants dans l'ordre :
sudo docker start oliveovh-mongodb-1 oliveovh-backend-1 oliveovh-frontend-1
```

### Arrêter OliveConnect (sans toucher aux volumes ni à Pikpok)

```bash
cd ~/oliveconnect
# Arrêt simple des 3 conteneurs OliveConnect (les conserve prêts à repartir)
sudo docker compose stop

# Redémarrage après un stop
sudo docker compose start
```

> **INTERDICTION** : ne jamais lancer `sudo docker compose down -v` (l'option `-v` supprimerait le volume MongoDB `oliveovh_mongo_data`). Ne jamais utiliser `docker stop $(docker ps -q)` qui arrêterait aussi `pikpok-postgres`.

### Redémarrer un service précis

```bash
cd ~/oliveconnect
sudo docker compose restart backend
sudo docker compose restart frontend
```

### Consulter les logs

```bash
cd ~/oliveconnect

# 60 dernières lignes des 3 services
sudo docker compose logs --tail 60 frontend backend mongodb

# Suivre les logs du backend en direct (Ctrl+C pour quitter)
sudo docker compose logs -f --tail 100 backend

# Logs dédiés du Nginx système pour le port temporaire 8182
sudo tail -n 50 /var/log/nginx/oliveconnect-8182.access.log /var/log/nginx/oliveconnect-8182.error.log
```

---

## 4. Comptes, rôles coopératifs et référentiels initiaux

En production (`SPRING_PROFILES_ACTIVE=prod`), aucun compte ni jeu de démonstration n'est injecté automatiquement :

- **Compte `ADMINISTRATEUR` initial** : créé via `bash deployment/scripts/ovh-bootstrap-admin.sh`. Ses identifiants sont conservés uniquement sur le VPS dans `~/oliveconnect/.env.admin.private` (`chmod 600`).
- **Inscription d'un utilisateur** : le formulaire `/inscription` crée un compte avec le rôle `AGRICULTEUR`.
- **Attribution de rôles du personnel** (`RESPONSABLE_COLLECTE`, `RESPONSABLE_LOGISTIQUE`, `CHEF_EQUIPE`, `RESPONSABLE_PRESSOIR`, `ADMINISTRATEUR`) :

```bash
cd ~/oliveconnect
sudo bash deployment/scripts/ovh-grant-role.sh utilisateur@domaine.tn RESPONSABLE_COLLECTE
```

- **Import de référentiels (`varietes`, `pressoirs`, `ressources`, etc.)** : via l'endpoint `POST /api/admin/imports` avec un jeton `ADMINISTRATEUR` (format documenté dans `docs/IMPORT_FORMAT.md`).

---

## 5. Guide Nginx (interne et système)

Deux instances Nginx distinctes interviennent :

1. **Nginx interne au conteneur `frontend`** (`deployment/nginx/oliveconnect.conf`, port interne `80` lié à `127.0.0.1:8181`) :
   - Sert le build statique React/Vite (`/usr/share/nginx/html`) avec repli SPA (`try_files $uri $uri/ /index.html`).
   - Relaie `/api/` vers `http://backend:8080` via le résolveur DNS Docker `127.0.0.11`.
   - Limite les requêtes à `10m` et ajoute les en-têtes `X-Content-Type-Options: nosniff`, `X-Frame-Options: SAMEORIGIN` et `Referrer-Policy`.
   - Test de syntaxe : `sudo docker compose exec -T frontend nginx -t`.

2. **Nginx système du VPS** (`/etc/nginx/sites-available/oliveconnect-http-demo`, activé dans `/etc/nginx/sites-enabled/oliveconnect-http-demo`) :
   - Écoute sur le port `8182` uniquement (ports `80` et `8080` laissés intacts pour Pikpok).
   - Protège l'accès public HTTP temporaire par **HTTP Basic Auth** (`/etc/nginx/oliveconnect-demo.htpasswd`, identifiants dans `~/oliveconnect/.env.demo-http.private`), tout en laissant passer les appels `/api/` munis d'un jeton `Authorization: Bearer <JWT>` vers Spring Security.
   - Règle d'or avant tout rechargement du Nginx système :

```bash
sudo nginx -t && sudo systemctl reload nginx
```

   - Ne jamais utiliser `systemctl restart nginx` sans nécessité (préférer `reload`, gracieux et sans coupure pour Pikpok).

---

## 6. Mises à jour d'images (build local PC → transfert SSH)

Avec 2 vCPU partagés, pas de swap et des ralentissements réseau/CPU possibles vers Maven Central depuis le VPS, **construire les images sur le PC puis les transférer par SSH** est la méthode la plus fiable et protège la RAM de Pikpok :

```powershell
# Sur le PC (depuis tmp\ovh-production)
$env:RELEASE_TAG="ovh-pc-02"
docker compose build backend frontend
docker save oliveconnect-backend:ovh-pc-02 oliveconnect-frontend:ovh-pc-02 | gzip > olive-update.tar.gz
scp olive-update.tar.gz ubuntu@139.99.171.98:oliveconnect/
```

```bash
# Sur le VPS
cd ~/oliveconnect
archive=$(sudo bash deployment/scripts/backup.sh)
sudo bash deployment/scripts/verify-restore.sh "$archive"
gunzip -c olive-update.tar.gz | sudo docker load
# Mettre RELEASE_TAG=ovh-pc-02 dans .env puis :
sudo docker compose up -d --no-build --wait
bash deployment/scripts/ovh-check.sh
```

---

## 7. Procédure de rollback (retour arrière)

### A. Rollback du relais Nginx système (port 8182) sans impacter Pikpok

```bash
sudo unlink /etc/nginx/sites-enabled/oliveconnect-http-demo
sudo nginx -t && sudo systemctl reload nginx
sudo ufw delete allow 8182/tcp
curl -I http://127.0.0.1/
```

### B. Rollback applicatif Docker vers la version précédente

1. Remettre `RELEASE_TAG=ovh-pc-01` dans `~/oliveconnect/.env`.
2. Relancer les conteneurs existants sans toucher au volume `oliveovh_mongo_data` :

```bash
cd ~/oliveconnect
sudo docker compose up -d --no-build --wait
bash deployment/scripts/ovh-check.sh
```

---

## 8. Liste des problèmes connus et points d'attention

1. **HTTP non chiffré sur le port temporaire `8182`** : malgré la barrière Basic Auth, HTTP en clair expose les en-têtes sur le réseau. Ne jamais y saisir de mots de passe personnels réels ; utiliser le tunnel SSH (`127.0.0.1:18181`) jusqu'à la mise en place du domaine `.cloud` + HTTPS (`docs/OVH_DOMAIN_HTTPS.md`).
2. **Absence de swap sur le VPS (3,7 Gio RAM partagés)** : ne jamais lancer deux builds Maven/Node lourds directement sur le VPS pour éviter l'intervention de l'OOM killer Linux sur PostgreSQL ou MongoDB. Privilégier le build sur le PC + `docker save` / `docker load`.
3. **CPU steal hyperviseur OVHcloud** : le VPS subit ponctuellement 15 à 40 % de `steal time` CPU, ce qui rallonge la décompression d'archives lourdes (`docker load`). C'est normal sur cette gamme de VPS mutualisé.
4. **Session JWT en mémoire côté React** : par sécurité (anti-XSS), le jeton JWT n'est pas stocké dans `localStorage`. Un rafraîchissement complet de l'onglet (`F5`) redemande une connexion.
5. **Écrans de démonstration statiques restants dans le code J10** : comme documenté dans `docs/TESTING_GUIDE.md` et `docs/FINAL_STATUS.md`, certains sous-écrans autonomes (statistiques avancées, `/demo/collectes`) affichent une mention explicite de démonstration, tandis que tout le parcours coopératif (inscription, connexion, vergers, parcelles, carte, collectes, planification, terrain, réception pressoir, pesée, correction, qualité, alertes, imports admin, vue générale) est branché sur Spring Boot + MongoDB.

---

## 9. Guides complémentaires

- **MongoDB, sauvegardes quotidiennes et restauration sûre** : [OVH_BACKUP_RESTORE.md](OVH_BACKUP_RESTORE.md)
- **Achat du futur domaine `.cloud` et activation HTTPS (Certbot)** : [OVH_DOMAIN_HTTPS.md](OVH_DOMAIN_HTTPS.md)
- **Sécurité de production et évaluation ModSecurity + OWASP CRS** : [OVH_SECURITY.md](OVH_SECURITY.md)
