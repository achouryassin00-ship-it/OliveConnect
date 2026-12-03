# J10 — Intégration finale et démonstration de la coopérative

Base `main@aad30cf`, branche `feat/j10-final-integration`. Les formulaires React permettent d’inscrire un agriculteur, créer un verger, déposer une demande, l’approuver, affecter le chef et les ressources, puis planifier la tournée. Le scénario navigateur suit ensuite cette même demande jusqu’à la pesée corrigée et aux indicateurs.

Le lanceur local isole la campagne de démonstration sur MongoDB. Le profil prod exclut le seed. Le contrôle de santé Nginx vérifie la chaîne API et le proxy résout à nouveau le nom de Spring Boot après redémarrage.

**Validation** · 147 JUnit, 30 Vitest, 16 Playwright contrôlés, 3 Playwright sur MongoDB, smoke Docker 11/11. Vérification des six rôles, de l’import rejoué, du redémarrage et de la restauration de 60 documents.

**Essai en revue** · Suivre le [guide de test](TESTING_GUIDE.md) et comparer les valeurs terrain, pesée initiale et correction. Le [statut final](FINAL_STATUS.md) recense les fonctions partielles et les maquettes.
