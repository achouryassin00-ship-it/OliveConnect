# OliveConnect — comprendre le backend avant un oral de Spring

## Première leçon à donner à l’étudiant

OliveConnect suit les olives depuis la demande de collecte d’un agriculteur jusqu’à la pesée au pressoir. Le navigateur envoie des requêtes HTTP. Le backend Java 21, construit avec Maven et Spring Boot 3.3.5, applique les règles métier et conserve les données dans MongoDB.

Commencer dans **backend/src/main/java/com/oliveconnect/OliveConnectApplication.java**. La JVM appelle `main`. Cette méthode appelle `SpringApplication.run(OliveConnectApplication.class, args)`. Spring Boot prépare le contexte de l’application et démarre le serveur web. La classe se trouve dans le package parent `com.oliveconnect` : grâce à `@SpringBootApplication`, Spring recherche par défaut les composants dans ce package et ses sous-packages. `@EnableScheduling` active l’exécution des méthodes planifiées. Le démarrage rend l’application disponible ; la création d’une collecte intervient ensuite, lorsqu’une requête arrive.

## Lire les dossiers dans cet ordre

| Emplacement dans backend | Rôle dans ce projet | Exemple à ouvrir |
| --- | --- | --- |
| pom.xml | Déclare versions, dépendances et construction Maven. | Rechercher java.version et spring-boot-starter-data-mongodb. |
| src/main/resources | Configure l’application, les profils et les journaux. | application.yml, application-dev.yml, application-prod.yml |
| java/com/oliveconnect/config sous src/main | Configure des composants transversaux, des index MongoDB et des données initiales. | MongoIndexConfig, DataSeeder |
| security | Identifie la personne qui appelle l’API et applique les contrôles d’accès. | SecurityConfig, JwtAuthenticationFilter, JwtService, SecurityService |
| controller | Associe une adresse HTTP à une méthode Java et construit la réponse HTTP. | RecolteController.createRecolte |
| dto | Définit les données que l’API accepte ou renvoie. | RecolteRequestDTO, RecolteResponseDTO, AlerteResponseDTO |
| service | Décide si l’opération est autorisée par les règles métier et coordonne les lectures et écritures. | RecolteService.createRecolte |
| entity | Représente les objets du domaine, leurs états et les documents persistés. | Recolte, Verger, StatutRecolte |
| repository | Déclare les interfaces utilisées pour accéder aux collections MongoDB. Spring Data fournit leur implémentation au démarrage. | RecolteRepository, VergerRepository |
| exception | Centralise les erreurs métier et leur traduction en réponses HTTP. | BusinessConflictException, GlobalExceptionHandler |
| importation | Module organisé par fonctionnalité, avec ses propres controller, parser, service, entity et repository. | ImportController, ImportFileParser, ImportService |
| src/test | Contient les tests Java et leur configuration. | RecolteControllerTest, RecolteServiceTest, RecolteMongoIntegrationTest |

Les noms courts de packages dans le tableau se trouvent sous `backend/src/main/java/com/oliveconnect/`. L’arborescence exacte des fichiers figure plus bas.

## Une demande qui traverse le backend

1. Un agriculteur connecté envoie `POST /api/recoltes` avec notamment `vergerId`, `dateSouhaitee` et `quantiteEstimeeKg`.
2. Dans `RecolteController.createRecolte`, `@PreAuthorize` exige le rôle AGRICULTEUR. `@RequestBody` fait convertir le JSON en `RecolteRequestDTO` et `@Valid` déclenche les validations déclarées. Le constructeur du contrôleur a reçu son `RecolteService` de Spring.
3. Dans `RecolteService.createRecolte`, le service récupère l’identité courante et cherche le verger avec `vergerRepository.findById`. Il vérifie le propriétaire, l’activité du verger et les champs métier. Un verger appartenant à un autre agriculteur provoque une réponse 404 pour préserver la confidentialité.
4. Le service construit une `Recolte` au statut `DEMANDEE` et initialise son historique. **L’insertion exacte est** `Recolte saved = recolteRepository.insert(recolte);`. Le résultat est converti en `RecolteResponseDTO`.
5. Le contrôleur répond **201 Created** et fournit l’adresse de la nouvelle ressource dans l’en-tête Location. Si la même opération est reconnue grâce à la clé d’idempotence, il peut répondre **200 OK** avec le résultat existant. Une autre demande active pour le même verger à la même date peut provoquer un conflit **409**.

**Question d’oral** : « Pourquoi vérifier à la fois le rôle et le propriétaire ? » Réponse attendue : le rôle autorise un agriculteur à utiliser cette opération ; la vérification du propriétaire limite l’opération à son propre verger.

## Les autres fichiers ouverts dans l’IDE

- **ImportController.uploadImport** reçoit un fichier multipart sur `POST /api/admin/imports`. La classe exige le rôle ADMINISTRATEUR. Elle transmet le nom, les octets, le type éventuel et l’identité courante à `ImportService.executeImport`. Le contrôleur choisit ensuite le statut HTTP en fonction du résultat.
- **ImportFileParser.parse** reçoit un nom de fichier et des octets et produit une liste de `ParsedRow`. Pour expliquer un import, suivre séparément la lecture du fichier, les décisions prises par le service et la persistance du résultat. Chercher dans le contrôleur le cas `DOUBLON_IGNORE`, qui renvoie 200.
- **AlerteController** expose la liste des alertes, leur traitement et le déclenchement de la vérification de maturité. Partir de `listAlertes` puis suivre son appel au service.
- **AlerteResponseDTO** est un record Java. Sa méthode statique `fromEntity(Alerte a)` construit la représentation renvoyée au client. Comparer les champs de l’entité et ceux du record.
- **BusinessConflictException** signale une opération incompatible avec l’état métier. `GlobalExceptionHandler.handleBusinessConflict` la transforme en réponse HTTP 409 avec le code `RESOURCE_CONFLICT`. Pour en voir un exemple concret, revenir à la vérification des demandes actives dans `RecolteService`.

## Comment réviser avec les tests

Dans `RecolteControllerTest`, ouvrir `testCreateAndIdempotentReplay`. Lire successivement les données préparées, la requête envoyée et les assertions. Puis ouvrir `testCreateRecolteForbiddenForStaff` pour expliquer pourquoi une personne connectée peut quand même recevoir un refus. Comparer ces tests avec `RecolteMongoIntegrationTest` pour voir ce qui est réellement vérifié à chaque niveau.

## Consigne à ChatGPT

Je débute et mon professeur va ouvrir mon IDE demain. Suis les chemins et les méthodes de ce dossier. Commence uniquement par OliveConnectApplication.java. Montre-moi ses quelques lignes, explique qui appelle main, ce que fait SpringApplication.run et pourquoi les deux annotations sont là. Pose-moi ensuite UNE question et attends ma réponse. Quand j’ai compris, passe à RecolteController puis suis la création décrite ci-dessus. À chaque étape, dis-moi quel fichier ouvrir, quelle ligne chercher et quelle phrase je peux dire au professeur. Si une classe te manque, demande-la-moi par son chemin exact. Garde les imports, les alertes et les tests pour les leçons suivantes.


## Arborescence des fichiers du backend

```text
backend/
  .dockerignore
  .mvn/
    wrapper/
      maven-wrapper.jar
      maven-wrapper.properties
  Dockerfile
  README.md
  mvnw
  mvnw.cmd
  pom.xml
  src/
    main/
      java/
        com/
          oliveconnect/
            OliveConnectApplication.java
            config/
              DataSeeder.java
              MongoConfig.java
              MongoIndexConfig.java
            controller/
              AlerteController.java
              AuthController.java
              DashboardController.java
              HealthController.java
              PressoirController.java
              RecolteController.java
              RessourceController.java
              TerrainController.java
              TourneeController.java
              UserController.java
              VarieteController.java
              VergerController.java
            dto/
              AlerteResponseDTO.java
              AlerteTraitementRequestDTO.java
              AuthResponse.java
              CalendrierRessourceDTO.java
              DashboardIndicateursDTO.java
              ErrorResponse.java
              HistoriqueStatutDTO.java
              LoginRequest.java
              OrientationPressoirDTO.java
              PageResponse.java
              ParcelleRequestDTO.java
              ParcelleResponseDTO.java
              PeseeCorrectionRequestDTO.java
              PeseeRequestDTO.java
              PeseeResponseDTO.java
              PressoirHistoriqueItemDTO.java
              PressoirResponseDTO.java
              QualiteRequestDTO.java
              ReceptionRequestDTO.java
              ReceptionResponseDTO.java
              RecolteRequestDTO.java
              RecolteResponseDTO.java
              RecolteTransitionRequestDTO.java
              RegisterRequest.java
              RessourceRequestDTO.java
              RessourceResponseDTO.java
              TourneeActionDTO.java
              TourneeAffectationDTO.java
              TourneeEligibleDTO.java
              TourneeRequestDTO.java
              TourneeResponseDTO.java
              UserDTO.java
              VarieteResponseDTO.java
              VergerRequestDTO.java
              VergerResponseDTO.java
            entity/
              Alerte.java
              CategorieAlerte.java
              CorrectionPesee.java
              EvaluationQualite.java
              GradeQualite.java
              HistoriqueStatutRecolte.java
              LigneReception.java
              NiveauEcart.java
              OperationTerrain.java
              Parcelle.java
              Pesee.java
              Pressoir.java
              ReceptionPressoir.java
              Recolte.java
              Ressource.java
              Role.java
              SchedulerLock.java
              SeveriteAlerte.java
              SourcePosition.java
              StatutAlerte.java
              StatutPressoir.java
              StatutReception.java
              StatutRecolte.java
              StatutRessource.java
              StatutTournee.java
              Tournee.java
              TypeRessource.java
              User.java
              Variete.java
              Verger.java
            exception/
              AccountDisabledException.java
              BusinessConflictException.java
              DuplicateEmailException.java
              GlobalExceptionHandler.java
              ResourceNotFoundException.java
              ValidationException.java
            importation/
              controller/
                ImportController.java
              entity/
                ImportErreur.java
                ImportJob.java
                ImportStatut.java
                ImportType.java
                MeteoReleve.java
                ReleveMaturite.java
              parser/
                CsvSanitizer.java
                ImportFileParser.java
                ParsedRow.java
                StructuralImportException.java
              repository/
                ImportJobRepository.java
                MeteoReleveRepository.java
                ReleveMaturiteRepository.java
              service/
                ImportLockService.java
                ImportScheduler.java
                ImportService.java
            repository/
              AlerteRepository.java
              ParcelleRepository.java
              PeseeRepository.java
              PressoirRepository.java
              ReceptionPressoirRepository.java
              RecolteRepository.java
              RessourceRepository.java
              TourneeRepository.java
              UserRepository.java
              VarieteRepository.java
              VergerRepository.java
            security/
              CustomUserDetails.java
              CustomUserDetailsService.java
              JwtAuthenticationFilter.java
              JwtService.java
              SecurityConfig.java
              SecurityService.java
            service/
              AuthService.java
              DashboardService.java
              DefaultVergerUsageChecker.java
              MaturiteAlertService.java
              PressoirService.java
              RecolteService.java
              RecolteVergerUsageChecker.java
              RessourceService.java
              TerrainService.java
              TourneeService.java
              UserService.java
              VarieteService.java
              VergerService.java
              VergerUsageChecker.java
      resources/
        application-dev.yml
        application-prod.yml
        application.yml
        logback-spring.xml
    test/
      java/
        com/
          oliveconnect/
            AuthServiceTest.java
            DashboardAndMaturiteIntegrationTest.java
            MongoIndexAndGeoIntegrationTest.java
            P0BusinessRulesTest.java
            P0PressoirAndDashboardTest.java
            P0SecurityAndAccountTest.java
            PressoirIntegrationTest.java
            RecolteMongoIntegrationTest.java
            RecolteServiceTest.java
            TerrainIntegrationTest.java
            TourneeRessourceIntegrationTest.java
            VergerBusinessRulesTest.java
            controller/
              AuthControllerTest.java
              DashboardAndAlerteControllerTest.java
              HealthControllerTest.java
              PressoirControllerTest.java
              RecolteControllerTest.java
              RessourceControllerTest.java
              TourneeControllerTest.java
              UserControllerSecurityTest.java
              VarieteControllerTest.java
              VergerControllerTest.java
            importation/
              ImportFileParserTest.java
              ImportationIntegrationTest.java
            security/
              JwtServiceTest.java
            service/
              RessourceServiceTest.java
              TourneeServiceTest.java
              UserServiceTest.java
      resources/
        application-test.yml
        mockito-extensions/
          org.mockito.plugins.MockMaker
```
