# Tester OliveConnect sur Windows

## Démarrage local

Exécuter les commandes depuis la racine du dépôt dans PowerShell. Prévoir Python 3, Node ≥ 22.12, npm, JDK ≥ 21 et un serveur MongoDB accessible sur la boucle locale. Versions vérifiées en J10 : JDK 25, Maven Wrapper 3.9.6, Node 24.11.1, npm 11.6.2 et MongoDB local 9.0.2. Compose utilise MongoDB 7.

```powershell
Get-Service MongoDB
# Si le service Windows est arrêté, depuis une console administrateur :
Start-Service MongoDB
```

Adapter JAVA_HOME au JDK installé. Le Maven Wrapper est fourni dans le dépôt.

```powershell
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-25.0.1.8-hotspot'
Push-Location backend
.\mvnw.cmd -B -ntp package
Pop-Location
Push-Location frontend
npm.cmd ci
Pop-Location
python deployment/scripts/demo-local.py
```

Le lanceur démarre Spring Boot en profil `dev` sur `127.0.0.1:8086`, attend le ping MongoDB puis lance React sur `127.0.0.1:5176`. Vite transmet `/api` au backend. Le CORS autorise cette origine. Le secret JWT est généré pour le processus. Ouvrir [la connexion locale](http://127.0.0.1:5176/connexion). Le [contrôle de santé](http://127.0.0.1:8086/api/health) doit indiquer `UP` pour le service et MongoDB.

## Comptes de démonstration

Le lanceur utilise **OliveDemo10!** sur une base locale neuve. Chaque compte a été authentifié sur le serveur. Le profil `prod` exclut le seeder, y compris si `SEED_ENABLED` est activé.

| Rôle | Compte | Point d’entrée |
| --- | --- | --- |
| Agriculteur | ali.benmbarek@sfax.tn | Collectes et Vergers |
| Responsable collecte | collecte@oliveconnect.tn | Planification, approbation et affectations |
| Responsable logistique | logistique@oliveconnect.tn | Planification des brouillons déjà affectés |
| Chef d’équipe | chef@oliveconnect.tn | Mes tournées |
| Responsable pressoir | pressoir@oliveconnect.tn | Pressoir |
| Administrateur | admin@oliveconnect.tn | Planification, indicateurs et API d’import |

Une actualisation demande une nouvelle connexion. Pour repartir avec un jeu vierge, arrêter le lanceur et exécuter `python deployment/scripts/demo-local.py oliveconnect_demo_seance2`. Choisir un nom neuf à chaque répétition. Le lanceur accepte uniquement des noms de démonstration et contacte MongoDB sur `127.0.0.1`. Les jeux précédents restent consultables.

## Démonstration de bout en bout

1. Depuis **Inscription**, créer un compte agriculteur ou se connecter avec Ali. Dans **Vergers**, consulter un verger existant ou créer `DEMO-01`, « Verger de la soutenance », surface 4 ha, latitude 34,8 et longitude 10,7. Utiliser un code neuf si le verger existe.
2. Dans **Collectes → Nouvelle demande**, choisir le verger, une date future libre et **1 000 kg** estimés. Envoyer et relever la référence `REC-…`.
3. Se connecter comme **responsable collecte**. Dans **Planification**, retrouver cette référence et l’approuver. Elle devient disponible dans « Affecter les ressources ».
4. Choisir la collecte validée, un code unique et un créneau libre de quatre heures en heure de Tunis. Choisir le chef, un ouvrier, un tracteur et une benne disponible de capacité suffisante. Créer le brouillon puis cliquer sur **Planifier**. Un chevauchement ou une capacité insuffisante empêche la planification.
5. Se connecter comme **chef**. Ouvrir la tournée par son code, démarrer, enregistrer **950 kg**, puis terminer. L’historique affiche trois événements. Se reconnecter pour relire la valeur.
6. Se connecter comme **responsable pressoir**. Choisir la tournée et un pressoir ouvert avec assez de capacité. Confirmer la réception. La demande passe à `LIVREE`. Peser le lot à **940 kg**. La demande passe à `PESEE`.
7. Pour démontrer la traçabilité, corriger la pesée à **960 kg** avec le motif « Ajustement tare benne » puis saisir le grade `VIERGE` et l’acidité 0,8 %. L’historique conserve la correction.
8. Ouvrir **Vue générale** et comparer le total net avant et après le scénario. Sur la même période, ce lot ajoute **960 kg nets** après correction. Le terrain conserve **950 kg**. Dans **Alertes terrain**, traiter une alerte ouverte et relire son statut.

La page `/demo/collectes` est une démonstration en mémoire. La carte, les statistiques avancées et les écrans autonomes Ressources et Administration restent identifiés comme démonstrations. Les données réelles de ces domaines se consultent dans Planification, Vue générale ou via les API documentées.

## Preuve MongoDB

Ouvrir MongoDB Compass ou `mongosh mongodb://127.0.0.1:27017/oliveconnect_demo_j10`. Adapter le nom si le lanceur utilise une autre séance. Remplacer les codes ci-dessous par ceux saisis.

```javascript
const tournee = db.tournees.findOne({code: "T-DEMO-01"})
tournee.operations
db.recoltes.find({_id: {$in: tournee.recolteIds.map(id => ObjectId(id))}},
                 {reference: 1, statut: 1, quantiteEstimeeKg: 1})
db.receptions.find({tourneeId: tournee._id.toString()})
db.pesees.find({recolteId: {$in: tournee.recolteIds}},
               {poidsInitialKg: 1, poidsNetKg: 1, corrections: 1, qualite: 1})
db.pesees.getIndexes()
```

Redémarrer le lanceur avec le même nom de base, se reconnecter et relire les mêmes identifiants. Les scénarios Playwright utilisent une autre base, de préfixe `oliveconnect_j05_qa_`, dont le nom est imprimé au démarrage.

## Docker, sauvegarde et arrêt

Compose démarre trois services. Le port MongoDB demeure interne à Docker et le frontend Nginx relaie `/api`. Voir [le déploiement](DEPLOYMENT.md) pour les variables obligatoires. Sur cette machine, la vérification J10 dispose du fichier local ignoré `tmp/j10-compose.env` avec son propre volume et le port 8180. Sur un autre poste, partir de `.env.example`, générer un JWT et un mot de passe MongoDB propres, sélectionner `dev` et le seed pour une démonstration, puis fixer `FRONTEND_BIND=127.0.0.1` et `FRONTEND_PORT=8180`.

```powershell
docker compose --env-file tmp/j10-compose.env -p olivej10 up -d --build --wait
docker compose --env-file tmp/j10-compose.env -p olivej10 ps
docker compose --env-file tmp/j10-compose.env -p olivej10 stop
```

Le site Docker est accessible à `http://127.0.0.1:8180/connexion` lorsqu’il est démarré. Le volume Docker et la base MongoDB du service Windows sont indépendants. Pour arrêter une session locale lancée au premier plan, appuyer sur **Ctrl+C** dans le terminal du lanceur. Le service MongoDB Windows reste disponible. Les procédures de sauvegarde et de restauration figurent dans [BACKUP.md](BACKUP.md).

## Tests et dépannage

```powershell
Push-Location backend
.\mvnw.cmd -B -ntp verify
Pop-Location
Push-Location frontend
npm.cmd run typecheck
npm.cmd run lint
npm.cmd test
$env:VITE_API_ENABLED='true'
npm.cmd run build
npm.cmd run test:e2e
python scripts/verify-live.py
Pop-Location
```

- **Port occupé** · Le lanceur préserve le processus en place. Essayer l’URL de connexion, puis vérifier avec `Get-NetTCPConnection -State Listen -LocalPort 5176,8086`. Les tests utilisent 5173, 5174 et 8085.
- **Erreur Java « release 21 »** · Vérifier `JAVA_HOME` et `backend\mvnw.cmd -v`. Le Java présent dans le PATH peut être plus ancien.
- **Santé 503** · Contrôler le service MongoDB et le port 27017. Dans Docker, consulter `docker compose logs backend mongodb` sur le projet utilisé.
- **Connexion refusée** · Vérifier le profil, le compte et la base. Un seed idempotent préserve le mot de passe des comptes existants. Une base de démonstration neuve permet de recommencer.
- **Données fictives** · Vérifier la bannière de la page, `VITE_API_ENABLED=true` au lancement ou au build et la cible du proxy. Le lanceur configure ces valeurs.
- **Erreur 409** · Relire la fiche. Pour une tournée, vérifier le créneau, la version, les ressources et la capacité. Pour une pesée déjà validée, utiliser la correction tracée.
- **Échec de Playwright sous Windows** · Le projet utilise le canal Microsoft Edge. Fermer les serveurs de test restés sur leurs ports et vérifier la présence d’Edge et du JAR packagé.
