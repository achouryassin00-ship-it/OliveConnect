# Publier OliveConnect sur un domaine .cloud

Dans l'espace client OVHcloud, rechercher le nom .cloud souhaité, vérifier le tarif initial et celui du renouvellement, puis acheter le domaine. Dans la zone DNS faisant autorité pour ce domaine, ajouter un enregistrement A à la racine (sous-domaine vide) vers 139.99.171.98. Si un A ou AAAA existe déjà, identifier sa destination avant toute modification. Ajouter www séparément seulement si le certificat et Nginx le couvrent aussi.

Depuis le VPS, remplacer la valeur de DOMAIN par le domaine acheté. Vérifier depuis deux résolveurs que A renvoie l'IPv4 du VPS et que toute adresse AAAA publiée atteint également ce serveur.

```bash
read -rp "Domaine acheté : " DOMAIN
dig @1.1.1.1 +short A "$DOMAIN"
dig @8.8.8.8 +short A "$DOMAIN"
dig +short AAAA "$DOMAIN"
```

Créer un hôte virtuel **supplémentaire** dans Nginx hôte. Sur ce VPS, le site par défaut et le port 8080 appartiennent à Pikpok. Vérifier que le nom oliveconnect est libre dans sites-available et sites-enabled avant création.

```bash
sudo install -d -m 755 /var/www/oliveconnect-acme/.well-known/acme-challenge
sudo tee /etc/nginx/sites-available/oliveconnect >/dev/null <<EOF
server {
    listen 80;
    listen [::]:80;
    server_name $DOMAIN;
    client_max_body_size 10m;
    access_log off;
    location /.well-known/acme-challenge/ { root /var/www/oliveconnect-acme; }
    location / {
        proxy_set_header Host \$host;
        proxy_set_header X-Forwarded-Proto \$scheme;
        proxy_set_header X-Real-IP \$remote_addr;
        proxy_pass http://127.0.0.1:8181;
    }
}
EOF
sudo ln -s /etc/nginx/sites-available/oliveconnect /etc/nginx/sites-enabled/oliveconnect
sudo nginx -t && sudo systemctl reload nginx
curl --fail --resolve "$DOMAIN:80:127.0.0.1" "http://$DOMAIN/api/health"
```

Après résolution DNS publique, confirmer l'ouverture de TCP 80 et autoriser 443 si nécessaire, en conservant les règles existantes. Vérifier aussi le pare-feu réseau OVH si activé. Installer Certbot et son module Nginx conformément à la distribution, puis cibler le seul nom choisi. Le plugin installe le certificat et la redirection après émission.

```bash
sudo ufw allow 443/tcp
sudo apt-get update
sudo apt-get install certbot python3-certbot-nginx
sudo certbot --nginx -d "$DOMAIN" --redirect
sudo nginx -t
sudo systemctl enable --now certbot.timer
sudo certbot renew --dry-run
```

Dans ~/oliveconnect/.env, définir CORS_ALLOWED_ORIGINS à https:// suivi du domaine. Appliquer depuis ~/oliveconnect avec `sudo docker compose up -d --no-build --wait backend`. Les URL frontend sont relatives. Aucun rebuild React pour ce changement. Vérifier la redirection avec `curl -I "http://$DOMAIN/connexion"`, le certificat et la santé avec `curl -fsS "https://$DOMAIN/api/health"`, puis connexion et carte dans le navigateur. Le JWT est conservé en mémoire et transmis dans Authorization. Contrôler aussi les réponses de Pikpok.

Pour retirer le routage OliveConnect, désactiver uniquement son propre lien sites-enabled après contrôle du chemin, tester Nginx et recharger. Conserver les certificats et les volumes.
