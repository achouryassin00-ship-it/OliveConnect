# J07 — Suivre les tournées et saisir les kilogrammes sur mobile

**Branche** `feat/j07-field-operations` vers `main`. Base vérifiée au commit `785aed6`.

## Changements

- Le chef connecté voit ses tournées, créneaux, ressources, vergers et demandes dans le parcours mobile.
- L’API contrôle l’affectation et la version. Le statut, la quantité par demande et l’historique terrain sont persistés dans la tournée.
- Le chef démarre, interrompt ou termine selon la machine à états J06. Une clôture incomplète, une quantité invalide et une saisie répétée sont refusées.
- Le calendrier de ressource filtre les tournées visibles au chef. Les contrats de planification et de demande de collecte sont conservés.

## Vérifications

102 tests JUnit, 30 tests Vitest, 16 parcours Playwright locaux, deux parcours réels sur MongoDB. TypeScript, lint et builds démo/connecté réussis. Vérification mobile à 360 px sur le scénario de collecte avec relecture de trois événements après clôture.

## Essai en revue

Sur une base de développement neuve et en mode API, se connecter avec `chef@oliveconnect.tn`. Ouvrir T-001, démarrer, saisir la quantité de REC-SFX-002, puis terminer. Revenir sur la tournée après reconnexion pour relire l’historique.

La déclaration représente le total définitif récolté pour la demande. Une saisie hors ligne demande une relecture après reconnexion. Les pesées et le rapprochement des livraisons relèvent du J08. [Passation et commandes](../HANDOFF.md)
