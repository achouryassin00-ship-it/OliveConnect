# Exploiter OliveConnect sur le VPS partagé

Ubuntu 26.04, architecture amd64, 2 vCPU, 3,7 Gio de RAM et 31 Gio de disque disponibles lors de l'audit. Nginx hôte sert Pikpok sur 80 et 8080. PostgreSQL utilise 127.0.0.1:5432. Le projet Compose oliveovh publie son seul port sur 127.0.0.1:8181. Le navigateur appelle /api sur la même origine. Le frontend utilise le DNS Docker pour joindre Spring.

## Accès SSH depuis Windows

Dans PowerShell, tester une nouvelle connexion. Vérifier la première empreinte via la console OVH. Conserver la session existante pendant le test.

```powershell
ssh -o BatchMode=yes ubuntu@139.99.171.98 whoami
```

Sur un nouveau PC dépourvu de clé, utiliser `ssh-keygen -t ed25519`, protéger la clé privée par une phrase secrète et transmettre seulement le fichier .pub au propriétaire du VPS. Celui-ci ajoute la clé publique à ~/.ssh/authorized_keys (dossier 700, fichier 600).

## Première installation

Docker Engine et Compose sont déjà présents. Pour un Ubuntu neuf et compatible, suivre la section « Install using the apt repository » pour son nom de version et installer docker-ce, docker-ce-cli, containerd.io, docker-buildx-plugin et docker-compose-plugin. [Installation Docker officielle](https://docs.docker.com/engine/install/ubuntu/)

Livrer les sources de la branche de déploiement dans un dossier privé ~/oliveconnect. Exclure les bases, archives, .env privés et clés du PC. Avant le premier lancement, vérifier les noms de volumes et de projets avec `sudo docker volume ls` et `sudo docker compose ls -a`. Le script d'initialisation Mongo s'applique uniquement à un nouveau volume. Un volume existant demande une sauvegarde et une migration de compte distincte.

```bash
cd ~/oliveconnect
bash deployment/scripts/ovh-init.sh
sudo docker compose config -q
sudo docker compose build backend
sudo docker compose build frontend
sudo docker compose up -d --no-build --wait
sudo docker compose exec -T frontend nginx -t
curl -fsS http://127.0.0.1:8181/api/health
```

L'initialisation crée .env en mode 600. Utiliser config -q pour vérifier sans afficher les secrets. Pour accéder au site depuis le PC, laisser ouvert un tunnel PowerShell.

```powershell
ssh -N -o ExitOnForwardFailure=yes -L 127.0.0.1:18181:127.0.0.1:8181 ubuntu@139.99.171.98
```

Ouvrir http://127.0.0.1:18181/connexion sur ce PC. La base de production démarre vide. L'inscription crée un compte agriculteur. Les comptes du personnel doivent être provisionnés séparément.

## Exploitation, mise à jour et retour arrière

```bash
cd ~/oliveconnect
sudo docker compose ps
sudo docker compose logs --tail 60 frontend backend mongodb
sudo docker compose restart
sudo docker compose up -d --wait --no-build
```

Avant une mise à jour, sauvegarder puis vérifier la restauration et relever `sudo docker compose images`. Conserver la version précédente du code, la configuration Nginx et les images locales. Pour une nouvelle livraison, donner un tag inédit aux images, construire en série, puis basculer.

```bash
cd ~/oliveconnect
version=ovh-pc-02
sudo env RELEASE_TAG="$version" docker compose build backend
sudo env RELEASE_TAG="$version" docker compose build frontend
sudo env RELEASE_TAG="$version" docker compose up -d --no-build --wait
```

Après validation, inscrire la nouvelle valeur RELEASE_TAG dans .env. Pour revenir aux images initiales, remettre la précédente configuration Compose et Nginx et lancer `sudo env RELEASE_TAG=ovh-pc-01 docker compose up -d --no-build --wait`. Garder le même nom de projet et ses volumes. Une migration de schéma incompatible demande une procédure de restauration approuvée.

## Diagnostic

Un 502 indique un problème entre les deux services HTTP. Consulter les états et journaux du backend et le ping MongoDB. Pour un 401, contrôler le compte et la durée du JWT. Pour un refus du navigateur après changement de domaine, vérifier CORS_ALLOWED_ORIGINS. Si le tunnel échoue, vérifier le port du PC et le bind du frontend. Voir [sécurité](OVH_SECURITY.md), [sauvegardes](OVH_BACKUP_RESTORE.md) et [domaine et HTTPS](OVH_DOMAIN_HTTPS.md).
