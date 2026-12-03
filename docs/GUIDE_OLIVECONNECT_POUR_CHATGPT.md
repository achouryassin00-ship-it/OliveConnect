# Comprendre OliveConnect, du verger au pressoir

Guide du site local au **3 décembre 2026**, préparé pour une personne qui découvre le projet. L’adresse à ouvrir sur le PC où OliveConnect est installé est **http://127.0.0.1:8181**. ChatGPT peut expliquer le projet à partir de ce document seul.

## À quoi sert OliveConnect ?

OliveConnect aide une coopérative oléicole de la région de Sfax à organiser la récolte. Un agriculteur annonce combien de kilos d’olives il pense pouvoir livrer. La coopérative réserve une équipe et du matériel. Le chef d’équipe déclare la quantité effectivement récoltée. À l’arrivée, le pressoir réceptionne et pèse le lot. La coopérative peut alors comparer la prévision, la déclaration du terrain et la mesure du pressoir.

Un **verger** est une exploitation plantée d’oliviers. Une **parcelle** est une partie du verger, associée à une variété. Une **demande de collecte** concerne une récolte à organiser. La **tournée** regroupe les informations nécessaires au déplacement de l’équipe. La **réception** enregistre l’arrivée des olives au pressoir. La **pesée** enregistre le poids mesuré.

## Les pages du site

Les chemins ci-dessous s’ajoutent à l’adresse locale. Les actions disponibles dépendent du compte connecté.

| Page | Ce qu’on peut y faire ou y voir |
| --- | --- |
| Accueil et vue générale · `/` et `/dashboard` | L’accueil ouvre le tableau de bord. La vue connectée présente notamment les kilos déclarés sur le terrain, les kilos nets pesés, les réceptions et l’occupation des pressoirs. Les indicateurs dépendent de la période consultée. |
| Inscription · `/inscription` | Créer un compte agriculteur. Les comptes du personnel sont préparés séparément. |
| Connexion · `/connexion` | Entrer son e-mail et son mot de passe. Le site ouvre ensuite l’espace de travail correspondant au rôle. Une actualisation complète de la page demande une nouvelle connexion. |
| Vergers · `/vergers` | Consulter les vergers accessibles. Un agriculteur peut enregistrer un verger avec son code, son nom, sa surface et ses coordonnées. La gestion détaillée des parcelles passe par l’API. |
| Carte des vergers · `/carte` | Explorer un fond OpenStreetMap avec Leaflet. Choisir un verger dans la liste pour zoomer dessus ou cliquer sur son marqueur pour lire le nom, le code, la commune et la surface. Le fond nécessite Internet. Les marqueurs utilisent les coordonnées de la base locale, qui contient des exemples. |
| Collectes · `/collectes` | Pour l’agriculteur, retrouver une demande, ouvrir son historique et suivre son statut. Depuis `/collectes/nouvelle`, choisir un verger, une date souhaitée et une quantité estimée. Une demande urgente peut comporter un motif. |
| Planification · `/planification` | Le responsable collecte approuve une demande, choisit un chef, un créneau, des ouvriers, un tracteur et une benne. Il crée un brouillon puis confirme la tournée. Le formulaire prend une demande à la fois. Le responsable logistique peut confirmer un brouillon déjà affecté. |
| Tournées et suivi terrain · `/tournees` et `/tournees/:id` | Le chef ouvre une tournée qui lui est affectée, la démarre, saisit les kilos récoltés et la termine ou l’interrompt. Le détail conserve l’historique des opérations. |
| Pressoir · `/pressoir` | Sélectionner une tournée éligible et un pressoir, confirmer la réception, peser le lot et évaluer sa qualité. Une correction de poids conserve la valeur initiale et son motif. |
| Alertes terrain · `/alertes` | Consulter et traiter les alertes enregistrées. Par exemple, une parcelle dont l’indice de maturité atteint le seuil de sa variété peut attirer l’attention du responsable. |
| Ressources · `/ressources` | L’écran autonome présente des exemples de personnel et de matériel. Pour utiliser les ressources enregistrées en base et les affecter à une tournée, ouvrir **Planification**. |
| Statistiques avancées · `/statistiques` | Cet écran présente des exemples. Les indicateurs calculés à partir des opérations enregistrées sont dans **Vue générale**. |
| Administration · `/administration` | Cette page est une maquette. Le rôle administrateur existe et l’API contrôle ses droits. L’écran général de gestion des utilisateurs reste à développer. |
| Aide · `/aide` | Retrouver les étapes du parcours coopératif et les liens vers les écrans correspondants. |
| Collectes de démonstration · `/demo/collectes` | Explorer le formulaire avec des données en mémoire. Pour suivre une demande enregistrée dans MongoDB, utiliser **Collectes**. |

## Quel compte utiliser pour comprendre chaque métier ?

| Rôle | Compte d’exemple local | Première chose à essayer |
| --- | --- | --- |
| Agriculteur | `ali.benmbarek@sfax.tn` | Ouvrir la carte, choisir l’un de ses quatre vergers, puis retrouver ses demandes dans Collectes. |
| Responsable collecte | `collecte@oliveconnect.tn` | Retrouver une demande par sa référence dans Planification. |
| Responsable logistique | `logistique@oliveconnect.tn` | Examiner les moyens affectés à un brouillon de tournée. |
| Chef d’équipe | `chef@oliveconnect.tn` | Ouvrir le détail d’une tournée et lire les opérations terrain. |
| Responsable pressoir | `pressoir@oliveconnect.tn` | Ouvrir une réception puis consulter la pesée et la qualité de son lot. |
| Administrateur | `admin@oliveconnect.tn` | Ouvrir la vue générale pour suivre les volumes et l’occupation des pressoirs. |

## Un exemple suivi du début à la fin

Le scénario suivant a été joué dans Edge pendant les tests J10, sur une base de test dédiée.

1. L’agriculteur s’inscrit, crée un verger et demande une collecte de **1 000 kg**. Ce poids est une estimation. La demande reçoit une référence.
2. Le responsable collecte approuve la demande, affecte le chef et le matériel, puis confirme la tournée. L’équipe dispose désormais d’un créneau pour se rendre au verger.
3. Le chef démarre la tournée, saisit **950 kg** récoltés et la termine. Cette quantité reste dans l’historique terrain.
4. Le responsable pressoir réceptionne le lot. La collecte passe à `LIVREE`. La première pesée donne **940 kg** et le statut devient `PESEE`.
5. Le responsable corrige le poids à **960 kg** avec le motif « Ajustement tare benne », puis saisit le grade **VIERGE**. Le tableau de bord comptabilise 960 kg nets pour ce lot. On peut toujours relire les 950 kg déclarés et les 940 kg de la première pesée.

Pour refaire le parcours sur le site personnel, conserver **la référence de collecte** et **le code de tournée** au moment de leur création. Ils permettent de retrouver la même opération après chaque changement de compte.

## Où vont les données ?

Le navigateur affiche l’application React. Quand une personne confirme une action, le serveur web Nginx transmet la requête à l’API Spring Boot. Celle-ci vérifie la session, le rôle et les règles métier, puis enregistre le résultat dans MongoDB. Par exemple, une demande se trouve dans `recoltes`, les saisies du chef dans les opérations de `tournees`, et les poids dans `pesees`. Ces liens permettent au tableau de bord de rapprocher les étapes.

Après le peuplement du site personnel sur le port **8181**, le comptage MongoDB a donné **14 comptes, 23 vergers, 43 parcelles, 4 variétés, 39 demandes de collecte, 14 tournées, 20 ressources, 3 pressoirs, 6 réceptions, 5 pesées et 20 alertes**. L’API du tableau de bord a alors renvoyé **3 575 kg nets pesés**. Ces chiffres constituent une photographie du jeu d’exemple et évoluent avec les opérations.

Les ports **5176** et **8180** mentionnés dans les anciens guides correspondent respectivement au lanceur de démonstration et à l’environnement Docker de vérification J10. Pour retrouver les données ci-dessus et la carte mise à jour, utiliser **8181**.

## Quels tests ont été faits ?

### Sur le site personnel, pendant le peuplement et après la modification de la carte

| Vérification effectuée | Résultat observé |
| --- | --- |
| Disponibilité du site et de la base | La page d’inscription a répondu HTTP 200. Le contrôle `/api/health`, relu pendant la préparation de ce guide, indique `UP` pour le service et MongoDB. |
| Connexion par métier | La connexion puis la lecture de `/api/auth/me` ont confirmé le rôle attendu pour les six comptes du tableau. |
| Écritures métier et relecture | Les demandes, affectations, déclarations terrain, réceptions, pesées et évaluations qualité ont été créées avec l’API. Un comptage indépendant dans MongoDB a confirmé notamment les 39 demandes, 6 réceptions et 5 pesées. |
| Livraison de la nouvelle carte | Compilation de production réussie dans Docker. Après reconstruction, le service web du site est redevenu sain. |
| Carte dans Chrome | Avec le compte collecte, le sélecteur a proposé **22 vergers actifs**. Avec Ali, il en a proposé **4**. Pour chaque compte, le test a sélectionné un verger, vérifié l’ouverture de sa fiche et le chargement d’une image de carte OpenStreetMap. Les **23 vergers** comptés en base comprennent aussi un verger inactif. |

### Campagne automatisée J10, avant la nouvelle carte

Résultats consignés dans le rapport J10 du dépôt. Les tests avec une base dédiée permettent de créer, modifier et relire un lot sans toucher aux données du site personnel.

| Test exécuté | Résultat et portée |
| --- | --- |
| Backend Java · Maven | **147 tests réussis**, aucun échec, aucune erreur et aucun test ignoré. Ils couvrent notamment les droits, les règles de collecte, les affectations et les pesées. |
| Frontend · Vitest, TypeScript et ESLint | **30 tests Vitest réussis**. La vérification des types, le lint et la compilation de production ont réussi pendant J10. |
| Navigateur Edge · démonstration et réponses HTTP contrôlées | **16 tests réussis**, couvrant les formulaires, les conflits, une panne réseau, la navigation et un affichage de 320 pixels de large. |
| Navigateur Edge · API et MongoDB de test | **3 tests réussis** couvrant le parcours agriculteur, les protections du suivi terrain et la chaîne complète jusqu’au pressoir. Après l’arrêt du processus de test, une lecture MongoDB a retrouvé la tournée terminée, les 950 kg terrain, la collecte pesée et le poids corrigé de 960 kg. |
| Docker et Nginx | Les trois services étaient sains et les **11 contrôles de fonctionnement** ont réussi. |
| Import et persistance | Un premier CSV a ajouté deux variétés. Un second envoi identique a été reconnu comme doublon. Après redémarrage de MongoDB et de l’API, l’import avait conservé son identifiant. |
| Sauvegarde et restauration | **60 documents** restaurés dans une base temporaire vide, **0 erreur**, avec des comptages concordants sur **15 collections**. |

La campagne J10 portait sur la version précédente. La vérification spécifique à la nouvelle carte est le test Chrome décrit plus haut. Les essais de charge de production, le HTTPS public et la bascule automatique entre serveurs MongoDB restent hors de la couverture rapportée.

Dans le dépôt, les détails sont conservés dans [le rapport J10](FINAL_STATUS.md) et [le guide de tests](TESTING_GUIDE.md). Deux captures illustrent [la tournée terminée sur mobile](proofs/j10-terrain.png) et [le tableau de bord après correction du poids](proofs/j10-dashboard.png). La description historique de la carte dans le rapport J10 précède son remplacement sur le site personnel.

## Demande à copier dans ChatGPT avec ce fichier

> Explique-moi OliveConnect en français simple, comme si je découvrais une coopérative oléicole. Commence par raconter le trajet d’un lot depuis le verger jusqu’au pressoir. À chaque étape, dis-moi quel compte utiliser, quelle page ouvrir, quoi regarder et ce que l’action change pour la personne suivante. Explique pourquoi les quatre poids de l’exemple sont différents. Ensuite, explique-moi ce que les tests ont vérifié, avec un exemple de test navigateur et un exemple de vérification en base. Précise quelles pages utilisent encore des exemples. Termine par trois questions pour vérifier ma compréhension.
