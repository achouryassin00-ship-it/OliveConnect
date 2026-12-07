# Sécurité du VPS partagé

La production utilise le profil prod, le seeder est exclu et le compte olive_app a readWrite sur la seule base oliveconnect. Le compte root Mongo sert à l'initialisation et à l'administration. L'accès Docker confère des privilèges élevés. Réserver le répertoire de livraison, les secrets et Docker aux opérateurs. Garder les secrets hors des sorties Compose et des journaux. Changer le JWT invalide les sessions. Pour changer un mot de passe Mongo existant, modifier le compte Mongo puis synchroniser .env pendant une fenêtre de maintenance. Les variables d'initialisation concernent le premier démarrage.

UFW conserve SSH sur TCP 22 ainsi que les ports Pikpok 80 et 8080. OliveConnect reste sur 127.0.0.1:8181. Vérifier les publications Docker avec docker compose ps et ss -ltn. Spring et Mongo n'ont aucun port publié. Nginx borne les corps à 10 Mio. Les accès du conteneur journalisent méthode, statut, durée et date. Le backend limite les journaux via Logback et Docker effectue une rotation de ses journaux. Le JWT expire après une heure sur le VPS.

## Recette

Contrôler /connexion, les assets, /api/health et les en-têtes. Le endpoint /api/auth/me demande un JWT. Prévoir sur des comptes synthétiques une connexion valide et invalide, un JWT altéré, une requête sans jeton, puis un endpoint administrateur avec un agriculteur. Vérifier inscription, verger et collecte, affectations, tournée, terrain, réception, pesée, carte et dashboard en environnement de recette avec les six rôles. Les scénarios et prérequis sont dans TESTING_GUIDE.md. Le seed de démonstration reste réservé aux profils dev/test. Une coupure volontaire de Mongo et les tests de reprise nécessitent une fenêtre dédiée.

## WAF différé

L'image Nginx standard sert le déploiement initial. Contrôler `nginx -V` et la liste de modules avant tout changement. Pour une expérimentation séparée, tester une image officielle OWASP ModSecurity CRS pour Nginx avec connecteur embarqué, figer le tag et le digest, relever la version CRS effectivement chargée et la consommation mémoire sous charge. Avec 3,7 Gio partagés et aucun swap, valider la marge pendant les imports avant toute mise en service. [Images officielles](https://github.com/coreruleset/modsecurity-crs-docker)

Placer le candidat sur un port de boucle locale de recette, avec SecRuleEngine DetectionOnly et des données synthétiques. Désactiver les journaux d'audit détaillés tant que la rédaction des secrets n'a pas été vérifiée. Pour la recette, enregistrer seulement identifiant de règle, horodatage, statut et identifiant de transaction. Tester login, inscription, collecte, CSV, JSON, carte, dashboard et authentification. Examiner les faux positifs par route et paramètre. Revenir au proxy éprouvé en retirant le routage de recette. Le blocage demande des tests réussis et un accord explicite.
