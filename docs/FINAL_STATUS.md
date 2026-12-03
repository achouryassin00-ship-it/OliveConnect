# État final vérifié le 3 décembre 2026

**Base de l’audit** · `origin/main` au commit `aad30cf`. Les PR GitHub 1 à 9 sont fusionnées. La copie de travail J07 était propre. Les résultats ci-dessous proviennent de l’exécution J10. Le dossier maître demande une démonstration locale du circuit complet et une distinction explicite entre données persistées et maquettes.

## Audit fonctionnel

Le statut porte sur le parcours indiqué. La colonne « Problèmes » précise les fonctions accessibles seulement par API et les conditions d’utilisation.

| Fonctionnalité | Frontend | Backend | MongoDB | Tests | Statut réel | Problèmes |
| --- | --- | --- | --- | --- | --- | --- |
| Authentification, inscription, rôles | Connexion, inscription agriculteur, orientation par rôle | JWT, BCrypt, contrôles Spring Security | users | 6 rôles connectés, inscription et permissions | Fonctionnelle | JWT en mémoire, reconnexion après actualisation |
| Gestion des utilisateurs | Profil de session | Consultation propriétaire/admin, service de désactivation protégé | users | JUnit comptes et dernier admin | Partielle | Écran général de gestion absent |
| Vergers | J10 liste et création avec coordonnées manuelles | CRUD, droits et validation géographique | vergers, parcelles, varietes, index 2dsphere | E2E création et JUnit géospatial | Fonctionnelle pour créer et consulter | Édition et gestion des parcelles accessibles par API |
| Demandes de récolte | Déclaration, suivi, historique, annulation, approbation J10 | Machine à états, idempotence, contrôles propriétaire/version | recoltes | Vitest, JUnit, Edge | Fonctionnelle | Référence de demande nécessaire pour la retrouver en planification |
| Alertes de maturité | Liste et traitement | Détection planifiée, filtrage, traitement | alertes, scheduler_locks | JUnit concurrence, traitement dans Edge | Fonctionnelle | Signalements libres et notifications externes absents du parcours |
| Planification | J10 approbation, choix chef, affectation, brouillon, confirmation | Créneaux, validation des chevauchements et capacités | tournees, recoltes | JUnit et parcours Edge | Fonctionnelle pour le scénario nominal | Formulaire de création limité à une demande par tournée ; modification des affectations via API |
| Ressources humaines et matérielles | Sélection multiple en planification | CRUD, suppression logique, calendrier | ressources, tournees | JUnit et affectation Edge | Partielle | Écran autonome du parc simulé ; le responsable logistique peut confirmer un brouillon depuis le navigateur |
| Suivi terrain | Liste du chef, détail, démarrage, interruption et clôture | Affectation et version vérifiées | tournees.operations | JUnit et Edge à 360 px | Fonctionnelle | Reprise après interruption et synchronisation hors ligne absentes |
| Quantités collectées | Saisie du total et historique | Positivité, capacité, version, unicité par collecte | tournees.operations | 400, 409, double envoi, relecture MongoDB | Fonctionnelle | Un total définitif par récolte dans sa tournée |
| Carte interactive | Aperçu fictif de Sfax | Coordonnées des vergers disponibles | GeoJSON dans vergers | Navigation démo et index Geo | Simulée | Carte interactive des vergers réels absente |
| Réception au pressoir | Choix de tournée et pressoir, réception | Capacité, idempotence, rapprochement | receptions, pressoirs, recoltes | JUnit et Edge | Fonctionnelle | En cas de tournée interrompue, réception limitée aux collectes déclarées |
| Pesées, correction, qualité | Saisie, correction avec motif, évaluation | Validation, contrôle d’accès, journal et version | pesees, receptions, recoltes | JUnit et Edge, relecture de PESEE | Fonctionnelle | Conserver les poids initial, corrigé et déclaré séparément pendant la démo |
| Dashboard et statistiques | Vue générale connectée | Agrégations par période Africa/Tunis | recoltes, tournees, receptions, pesees, alertes | JUnit totaux, Edge | Fonctionnelle pour la vue générale | Écran Statistiques avancées simulé |
| Import des données simulées | API multipart et dépôt de fichiers | Parseur JSON/CSV, journal SHA-256, scheduler | import_jobs et collections métier | JUnit ; import réel puis réimport via Nginx | Fonctionnelle via API | Formulaire d’import absent |
| Administration | Maquette clairement signalée | Import admin et consultation de comptes | users, import_jobs | Refus 403 agriculteur et import admin | Partielle | Console d’administration connectée absente |
| Déploiement et sauvegardes | SPA servie par Nginx | Compose, proxy, contrôle /api/health | Volume persistant, archive/restauration | 3 services healthy, smoke, redémarrage et restauration | Fonctionnelle en environnement local | Production HTTPS et restauration de sinistre sur un autre hôte non exercées |

## Parcours et résultats

L’inscription, la création du verger, la demande, l’approbation, les affectations, la planification, le suivi chef et la pesée ont été déclenchés depuis les formulaires dans Edge. Les lectures API et MongoDB ont servi à contrôler les résultats. La collecte initialement estimée à **1 000 kg** a donné **950 kg** sur le terrain, **940 kg** à la première pesée et **960 kg** après correction tracée. Le grade **VIERGE** et le traitement de l’alerte ont été confirmés par le serveur.

| Vérification | Résultat J10 |
| --- | --- |
| Maven verify, compilation et packaging JDK 25 | 147 tests réussis, 0 échec, 0 erreur, 0 ignoré |
| Frontend TypeScript, ESLint, build de production connecté | Réussis. Build également exécuté dans l’image Docker |
| Vitest | 30 réussis |
| Playwright démo et réponses HTTP contrôlées, Edge | 16 réussis ; formulaires, conflits, panne réseau, navigation et affichage à 320 px |
| Playwright avec Spring Boot et MongoDB isolé | 3 réussis ; parcours agriculteur, scénario J10 complet et protections terrain |
| Lecture MongoDB indépendante après arrêt du processus QA | Tournée T-J10-LIVE TERMINEE, quantité 950, récolte PESEE, poids corrigé 960 |
| Connexions sur la démo personnelle | Les 6 rôles ont reçu un JWT ; écran de connexion HTTP 200, ping MongoDB UP |
| Compose et Nginx | Configuration valide, images construites, 3 services healthy ; smoke 11/11 |
| Import et redémarrage Docker | Premier CSV SUCCES (+2 variétés), deuxième DOUBLON_IGNORE (+0) ; même identifiant d’import après redémarrage MongoDB et Spring Boot |
| Sauvegarde et restauration dans une base temporaire vide | 60 documents restaurés, 0 erreur, comptages concordants sur 15 collections |
| HTTPS public, charge de production, bascule replica set | Non exécutés ; déploiement local HTTP et MongoDB standalone |

Un premier test Maven a révélé que le banc d’essai utilisait directement le seeder. Les profils dev et test disposent désormais de ce composant, avec exclusion de prod. Le premier redémarrage simultané Docker a produit un HTTP 502 malgré un backend sain. Le proxy résout désormais le nom du service via le DNS Docker, et la sonde Nginx vérifie aussi l’API. Le second redémarrage et la lecture de l’import ont réussi.

Captures du scénario réel du 3 décembre · [Tournée terminée à 360 px](proofs/j10-terrain.png) · [Dashboard après pesée corrigée](proofs/j10-dashboard.png).

## Sécurité et limites

Les endpoints métiers exigent une authentification. Les tests vérifient les rôles, l’isolation des agriculteurs, les versions concurrentes et le refus des doubles écritures. Le sélecteur de chefs expose l’identifiant et le nom des chefs actifs aux responsables autorisés. Dans la révision auditée, le contrôle des fichiers suivis et des signatures usuelles de clés privées et jetons n’a signalé aucun résultat. Le dépôt contient des valeurs de développement documentées. En production, fournir des secrets distincts et configurer TLS. Cette vérification couvre le snapshot audité.

Pour la soutenance, utiliser une base locale dédiée, garder les références de la demande et de la tournée, puis afficher côte à côte l’historique terrain, la pesée corrigée et la vue générale. Le [guide de test](TESTING_GUIDE.md) contient les commandes, les comptes et la requête de relecture.
