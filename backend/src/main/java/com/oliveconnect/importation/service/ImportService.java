package com.oliveconnect.importation.service;

import com.oliveconnect.entity.Parcelle;
import com.oliveconnect.entity.Pressoir;
import com.oliveconnect.entity.Ressource;
import com.oliveconnect.entity.SourcePosition;
import com.oliveconnect.entity.StatutPressoir;
import com.oliveconnect.entity.StatutRessource;
import com.oliveconnect.entity.StatutTournee;
import com.oliveconnect.entity.TypeRessource;
import com.oliveconnect.entity.User;
import com.oliveconnect.entity.Variete;
import com.oliveconnect.entity.Verger;
import com.oliveconnect.exception.BusinessConflictException;
import com.oliveconnect.exception.ResourceNotFoundException;
import com.oliveconnect.exception.ValidationException;
import com.oliveconnect.importation.entity.ImportErreur;
import com.oliveconnect.importation.entity.ImportJob;
import com.oliveconnect.importation.entity.ImportStatut;
import com.oliveconnect.importation.entity.ImportType;
import com.oliveconnect.importation.entity.MeteoReleve;
import com.oliveconnect.importation.entity.ReleveMaturite;
import com.oliveconnect.importation.parser.ImportFileParser;
import com.oliveconnect.importation.parser.ParsedRow;
import com.oliveconnect.importation.parser.StructuralImportException;
import com.oliveconnect.importation.repository.ImportJobRepository;
import com.oliveconnect.importation.repository.MeteoReleveRepository;
import com.oliveconnect.importation.repository.ReleveMaturiteRepository;
import com.oliveconnect.repository.ParcelleRepository;
import com.oliveconnect.repository.PressoirRepository;
import com.oliveconnect.repository.RessourceRepository;
import com.oliveconnect.repository.TourneeRepository;
import com.oliveconnect.repository.UserRepository;
import com.oliveconnect.repository.VarieteRepository;
import com.oliveconnect.repository.VergerRepository;
import com.oliveconnect.service.VergerUsageChecker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
public class ImportService {

    private static final Logger log = LoggerFactory.getLogger(ImportService.class);
    private static final List<ImportStatut> BLOCKING_DUPLICATE_STATUSES =
            List.of(ImportStatut.EN_COURS, ImportStatut.SUCCES, ImportStatut.PARTIEL);

    private final ImportJobRepository importJobRepository;
    private final ImportLockService importLockService;
    private final ImportFileParser parser;
    private final VarieteRepository varieteRepository;
    private final VergerRepository vergerRepository;
    private final ParcelleRepository parcelleRepository;
    private final UserRepository userRepository;
    private final RessourceRepository ressourceRepository;
    private final TourneeRepository tourneeRepository;
    private final PressoirRepository pressoirRepository;
    private final ReleveMaturiteRepository releveMaturiteRepository;
    private final MeteoReleveRepository meteoReleveRepository;
    private final VergerUsageChecker vergerUsageChecker;
    private final MongoTemplate mongoTemplate;

    private final int maxErreursRapport;
    private final double minLat;
    private final double maxLat;
    private final double minLng;
    private final double maxLng;

    public ImportService(
            ImportJobRepository importJobRepository,
            ImportLockService importLockService,
            ImportFileParser parser,
            VarieteRepository varieteRepository,
            VergerRepository vergerRepository,
            ParcelleRepository parcelleRepository,
            UserRepository userRepository,
            RessourceRepository ressourceRepository,
            TourneeRepository tourneeRepository,
            PressoirRepository pressoirRepository,
            ReleveMaturiteRepository releveMaturiteRepository,
            MeteoReleveRepository meteoReleveRepository,
            VergerUsageChecker vergerUsageChecker,
            MongoTemplate mongoTemplate,
            @Value("${oliveconnect.import.max-erreurs-rapport:200}") int maxErreursRapport,
            @Value("${oliveconnect.geo.sfax.min-lat:34.30}") double minLat,
            @Value("${oliveconnect.geo.sfax.max-lat:35.40}") double maxLat,
            @Value("${oliveconnect.geo.sfax.min-lng:9.80}") double minLng,
            @Value("${oliveconnect.geo.sfax.max-lng:11.20}") double maxLng) {
        this.importJobRepository = importJobRepository;
        this.importLockService = importLockService;
        this.parser = parser;
        this.varieteRepository = varieteRepository;
        this.vergerRepository = vergerRepository;
        this.parcelleRepository = parcelleRepository;
        this.userRepository = userRepository;
        this.ressourceRepository = ressourceRepository;
        this.tourneeRepository = tourneeRepository;
        this.pressoirRepository = pressoirRepository;
        this.releveMaturiteRepository = releveMaturiteRepository;
        this.meteoReleveRepository = meteoReleveRepository;
        this.vergerUsageChecker = vergerUsageChecker;
        this.mongoTemplate = mongoTemplate;
        this.maxErreursRapport = maxErreursRapport;
        this.minLat = minLat;
        this.maxLat = maxLat;
        this.minLng = minLng;
        this.maxLng = maxLng;
    }

    public ImportJob executeImport(String filename, String rawType, byte[] rawContent, String declencheur, String acteurId) {
        ImportType type = ImportType.fromStringOrFilename(rawType, filename);
        if (type == null) {
            throw new ValidationException("Type d'import inconnu ou nom de fichier non conforme (<type>_AAAAMMJJ-HHmm.csv|json).");
        }

        String sha256 = computeSha256(rawContent != null ? rawContent : new byte[0]);
        Optional<ImportJob> existing = importJobRepository.findFirstBySha256AndStatutIn(sha256, BLOCKING_DUPLICATE_STATUSES);
        if (existing.isPresent()) {
            ImportJob duplicate = new ImportJob();
            duplicate.setNomFichier(filename);
            duplicate.setType(type);
            duplicate.setSha256(sha256);
            duplicate.setStatut(ImportStatut.DOUBLON_IGNORE);
            duplicate.setDebutUtc(Instant.now());
            duplicate.setFinUtc(Instant.now());
            duplicate.setDeclencheur(declencheur);
            duplicate.setActeurId(acteurId);
            duplicate.setMessage("Fichier déjà importé (job " + existing.get().getId() + ").");
            log.info("Import ignoré (doublon SHA-256) : fichier={}, type={}", filename, type);
            return importJobRepository.save(duplicate);
        }

        String lockOwner = importLockService.tryAcquire();
        if (lockOwner == null) {
            throw new BusinessConflictException("Un autre import est déjà en cours d'exécution.");
        }

        ImportJob job = new ImportJob();
        job.setNomFichier(filename);
        job.setType(type);
        job.setSha256(sha256);
        job.setStatut(ImportStatut.EN_COURS);
        job.setDebutUtc(Instant.now());
        job.setDeclencheur(declencheur);
        job.setActeurId(acteurId);
        job = importJobRepository.save(job);

        log.info("Démarrage import id={} fichier={} type={} declencheur={}", job.getId(), filename, type, declencheur);
        try {
            List<ParsedRow> rows = parser.parse(filename, rawContent);
            job.setTotalLues(rows.size());
            processRows(type, rows, job);
            if (job.getTotalRejetees() == 0) {
                job.setStatut(ImportStatut.SUCCES);
            } else if (job.getTotalCreees() + job.getTotalMisesAJour() > 0) {
                job.setStatut(ImportStatut.PARTIEL);
            } else {
                job.setStatut(ImportStatut.ECHEC);
            }
        } catch (StructuralImportException ex) {
            job.setStatut(ImportStatut.ECHEC);
            job.setMessage(ex.getMessage());
            recordError(job, ex.getLineNumber(), "_structure", ex.getMessage());
            log.warn("Échec structurel import id={} fichier={} ligne={} : {}", job.getId(), filename, ex.getLineNumber(), ex.getMessage());
        } catch (Exception ex) {
            job.setStatut(ImportStatut.ECHEC);
            job.setMessage("Erreur technique lors de l'import : " + ex.getMessage());
            recordError(job, 1, "_system", ex.getMessage());
            log.error("Erreur technique import id={} fichier={}", job.getId(), filename, ex);
        } finally {
            job.setFinUtc(Instant.now());
            job = importJobRepository.save(job);
            importLockService.release(lockOwner);
            log.info("Fin import id={} statut={} lues={} creees={} maj={} rejetees={}",
                    job.getId(), job.getStatut(), job.getTotalLues(), job.getTotalCreees(), job.getTotalMisesAJour(), job.getTotalRejetees());
        }
        return job;
    }

    public Page<ImportJob> listJobs(Pageable pageable) {
        return importJobRepository.findAllByOrderByDebutUtcDesc(pageable);
    }

    public ImportJob getJob(String id) {
        return importJobRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Rapport d'import introuvable."));
    }

    private void processRows(ImportType type, List<ParsedRow> rows, ImportJob job) {
        for (ParsedRow row : rows) {
            try {
                boolean created = switch (type) {
                    case VARIETES -> upsertVariete(row);
                    case VERGERS -> upsertVerger(row);
                    case PARCELLES -> upsertParcelle(row);
                    case RESSOURCES -> upsertRessource(row);
                    case PRESSOIRS -> upsertPressoir(row);
                    case RELEVES_MATURITE -> upsertReleveMaturite(row);
                    case METEO -> upsertMeteo(row);
                    case CAPACITE_PRESSOIRS -> updateCapacitePressoir(row);
                };
                if (created) {
                    job.setTotalCreees(job.getTotalCreees() + 1);
                } else {
                    job.setTotalMisesAJour(job.getTotalMisesAJour() + 1);
                }
            } catch (RowImportException ex) {
                job.setTotalRejetees(job.getTotalRejetees() + 1);
                recordError(job, row.lineNumber(), ex.field, ex.getMessage());
            } catch (Exception ex) {
                job.setTotalRejetees(job.getTotalRejetees() + 1);
                recordError(job, row.lineNumber(), "_ligne", ex.getMessage());
            }
        }
    }

    private boolean upsertVariete(ParsedRow row) {
        String code = requireNonBlank(row, "code").toUpperCase(Locale.ROOT);
        String nom = requireNonBlank(row, "nom");
        Double seuil = requireDouble(row, "seuilMaturite");
        if (seuil < 0.0 || seuil > 1.0) {
            throw new RowImportException("seuilMaturite", "Le seuil de maturité doit être compris entre 0.0 et 1.0.");
        }
        Double rendement = requireDouble(row, "rendementMoyenTHa");
        if (rendement <= 0) {
            throw new RowImportException("rendementMoyenTHa", "Le rendement moyen doit être strictement positif.");
        }
        boolean actif = ImportFileParser.parseBoolean(row, "actif", true);

        Optional<Variete> existingOpt = varieteRepository.findByCode(code);
        Variete variete = existingOpt.orElseGet(Variete::new);
        variete.setCode(code);
        variete.setNom(nom);
        variete.setSeuilMaturite(seuil);
        variete.setRendementMoyenTHa(rendement);
        variete.setActif(actif);
        varieteRepository.save(variete);
        return existingOpt.isEmpty();
    }

    private boolean upsertVerger(ParsedRow row) {
        String code = requireNonBlank(row, "code").toUpperCase(Locale.ROOT);
        String nom = requireNonBlank(row, "nom");
        String email = requireNonBlank(row, "proprietaireEmail").toLowerCase(Locale.ROOT);
        User owner = userRepository.findByEmail(email)
                .orElseThrow(() -> new RowImportException("proprietaireEmail", "Propriétaire introuvable : " + email));

        Double longitude = requireDouble(row, "longitude");
        Double latitude = requireDouble(row, "latitude");
        validateCoordinates(latitude, longitude);

        Double surfaceHa = requireDouble(row, "surfaceHa");
        if (surfaceHa <= 0 || surfaceHa > 1000.0) {
            throw new RowImportException("surfaceHa", "La surface doit être comprise entre 0 et 1000 ha.");
        }

        Optional<Verger> existingOpt = vergerRepository.findByCode(code);
        if (existingOpt.isPresent()) {
            Verger existing = existingOpt.get();
            if (existing.getSurfaceHa() != null && Math.abs(surfaceHa - existing.getSurfaceHa()) > 1e-6
                    && vergerUsageChecker.isInUse(existing.getId())) {
                throw new RowImportException("surfaceHa", "Verger utilisé par une récolte active (VER-12).");
            }
            double sumParcelles = parcelleRepository.findByVergerIdAndActifTrue(existing.getId()).stream()
                    .mapToDouble(Parcelle::getSurfaceHa)
                    .sum();
            if (surfaceHa < sumParcelles) {
                throw new RowImportException("surfaceHa", "Surface inférieure au cumul des parcelles actives (" + sumParcelles + " ha).");
            }
        }

        Verger verger = existingOpt.orElseGet(Verger::new);
        verger.setCode(code);
        verger.setNom(nom);
        verger.setProprietaireId(owner.getId());
        verger.setCommune(row.fields().get("commune"));
        verger.setLocalisation(new GeoJsonPoint(longitude, latitude));
        verger.setPrecisionGpsMetres(parseOptionalDouble(row, "precisionGpsMetres"));
        SourcePosition sourcePos = row.fields().get("sourcePosition") != null
                ? parseEnum(row, "sourcePosition", SourcePosition.class)
                : SourcePosition.MANUEL;
        verger.setSourcePosition(sourcePos);
        verger.setSurfaceHa(surfaceHa);
        verger.setNombreArbres(parseOptionalInt(row, "nombreArbres"));
        verger.setAnneePlantation(parseOptionalInt(row, "anneePlantation"));
        verger.setActif(ImportFileParser.parseBoolean(row, "actif", true));
        vergerRepository.save(verger);
        return existingOpt.isEmpty();
    }

    private boolean upsertParcelle(ParsedRow row) {
        String vergerCode = requireNonBlank(row, "vergerCode").toUpperCase(Locale.ROOT);
        String nom = requireNonBlank(row, "nom");
        String varieteCode = requireNonBlank(row, "varieteCode").toUpperCase(Locale.ROOT);
        Double surfaceHa = requireDouble(row, "surfaceHa");
        if (surfaceHa <= 0) {
            throw new RowImportException("surfaceHa", "La surface de la parcelle doit être strictement positive.");
        }

        Verger verger = vergerRepository.findByCode(vergerCode)
                .orElseThrow(() -> new RowImportException("vergerCode", "Verger introuvable : " + vergerCode));
        Variete variete = varieteRepository.findByCode(varieteCode)
                .filter(Variete::isActif)
                .orElseThrow(() -> new RowImportException("varieteCode", "Variété introuvable ou inactive : " + varieteCode));

        Optional<Parcelle> existingOpt = parcelleRepository.findByVergerIdAndNom(verger.getId(), nom);
        String excludeId = existingOpt.map(Parcelle::getId).orElse(null);
        double otherSum = parcelleRepository.findByVergerIdAndActifTrue(verger.getId()).stream()
                .filter(p -> excludeId == null || !excludeId.equals(p.getId()))
                .mapToDouble(Parcelle::getSurfaceHa)
                .sum();
        if (otherSum + surfaceHa > verger.getSurfaceHa()) {
            throw new RowImportException("surfaceHa", "Cumul des parcelles supérieur à la surface du verger.");
        }

        Parcelle parcelle = existingOpt.orElseGet(Parcelle::new);
        parcelle.setVergerId(verger.getId());
        parcelle.setNom(nom);
        parcelle.setVarieteId(variete.getId());
        parcelle.setSurfaceHa(surfaceHa);
        parcelle.setActif(ImportFileParser.parseBoolean(row, "actif", true));
        parcelleRepository.save(parcelle);
        return existingOpt.isEmpty();
    }

    private boolean upsertRessource(ParsedRow row) {
        String code = requireNonBlank(row, "code").toUpperCase(Locale.ROOT);
        TypeRessource type = parseEnum(row, "type", TypeRessource.class);
        String libelle = requireNonBlank(row, "libelle");
        StatutRessource statut = row.fields().get("statut") != null
                ? parseEnum(row, "statut", StatutRessource.class)
                : StatutRessource.DISPONIBLE;
        Double capaciteKg = parseOptionalDouble(row, "capaciteKg");
        if (type == TypeRessource.BENNE && (capaciteKg == null || capaciteKg <= 0)) {
            throw new RowImportException("capaciteKg", "La capacité en kg est obligatoire et > 0 pour une benne.");
        }

        Optional<Ressource> existingOpt = ressourceRepository.findByCode(code);
        if (existingOpt.isPresent() && (statut == StatutRessource.HORS_SERVICE || statut == StatutRessource.MAINTENANCE)) {
            Ressource existing = existingOpt.get();
            List<StatutTournee> activeStatuses = List.of(StatutTournee.PLANIFIEE, StatutTournee.EN_COURS);
            boolean inUse = switch (existing.getType()) {
                case TRACTEUR -> !tourneeRepository.findByActifTrueAndStatutInAndTracteurIdsIn(activeStatuses, List.of(existing.getId())).isEmpty();
                case BENNE -> !tourneeRepository.findByActifTrueAndStatutInAndBenneIdsIn(activeStatuses, List.of(existing.getId())).isEmpty();
                case OUVRIER -> !tourneeRepository.findByActifTrueAndStatutInAndOuvrierIdsIn(activeStatuses, List.of(existing.getId())).isEmpty();
            };
            if (inUse) {
                throw new RowImportException("statut", "Ressource affectée à une tournée active (TOU-10 / IMP-11).");
            }
        }

        Ressource ressource = existingOpt.orElseGet(Ressource::new);
        ressource.setCode(code);
        ressource.setType(type);
        ressource.setLibelle(libelle);
        ressource.setStatut(statut);
        ressource.setCapaciteKg(capaciteKg);
        ressource.setActif(ImportFileParser.parseBoolean(row, "actif", true));
        ressourceRepository.save(ressource);
        return existingOpt.isEmpty();
    }

    private boolean upsertPressoir(ParsedRow row) {
        String code = requireNonBlank(row, "code").toUpperCase(Locale.ROOT);
        String nom = requireNonBlank(row, "nom");
        Double capaciteTotaleKg = requireDouble(row, "capaciteTotaleKg");
        if (capaciteTotaleKg <= 0) {
            throw new RowImportException("capaciteTotaleKg", "La capacité totale doit être strictement positive.");
        }
        Double longitude = requireDouble(row, "longitude");
        Double latitude = requireDouble(row, "latitude");
        validateCoordinates(latitude, longitude);
        StatutPressoir statut = row.fields().get("statut") != null
                ? parseEnum(row, "statut", StatutPressoir.class)
                : StatutPressoir.OUVERT;

        Optional<Pressoir> existingOpt = pressoirRepository.findByCode(code);
        if (existingOpt.isPresent()) {
            Pressoir existing = existingOpt.get();
            double utilisee = existing.getCapaciteUtiliseeKg() != null ? existing.getCapaciteUtiliseeKg() : 0.0;
            if (capaciteTotaleKg < utilisee) {
                throw new RowImportException("capaciteTotaleKg",
                        "La capacité totale (" + capaciteTotaleKg + " kg) ne peut pas descendre sous la capacité déjà utilisée (" + utilisee + " kg) (IMP-11).");
            }
        }

        Pressoir pressoir = existingOpt.orElseGet(Pressoir::new);
        pressoir.setCode(code);
        pressoir.setNom(nom);
        pressoir.setCommune(row.fields().get("commune"));
        pressoir.setLocalisation(new GeoJsonPoint(longitude, latitude));
        pressoir.setCapaciteTotaleKg(capaciteTotaleKg);
        if (pressoir.getCapaciteUtiliseeKg() == null) {
            pressoir.setCapaciteUtiliseeKg(0.0);
        }
        pressoir.setStatut(statut);
        pressoir.setActif(ImportFileParser.parseBoolean(row, "actif", true));
        pressoirRepository.save(pressoir);
        return existingOpt.isEmpty();
    }

    private boolean upsertReleveMaturite(ParsedRow row) {
        String vergerCode = requireNonBlank(row, "vergerCode").toUpperCase(Locale.ROOT);
        String parcelleNom = requireNonBlank(row, "parcelleNom");
        String source = requireNonBlank(row, "source");
        Instant horodatage = parseInstantField(row, "horodatage");
        Double indice = requireDouble(row, "indiceMaturite");
        if (indice < 0.0 || indice > 1.0) {
            throw new RowImportException("indiceMaturite", "Indice de maturité hors plage [0.0, 1.0] (IMP-04).");
        }

        Verger verger = vergerRepository.findByCode(vergerCode)
                .orElseThrow(() -> new RowImportException("vergerCode", "Verger introuvable : " + vergerCode));
        Parcelle parcelle = parcelleRepository.findByVergerIdAndNom(verger.getId(), parcelleNom)
                .orElseThrow(() -> new RowImportException("parcelleNom", "Parcelle introuvable dans le verger " + vergerCode + " : " + parcelleNom));

        Optional<ReleveMaturite> existingOpt = releveMaturiteRepository
                .findByParcelleIdAndHorodatageAndSource(parcelle.getId(), horodatage, source);
        ReleveMaturite releve = existingOpt.orElseGet(ReleveMaturite::new);
        releve.setParcelleId(parcelle.getId());
        releve.setVergerId(verger.getId());
        releve.setIndiceMaturite(indice);
        releve.setHorodatage(horodatage);
        releve.setSource(source);
        releveMaturiteRepository.save(releve);

        // IMP-07 : mise à jour conditionnelle atomique sur l'horodatage — ne jamais écraser un relevé plus récent
        Query query = new Query(new Criteria().andOperator(
                Criteria.where("_id").is(parcelle.getId()),
                new Criteria().orOperator(
                        Criteria.where("dateReleveMaturite").is(null),
                        Criteria.where("dateReleveMaturite").lt(horodatage)
                )
        ));
        Update update = new Update()
                .set("indiceMaturite", indice)
                .set("dateReleveMaturite", horodatage);
        mongoTemplate.updateFirst(query, update, Parcelle.class);

        return existingOpt.isEmpty();
    }

    private boolean upsertMeteo(ParsedRow row) {
        String zone = requireNonBlank(row, "zone");
        Instant horodatage = parseInstantField(row, "horodatage");

        Double temp = parseOptionalDouble(row, "temperatureC");
        if (temp != null && (temp < -20.0 || temp > 60.0)) {
            throw new RowImportException("temperatureC", "Température aberrante (plage [-20, 60] °C) (IMP-14).");
        }
        Double humidite = parseOptionalDouble(row, "humiditePct");
        if (humidite != null && (humidite < 0.0 || humidite > 100.0)) {
            throw new RowImportException("humiditePct", "Humidité hors plage [0, 100] % (IMP-14).");
        }
        Double pluie = parseOptionalDouble(row, "pluieMm");
        if (pluie != null && (pluie < 0.0 || pluie > 500.0)) {
            throw new RowImportException("pluieMm", "Pluviométrie aberrante (plage [0, 500] mm) (IMP-14).");
        }
        Double vent = parseOptionalDouble(row, "ventKmh");
        if (vent != null && (vent < 0.0 || vent > 250.0)) {
            throw new RowImportException("ventKmh", "Vitesse du vent aberrante (plage [0, 250] km/h) (IMP-14).");
        }

        Optional<MeteoReleve> existingOpt = meteoReleveRepository.findByZoneAndHorodatage(zone, horodatage);
        MeteoReleve meteo = existingOpt.orElseGet(MeteoReleve::new);
        meteo.setZone(zone);
        meteo.setHorodatage(horodatage);
        meteo.setTemperatureC(temp);
        meteo.setHumiditePct(humidite);
        meteo.setPluieMm(pluie);
        meteo.setVentKmh(vent);
        meteoReleveRepository.save(meteo);
        return existingOpt.isEmpty();
    }

    private boolean updateCapacitePressoir(ParsedRow row) {
        String code = requireNonBlank(row, "pressoirCode").toUpperCase(Locale.ROOT);
        Instant horodatage = parseInstantField(row, "horodatage");
        Double capaciteTotaleKg = requireDouble(row, "capaciteTotaleKg");
        if (capaciteTotaleKg <= 0) {
            throw new RowImportException("capaciteTotaleKg", "La capacité totale doit être strictement positive.");
        }

        Pressoir pressoir = pressoirRepository.findByCode(code)
                .orElseThrow(() -> new RowImportException("pressoirCode", "Pressoir introuvable : " + code));

        double utilisee = pressoir.getCapaciteUtiliseeKg() != null ? pressoir.getCapaciteUtiliseeKg() : 0.0;
        if (capaciteTotaleKg < utilisee) {
            throw new RowImportException("capaciteTotaleKg",
                    "Capacité (" + capaciteTotaleKg + " kg) inférieure à la charge déjà acceptée (" + utilisee + " kg) (IMP-11).");
        }

        StatutPressoir statut = row.fields().get("statut") != null
                ? parseEnum(row, "statut", StatutPressoir.class)
                : pressoir.getStatut();

        // IMP-07 : ne pas écraser si le pressoir a été mis à jour plus récemment
        if (pressoir.getUpdatedAt() != null && horodatage.isBefore(pressoir.getUpdatedAt())) {
            return false;
        }
        pressoir.setCapaciteTotaleKg(capaciteTotaleKg);
        pressoir.setStatut(statut);
        pressoirRepository.save(pressoir);
        return false;
    }

    private void validateCoordinates(double lat, double lng) {
        if (lat < -90.0 || lat > 90.0 || lng < -180.0 || lng > 180.0) {
            throw new RowImportException("localisation", "Coordonnées GPS hors bornes mondiales.");
        }
        if (lat < minLat || lat > maxLat || lng < minLng || lng > maxLng) {
            throw new RowImportException("localisation", "Coordonnées GPS hors zone Sfax.");
        }
    }

    private String requireNonBlank(ParsedRow row, String field) {
        String val = row.fields().get(field);
        if (val == null || val.isBlank()) {
            throw new RowImportException(field, "Champ obligatoire manquant : " + field);
        }
        return val.trim();
    }

    private Double requireDouble(ParsedRow row, String field) {
        String raw = requireNonBlank(row, field);
        try {
            return ImportFileParser.parseDouble(row, field);
        } catch (NumberFormatException ex) {
            throw new RowImportException(field, "Valeur numérique invalide pour " + field + " : " + raw);
        }
    }

    private Double parseOptionalDouble(ParsedRow row, String field) {
        try {
            return ImportFileParser.parseDouble(row, field);
        } catch (NumberFormatException ex) {
            throw new RowImportException(field, "Valeur numérique invalide pour " + field);
        }
    }

    private Integer parseOptionalInt(ParsedRow row, String field) {
        try {
            return ImportFileParser.parseInteger(row, field);
        } catch (NumberFormatException ex) {
            throw new RowImportException(field, "Valeur entière invalide pour " + field);
        }
    }

    private Instant parseInstantField(ParsedRow row, String field) {
        String raw = requireNonBlank(row, field);
        try {
            return ImportFileParser.parseIsoInstant(raw);
        } catch (IllegalArgumentException ex) {
            throw new RowImportException(field, ex.getMessage());
        }
    }

    private <E extends Enum<E>> E parseEnum(ParsedRow row, String field, Class<E> enumType) {
        String raw = requireNonBlank(row, field).toUpperCase(Locale.ROOT);
        try {
            return Enum.valueOf(enumType, raw);
        } catch (IllegalArgumentException ex) {
            throw new RowImportException(field, "Valeur invalide pour " + field + " : " + raw);
        }
    }

    private void recordError(ImportJob job, int line, String field, String motif) {
        job.setTotalErreurs(job.getTotalErreurs() + 1);
        if (job.getErreurs().size() < maxErreursRapport) {
            job.getErreurs().add(new ImportErreur(line, field, motif));
        }
    }

    private String computeSha256(byte[] content) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(content);
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            return HexFormat.of().formatHex("fallback".getBytes(StandardCharsets.UTF_8));
        }
    }

    private static final class RowImportException extends RuntimeException {
        private final String field;

        private RowImportException(String field, String message) {
            super(message);
            this.field = field;
        }
    }
}
