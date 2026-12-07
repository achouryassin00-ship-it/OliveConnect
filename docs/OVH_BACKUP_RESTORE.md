# Sauvegarder et vérifier MongoDB

Depuis ~/oliveconnect, lancer une sauvegarde dans une période sans écriture métier. Sur ce MongoDB autonome, mongodump n'offre pas de snapshot transactionnel entre collections lors d'écritures concurrentes. La sauvegarde utilise le compte applicatif. Elle contient aussi les comptes et doit rester privée.

```bash
cd ~/oliveconnect
archive=$(sudo bash deployment/scripts/backup.sh)
sudo bash deployment/scripts/verify-restore.sh "$archive"
```

Chaque archive complète gzip est publiée après vérification du flux. Le dossier est en mode 700 et les fichiers en mode 600. Rétention de sept jours après sauvegarde réussie, seuil de 3 Gio disponibles et plafond de 1 Gio par archive. Programmer une sauvegarde par nuit et suivre la date du dernier succès, les erreurs et `df -h`. Réévaluer ces limites à mesure que la base grossit. Le contrôle de restauration lance un Mongo temporaire sans réseau ni montage de production, puis supprime uniquement ce conteneur de test et ses volumes anonymes.

Pour planifier via une tâche de l'opérateur, utiliser un script et une configuration contrôlés par l'administrateur. Exemple de commande quotidienne à 02:15 UTC si le VPS utilise UTC : `15 2 * * * cd /home/ubuntu/oliveconnect && sudo -n bash deployment/scripts/backup.sh | logger -t oliveconnect-backup`. Inspecter aussi les erreurs du planificateur.

## Copie hors site

Générer la clé privée age sur la machine de sauvegarde, y conserver le fichier de clé et transmettre au VPS uniquement le destinataire public. Installer age sur les machines concernées. Sur le VPS, chiffrer avant transfert dans un fichier accessible au compte ubuntu.

```bash
umask 077
read -rp "Destinataire age public : " RECIPIENT
sudo age -r "$RECIPIENT" "$archive" > ~/oliveconnect-backup.age
sha256sum ~/oliveconnect-backup.age
```

Depuis PowerShell, copier avec `scp ubuntu@139.99.171.98:oliveconnect-backup.age .` et comparer `Get-FileHash .\oliveconnect-backup.age`. Vérifier périodiquement le déchiffrement sur un poste privé avec `age -d -i cle-privee.age -o test.archive.gz oliveconnect-backup.age`, puis effectuer une restauration de test. La clé privée reste hors du VPS.

## Restauration opérationnelle

Valider l'archive dans le conteneur temporaire. Comparer les collections, les volumes de données et des enregistrements métier attendus à l'instant de sauvegarde. Préférer une restauration vers une nouvelle base et une bascule après validation. Une restauration sur la base active demande une confirmation explicite, un arrêt des écritures, une sauvegarde de l'état courant et une fenêtre de maintenance. Le script historique restore.sh utilise --drop et cible la base configurée. Le test ci-dessus utilise exclusivement verify-restore.sh.
