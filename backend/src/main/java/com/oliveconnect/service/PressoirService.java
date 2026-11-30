package com.oliveconnect.service;

import com.oliveconnect.dto.*;
import com.oliveconnect.entity.*;
import com.oliveconnect.exception.BusinessConflictException;
import com.oliveconnect.exception.ResourceNotFoundException;
import com.oliveconnect.exception.ValidationException;
import com.oliveconnect.repository.*;
import com.oliveconnect.security.CustomUserDetails;
import com.oliveconnect.security.SecurityService;
import org.bson.Document;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PressoirService {

    public static final ZoneId TUNIS_ZONE = ZoneId.of("Africa/Tunis");
    private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 128;

    private final PressoirRepository pressoirRepository;
    private final ReceptionPressoirRepository receptionRepository;
    private final PeseeRepository peseeRepository;
    private final TourneeRepository tourneeRepository;
    private final RecolteRepository recolteRepository;
    private final VergerRepository vergerRepository;
    private final RessourceRepository ressourceRepository;
    private final UserRepository userRepository;
    private final RecolteService recolteService;
    private final SecurityService securityService;
    private final MongoTemplate mongoTemplate;
    private final Clock clock;

    private final double maxPoidsKg;
    private final double seuilEcartAlertePct;
    private final double seuilEcartJustificationPct;
    private final double seuilEcartCritiquePct;

    public record ReceptionResult(ReceptionResponseDTO reception, boolean idempotentReplay) {
    }

    public record PeseeResult(PeseeResponseDTO pesee, boolean idempotentReplay) {
    }

    @Autowired
    public PressoirService(
            PressoirRepository pressoirRepository,
            ReceptionPressoirRepository receptionRepository,
            PeseeRepository peseeRepository,
            TourneeRepository tourneeRepository,
            RecolteRepository recolteRepository,
            VergerRepository vergerRepository,
            RessourceRepository ressourceRepository,
            UserRepository userRepository,
            RecolteService recolteService,
            SecurityService securityService,
            MongoTemplate mongoTemplate,
            Clock clock,
            @Value("${oliveconnect.pressoir.max-poids-kg:500000.0}") double maxPoidsKg,
            @Value("${oliveconnect.pressoir.seuil-ecart-alerte-pct:5.0}") double seuilEcartAlertePct,
            @Value("${oliveconnect.pressoir.seuil-ecart-justification-pct:10.0}") double seuilEcartJustificationPct,
            @Value("${oliveconnect.pressoir.seuil-ecart-critique-pct:50.0}") double seuilEcartCritiquePct) {
        this.pressoirRepository = pressoirRepository;
        this.receptionRepository = receptionRepository;
        this.peseeRepository = peseeRepository;
        this.tourneeRepository = tourneeRepository;
        this.recolteRepository = recolteRepository;
        this.vergerRepository = vergerRepository;
        this.ressourceRepository = ressourceRepository;
        this.userRepository = userRepository;
        this.recolteService = recolteService;
        this.securityService = securityService;
        this.mongoTemplate = mongoTemplate;
        this.clock = clock;
        this.maxPoidsKg = maxPoidsKg;
        this.seuilEcartAlertePct = seuilEcartAlertePct;
        this.seuilEcartJustificationPct = seuilEcartJustificationPct;
        this.seuilEcartCritiquePct = seuilEcartCritiquePct;
    }

    public List<PressoirResponseDTO> listPressoirs() {
        return pressoirRepository.findByActifTrueOrderByCodeAsc().stream()
                .map(PressoirResponseDTO::fromEntity)
                .toList();
    }

    public List<TourneeEligibleDTO> listTourneesEligibles() {
        Query query = new Query(Criteria.where("actif").is(true)
                .and("statut").in(StatutTournee.TERMINEE, StatutTournee.INTERROMPUE))
                .with(Sort.by(Sort.Order.desc("fin"), Sort.Order.desc("id")));
        List<Tournee> candidates = mongoTemplate.find(query, Tournee.class);

        Set<String> alreadyReceivedIds = receptionRepository.findAll().stream()
                .map(ReceptionPressoir::getTourneeId)
                .collect(Collectors.toSet());

        List<TourneeEligibleDTO> result = new ArrayList<>();
        for (Tournee t : candidates) {
            if (alreadyReceivedIds.contains(t.getId())) {
                continue;
            }
            Map<String, Double> declaredMap = extractDeclaredQuantities(t);
            if (declaredMap.isEmpty()) {
                continue;
            }
            result.add(buildTourneeEligibleDTO(t, declaredMap));
        }
        return result;
    }

    public OrientationPressoirDTO recommanderPressoir(String tourneeId) {
        Tournee tournee = tourneeRepository.findByIdAndActifTrue(tourneeId)
                .orElseThrow(() -> new ResourceNotFoundException("Tournée introuvable."));

        Map<String, Double> declaredMap = extractDeclaredQuantities(tournee);
        if (declaredMap.isEmpty()) {
            throw new BusinessConflictException("Aucune collecte terrain déclarée pour cette tournée.");
        }
        double chargeRequiseKg = round3(declaredMap.values().stream().mapToDouble(Double::doubleValue).sum());

        List<Verger> vergers = recolteRepository.findAllById(declaredMap.keySet()).stream()
                .map(Recolte::getVergerId)
                .filter(Objects::nonNull)
                .distinct()
                .map(vid -> vergerRepository.findById(vid).orElse(null))
                .filter(Objects::nonNull)
                .filter(v -> v.getLocalisation() != null)
                .toList();

        double avgLng = vergers.stream().mapToDouble(v -> v.getLocalisation().getX()).average().orElse(10.76);
        double avgLat = vergers.stream().mapToDouble(v -> v.getLocalisation().getY()).average().orElse(34.74);

        List<Pressoir> pressoirs = pressoirRepository.findByActifTrueAndStatutOrderByCodeAsc(StatutPressoir.OUVERT);
        List<OrientationPressoirDTO.PressoirRecommandation> candidats = pressoirs.stream()
                .map(p -> {
                    double dispo = round3(p.getCapaciteDisponibleKg());
                    double distKm = p.getLocalisation() != null
                            ? round2(haversineKm(avgLat, avgLng, p.getLocalisation().getY(), p.getLocalisation().getX()))
                            : 0.0;
                    boolean ok = dispo >= chargeRequiseKg;
                    double score = ok ? Math.max(0.0, 100.0 - distKm - (p.getCapaciteUtiliseeKg() / Math.max(1.0, p.getCapaciteTotaleKg())) * 20.0) : -1.0;
                    return new OrientationPressoirDTO.PressoirRecommandation(
                            p.getId(), p.getCode(), p.getNom(), p.getCommune(), dispo, distKm, ok, round2(score));
                })
                .sorted(Comparator.comparing(OrientationPressoirDTO.PressoirRecommandation::capaciteSuffisante).reversed()
                        .thenComparing(Comparator.comparingDouble(OrientationPressoirDTO.PressoirRecommandation::score).reversed()))
                .toList();

        OrientationPressoirDTO.PressoirRecommandation recommande = candidats.stream()
                .filter(OrientationPressoirDTO.PressoirRecommandation::capaciteSuffisante)
                .findFirst()
                .orElse(null);

        return new OrientationPressoirDTO(tournee.getId(), tournee.getCode(), chargeRequiseKg, recommande, candidats);
    }

    public ReceptionResult enregistrerReception(ReceptionRequestDTO request, String rawIdempotencyKey) {
        ActorInfo actor = resolveActor();
        String idempotencyKey = normalizeIdempotencyKey(rawIdempotencyKey);

        String pressoirId = trimToEmpty(request.getPressoirId());
        String tourneeId = trimToEmpty(request.getTourneeId());
        String observations = trimNullable(request.getObservations());

        List<String> requestedBennes = deduplicate(request.getBenneIds());
        List<String> requestedRecoltes = deduplicate(request.getRecolteIds());

        String requestHash = computeReceptionHash(pressoirId, tourneeId, requestedBennes, requestedRecoltes, observations);

        if (idempotencyKey != null) {
            Optional<ReceptionPressoir> existingByKey = receptionRepository.findByIdempotencyKey(idempotencyKey);
            if (existingByKey.isPresent()) {
                return handleReceptionIdempotentHit(existingByKey.get(), requestHash);
            }
        }

        Pressoir pressoir = pressoirRepository.findByIdAndActifTrue(pressoirId)
                .orElseThrow(() -> new ResourceNotFoundException("Pressoir introuvable."));
        if (pressoir.getStatut() != StatutPressoir.OUVERT) {
            throw new BusinessConflictException("Le pressoir " + pressoir.getCode() + " n'est pas ouvert (statut : " + pressoir.getStatut() + ").");
        }

        Tournee tournee = tourneeRepository.findByIdAndActifTrue(tourneeId)
                .orElseThrow(() -> new ResourceNotFoundException("Tournée introuvable."));
        if (tournee.getStatut() != StatutTournee.TERMINEE && tournee.getStatut() != StatutTournee.INTERROMPUE) {
            throw new BusinessConflictException(
                    "La tournée " + tournee.getCode() + " doit être TERMINEE ou INTERROMPUE pour être réceptionnée (statut actuel : " + tournee.getStatut() + ")."
            );
        }

        if (receptionRepository.existsByTourneeId(tournee.getId())) {
            if (idempotencyKey != null) {
                Optional<ReceptionPressoir> existingByKey = receptionRepository.findByIdempotencyKey(idempotencyKey);
                if (existingByKey.isPresent()) {
                    return handleReceptionIdempotentHit(existingByKey.get(), requestHash);
                }
            }
            throw new BusinessConflictException("La tournée " + tournee.getCode() + " a déjà été réceptionnée au pressoir.");
        }

        Map<String, Double> declaredByRecolte = extractDeclaredQuantities(tournee);
        if (declaredByRecolte.isEmpty()) {
            throw new BusinessConflictException("Aucune quantité terrain n'a été déclarée sur la tournée " + tournee.getCode() + ".");
        }

        List<String> benneIds = resolveAndValidateBennes(tournee, requestedBennes);
        List<String> selectedRecolteIds = resolveAndValidateRecoltes(tournee, declaredByRecolte, requestedRecoltes);

        Map<String, Recolte> recolteMap = recolteRepository.findAllById(tournee.getRecolteIds()).stream()
                .collect(Collectors.toMap(Recolte::getId, Function.identity(), (a, b) -> a));
        Map<String, Verger> vergerMap = loadVergersForRecoltes(recolteMap.values());

        List<LigneReception> lignes = new ArrayList<>();
        double totalEstime = 0.0;
        double totalDeclare = 0.0;

        for (String recolteId : selectedRecolteIds) {
            Recolte recolte = recolteMap.get(recolteId);
            if (recolte == null) {
                throw new ResourceNotFoundException("Récolte introuvable : " + recolteId);
            }
            double declaredKg = declaredByRecolte.get(recolteId);
            Double estKg = recolte.getQuantiteEstimeeKg();
            if (estKg != null) {
                totalEstime += estKg;
            }
            totalDeclare += declaredKg;
            Verger verger = vergerMap.get(recolte.getVergerId());
            lignes.add(new LigneReception(
                    recolte.getId(),
                    recolte.getReference(),
                    recolte.getVergerId(),
                    verger != null ? verger.getNom() : recolte.getVergerId(),
                    estKg,
                    declaredKg,
                    null
            ));
        }

        totalEstime = round3(totalEstime);
        totalDeclare = round3(totalDeclare);

        Set<String> selectedSet = new HashSet<>(selectedRecolteIds);
        List<String> nonCollecteesIds = tournee.getRecolteIds().stream()
                .filter(id -> !selectedSet.contains(id))
                .toList();
        boolean tourneePartielle = tournee.getStatut() == StatutTournee.INTERROMPUE || !nonCollecteesIds.isEmpty();

        reservePressoirCapacityAtomically(pressoir.getId(), pressoir.getCode(), totalDeclare);

        Instant now = Instant.now(clock);
        ReceptionPressoir reception = new ReceptionPressoir();
        reception.setReference(generateReference("RCP", now));
        reception.setPressoirId(pressoir.getId());
        reception.setPressoirCode(pressoir.getCode());
        reception.setPressoirNom(pressoir.getNom());
        reception.setTourneeId(tournee.getId());
        reception.setTourneeCode(tournee.getCode());
        reception.setBenneIds(benneIds);
        reception.setLignes(lignes);
        reception.setQuantiteEstimeeTotaleKg(totalEstime);
        reception.setQuantiteDeclareeTotaleKg(totalDeclare);
        reception.setQuantiteReserveeKg(totalDeclare);
        reception.setTourneePartielle(tourneePartielle);
        reception.setRecoltesNonCollecteesIds(nonCollecteesIds);
        reception.setStatut(StatutReception.RECEPTIONNEE);
        reception.setIdempotencyKey(idempotencyKey);
        reception.setRequestHash(requestHash);
        reception.setReceptionneParId(actor.id());
        reception.setReceptionneParNom(actor.name());
        reception.setReceptionneParRole(actor.role());
        reception.setHorodatageReception(now);
        reception.setObservations(observations);

        ReceptionPressoir saved;
        try {
            saved = receptionRepository.insert(reception);
        } catch (DuplicateKeyException ex) {
            releasePressoirCapacityAtomically(pressoir.getId(), totalDeclare);
            if (idempotencyKey != null) {
                Optional<ReceptionPressoir> existing = receptionRepository.findByIdempotencyKey(idempotencyKey);
                if (existing.isPresent()) {
                    return handleReceptionIdempotentHit(existing.get(), requestHash);
                }
            }
            throw new BusinessConflictException("La tournée " + tournee.getCode() + " a déjà été réceptionnée.");
        } catch (RuntimeException ex) {
            releasePressoirCapacityAtomically(pressoir.getId(), totalDeclare);
            throw ex;
        }

        // Passage des récoltes collectées à LIVREE et des non-collectées (tournée interrompue) à INTERROMPUE
        for (LigneReception ligne : saved.getLignes()) {
            recolteService.marquerLivreeDepuisReception(
                    ligne.getRecolteId(), saved.getReference(), pressoir.getCode(), tournee.getCode());
        }
        for (String uncollectedId : nonCollecteesIds) {
            recolteService.marquerInterrompueDepuisReception(uncollectedId, saved.getReference(), tournee.getCode());
        }

        return new ReceptionResult(ReceptionResponseDTO.fromEntity(saved), false);
    }

    public PeseeResult enregistrerPesee(String receptionId, PeseeRequestDTO request, String rawIdempotencyKey) {
        ActorInfo actor = resolveActor();
        String idempotencyKey = normalizeIdempotencyKey(rawIdempotencyKey);
        String unite = validateAndNormalizeUnite(request.getUnite());
        double poidsNetKg = validateWeightValue(request.getPoidsNetKg(), "poidsNetKg");
        validateBrutAndTare(request.getPoidsBrutKg(), request.getTareKg(), poidsNetKg);

        String requestedRecolteId = trimNullable(request.getRecolteId());
        String motifEcart = trimNullable(request.getMotifEcart());

        String requestHash = computePeseeHash(
                receptionId, requestedRecolteId, poidsNetKg, unite,
                request.getPoidsBrutKg(), request.getTareKg(), motifEcart, request.isConfirmationEcart());

        if (idempotencyKey != null) {
            Optional<Pesee> existingByKey = peseeRepository.findByIdempotencyKey(idempotencyKey);
            if (existingByKey.isPresent()) {
                return handlePeseeIdempotentHit(existingByKey.get(), requestHash);
            }
        }

        ReceptionPressoir reception = receptionRepository.findById(receptionId)
                .orElseThrow(() -> new ResourceNotFoundException("Réception introuvable."));

        LigneReception targetLine = resolveTargetLine(reception, requestedRecolteId);

        if (peseeRepository.existsByReceptionIdAndRecolteId(reception.getId(), targetLine.getRecolteId())) {
            if (idempotencyKey != null) {
                Optional<Pesee> existingByKey = peseeRepository.findByIdempotencyKey(idempotencyKey);
                if (existingByKey.isPresent()) {
                    return handlePeseeIdempotentHit(existingByKey.get(), requestHash);
                }
            }
            throw new BusinessConflictException(
                    "Une pesée existe déjà pour la récolte " + targetLine.getRecolteReference()
                            + " sur cette réception. Utilisez la correction autorisée."
            );
        }

        DiscrepancyEvaluation discrepancy = evaluateDiscrepancy(
                poidsNetKg,
                targetLine.getQuantiteDeclareeTerrainKg(),
                targetLine.getQuantiteEstimeeKg(),
                motifEcart,
                request.isConfirmationEcart(),
                "motifEcart"
        );

        double reservedForLine = targetLine.getQuantiteDeclareeTerrainKg() != null ? targetLine.getQuantiteDeclareeTerrainKg() : 0.0;
        double capacityDelta = round3(poidsNetKg - reservedForLine);
        adjustPressoirCapacityForDelta(reception.getPressoirId(), reception.getPressoirCode(), capacityDelta);

        Instant now = Instant.now(clock);
        Pesee pesee = new Pesee();
        pesee.setReference(generateReference("PES", now));
        pesee.setReceptionId(reception.getId());
        pesee.setPressoirId(reception.getPressoirId());
        pesee.setPressoirCode(reception.getPressoirCode());
        pesee.setTourneeId(reception.getTourneeId());
        pesee.setTourneeCode(reception.getTourneeCode());
        pesee.setRecolteId(targetLine.getRecolteId());
        pesee.setRecolteReference(targetLine.getRecolteReference());
        pesee.setVergerId(targetLine.getVergerId());
        pesee.setVergerNom(targetLine.getVergerNom());
        pesee.setUnite(unite);
        pesee.setPoidsBrutKg(request.getPoidsBrutKg());
        pesee.setTareKg(request.getTareKg());
        pesee.setPoidsInitialKg(poidsNetKg);
        pesee.setPoidsNetKg(poidsNetKg);
        pesee.setQuantiteEstimeeKg(targetLine.getQuantiteEstimeeKg());
        pesee.setQuantiteDeclareeTerrainKg(targetLine.getQuantiteDeclareeTerrainKg());
        pesee.setEcartTerrainKg(discrepancy.ecartTerrainKg());
        pesee.setEcartTerrainPct(discrepancy.ecartTerrainPct());
        pesee.setEcartEstimationKg(discrepancy.ecartEstimationKg());
        pesee.setEcartEstimationPct(discrepancy.ecartEstimationPct());
        pesee.setNiveauEcart(discrepancy.niveauEcart());
        pesee.setEcartSignificatif(discrepancy.ecartSignificatif());
        pesee.setMotifEcart(motifEcart);
        pesee.setCorrigee(false);
        pesee.setIdempotencyKey(idempotencyKey);
        pesee.setRequestHash(requestHash);
        pesee.setPeseParId(actor.id());
        pesee.setPeseParNom(actor.name());
        pesee.setPeseParRole(actor.role());
        pesee.setHorodatagePesee(now);

        Pesee saved;
        try {
            saved = peseeRepository.insert(pesee);
        } catch (DuplicateKeyException ex) {
            adjustPressoirCapacityForDelta(reception.getPressoirId(), reception.getPressoirCode(), -capacityDelta);
            if (idempotencyKey != null) {
                Optional<Pesee> existing = peseeRepository.findByIdempotencyKey(idempotencyKey);
                if (existing.isPresent()) {
                    return handlePeseeIdempotentHit(existing.get(), requestHash);
                }
            }
            throw new BusinessConflictException("Une pesée a déjà été enregistrée pour cette récolte.");
        } catch (RuntimeException ex) {
            adjustPressoirCapacityForDelta(reception.getPressoirId(), reception.getPressoirCode(), -capacityDelta);
            throw ex;
        }

        targetLine.setPoidsMesurePressoirKg(poidsNetKg);
        double currentReserved = reception.getQuantiteReserveeKg() != null ? reception.getQuantiteReserveeKg() : 0.0;
        reception.setQuantiteReserveeKg(round3(Math.max(0.0, currentReserved + capacityDelta)));
        if (reception.getLignes().stream().allMatch(l -> l.getPoidsMesurePressoirKg() != null)) {
            reception.setStatut(StatutReception.PESEE);
        }
        receptionRepository.save(reception);

        recolteService.marquerPeseeDepuisPressoir(targetLine.getRecolteId(), saved.getReference(), poidsNetKg, null);

        return new PeseeResult(PeseeResponseDTO.fromEntity(saved), false);
    }

    public PeseeResponseDTO corrigerPesee(String peseeId, PeseeCorrectionRequestDTO request) {
        ActorInfo actor = resolveActor();
        String unite = validateAndNormalizeUnite(request.getUnite());
        double nouveauPoidsNetKg = validateWeightValue(request.getNouveauPoidsNetKg(), "nouveauPoidsNetKg");
        String motif = trimNullable(request.getMotif());
        if (motif == null || motif.length() < 3) {
            throw new ValidationException("Un motif de correction valide est obligatoire.",
                    Map.of("motif", "Précisez le motif de la correction (minimum 3 caractères)."));
        }

        Pesee pesee = peseeRepository.findById(peseeId)
                .orElseThrow(() -> new ResourceNotFoundException("Pesée introuvable."));

        if (!Objects.equals(request.getVersion(), pesee.getVersion())) {
            throw new BusinessConflictException("Conflit de version : la pesée a été modifiée par un autre utilisateur.");
        }

        double ancienPoidsNetKg = pesee.getPoidsNetKg();
        if (Math.abs(nouveauPoidsNetKg - ancienPoidsNetKg) < 0.0001) {
            throw new ValidationException("Le nouveau poids doit être différent du poids actuel.",
                    Map.of("nouveauPoidsNetKg", "Indiquez une valeur différente de " + ancienPoidsNetKg + " kg."));
        }

        DiscrepancyEvaluation discrepancy = evaluateDiscrepancy(
                nouveauPoidsNetKg,
                pesee.getQuantiteDeclareeTerrainKg(),
                pesee.getQuantiteEstimeeKg(),
                motif,
                request.isConfirmationEcart(),
                "motif"
        );

        double deltaKg = round3(nouveauPoidsNetKg - ancienPoidsNetKg);
        adjustPressoirCapacityForDelta(pesee.getPressoirId(), pesee.getPressoirCode(), deltaKg);

        Instant now = Instant.now(clock);
        pesee.getCorrections().add(new CorrectionPesee(
                ancienPoidsNetKg,
                nouveauPoidsNetKg,
                unite,
                motif,
                actor.id(),
                actor.name(),
                actor.role(),
                now
        ));
        pesee.setPoidsNetKg(nouveauPoidsNetKg);
        pesee.setCorrigee(true);
        pesee.setEcartTerrainKg(discrepancy.ecartTerrainKg());
        pesee.setEcartTerrainPct(discrepancy.ecartTerrainPct());
        pesee.setEcartEstimationKg(discrepancy.ecartEstimationKg());
        pesee.setEcartEstimationPct(discrepancy.ecartEstimationPct());
        pesee.setNiveauEcart(discrepancy.niveauEcart());
        pesee.setEcartSignificatif(discrepancy.ecartSignificatif());
        if (discrepancy.ecartSignificatif()) {
            pesee.setMotifEcart(motif);
        }

        Pesee saved;
        try {
            saved = peseeRepository.save(pesee);
        } catch (OptimisticLockingFailureException ex) {
            adjustPressoirCapacityForDelta(pesee.getPressoirId(), pesee.getPressoirCode(), -deltaKg);
            throw new BusinessConflictException("Conflit de version lors de la correction de la pesée.");
        } catch (RuntimeException ex) {
            adjustPressoirCapacityForDelta(pesee.getPressoirId(), pesee.getPressoirCode(), -deltaKg);
            throw ex;
        }

        receptionRepository.findById(pesee.getReceptionId()).ifPresent(reception -> {
            reception.getLignes().stream()
                    .filter(l -> Objects.equals(l.getRecolteId(), pesee.getRecolteId()))
                    .forEach(l -> l.setPoidsMesurePressoirKg(nouveauPoidsNetKg));
            double currentReserved = reception.getQuantiteReserveeKg() != null ? reception.getQuantiteReserveeKg() : 0.0;
            reception.setQuantiteReserveeKg(round3(Math.max(0.0, currentReserved + deltaKg)));
            receptionRepository.save(reception);
        });

        recolteService.marquerPeseeDepuisPressoir(
                pesee.getRecolteId(), saved.getReference(), nouveauPoidsNetKg, motif);

        return PeseeResponseDTO.fromEntity(saved);
    }

    public PeseeResponseDTO enregistrerQualite(String peseeId, QualiteRequestDTO request) {
        ActorInfo actor = resolveActor();
        validateQualiteFields(request);

        Pesee pesee = peseeRepository.findById(peseeId)
                .orElseThrow(() -> new ResourceNotFoundException("Pesée introuvable."));

        if (!Objects.equals(request.getVersion(), pesee.getVersion())) {
            throw new BusinessConflictException("Conflit de version : la pesée a été modifiée par un autre utilisateur.");
        }

        EvaluationQualite evaluation = new EvaluationQualite(
                request.getGrade(),
                request.getTauxAciditePct(),
                request.getTauxHumiditePct(),
                request.getIndiceMaturite(),
                request.getRendementHuileEstimePct(),
                trimNullable(request.getObservations()),
                actor.id(),
                actor.name(),
                actor.role(),
                Instant.now(clock)
        );

        pesee.setQualite(evaluation);
        pesee.getQualiteHistorique().add(evaluation);

        Pesee saved = peseeRepository.save(pesee);
        return PeseeResponseDTO.fromEntity(saved);
    }

    public PageResponse<ReceptionResponseDTO> listReceptions(
            int page, int size, String pressoirId, String tourneeId,
            StatutReception statut, LocalDate dateDebut, LocalDate dateFin) {
        int boundedSize = Math.min(Math.max(size, 1), 100);
        int boundedPage = Math.max(page, 0);
        validateDateWindow(dateDebut, dateFin);

        List<Criteria> criteria = new ArrayList<>();
        if (pressoirId != null && !pressoirId.isBlank()) {
            criteria.add(Criteria.where("pressoirId").is(pressoirId.trim()));
        }
        if (tourneeId != null && !tourneeId.isBlank()) {
            criteria.add(Criteria.where("tourneeId").is(tourneeId.trim()));
        }
        if (statut != null) {
            criteria.add(Criteria.where("statut").is(statut));
        }
        addTunisDateRangeCriteria(criteria, "horodatageReception", dateDebut, dateFin);

        Query query = new Query();
        if (!criteria.isEmpty()) {
            query.addCriteria(new Criteria().andOperator(criteria));
        }
        long total = mongoTemplate.count(query, ReceptionPressoir.class);
        query.with(PageRequest.of(boundedPage, boundedSize, Sort.by(Sort.Order.desc("horodatageReception"), Sort.Order.desc("id"))));
        List<ReceptionResponseDTO> items = mongoTemplate.find(query, ReceptionPressoir.class).stream()
                .map(ReceptionResponseDTO::fromEntity)
                .toList();
        int totalPages = (int) Math.ceil((double) total / boundedSize);
        return new PageResponse<>(items, boundedPage, boundedSize, total, totalPages);
    }

    public ReceptionResponseDTO getReception(String id) {
        ReceptionPressoir r = receptionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Réception introuvable."));
        return ReceptionResponseDTO.fromEntity(r);
    }

    public PageResponse<PeseeResponseDTO> listPesees(
            int page, int size, String pressoirId, String recolteId,
            String tourneeId, LocalDate dateDebut, LocalDate dateFin) {
        int boundedSize = Math.min(Math.max(size, 1), 100);
        int boundedPage = Math.max(page, 0);
        validateDateWindow(dateDebut, dateFin);

        List<Criteria> criteria = new ArrayList<>();
        if (pressoirId != null && !pressoirId.isBlank()) {
            criteria.add(Criteria.where("pressoirId").is(pressoirId.trim()));
        }
        if (recolteId != null && !recolteId.isBlank()) {
            criteria.add(Criteria.where("recolteId").is(recolteId.trim()));
        }
        if (tourneeId != null && !tourneeId.isBlank()) {
            criteria.add(Criteria.where("tourneeId").is(tourneeId.trim()));
        }
        addTunisDateRangeCriteria(criteria, "horodatagePesee", dateDebut, dateFin);

        Query query = new Query();
        if (!criteria.isEmpty()) {
            query.addCriteria(new Criteria().andOperator(criteria));
        }
        long total = mongoTemplate.count(query, Pesee.class);
        query.with(PageRequest.of(boundedPage, boundedSize, Sort.by(Sort.Order.desc("horodatagePesee"), Sort.Order.desc("id"))));
        List<PeseeResponseDTO> items = mongoTemplate.find(query, Pesee.class).stream()
                .map(PeseeResponseDTO::fromEntity)
                .toList();
        int totalPages = (int) Math.ceil((double) total / boundedSize);
        return new PageResponse<>(items, boundedPage, boundedSize, total, totalPages);
    }

    public PeseeResponseDTO getPesee(String id) {
        Pesee p = peseeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Pesée introuvable."));
        return PeseeResponseDTO.fromEntity(p);
    }

    public PageResponse<PressoirHistoriqueItemDTO> getHistorique(
            int page, int size, String pressoirId, String recolteId,
            LocalDate dateDebut, LocalDate dateFin) {
        int boundedSize = Math.min(Math.max(size, 1), 100);
        int boundedPage = Math.max(page, 0);
        validateDateWindow(dateDebut, dateFin);

        List<PressoirHistoriqueItemDTO> events = new ArrayList<>();

        List<Criteria> recCriteria = new ArrayList<>();
        if (pressoirId != null && !pressoirId.isBlank()) {
            recCriteria.add(Criteria.where("pressoirId").is(pressoirId.trim()));
        }
        if (recolteId != null && !recolteId.isBlank()) {
            recCriteria.add(Criteria.where("lignes.recolteId").is(recolteId.trim()));
        }
        addTunisDateRangeCriteria(recCriteria, "horodatageReception", dateDebut, dateFin);
        Query recQuery = recCriteria.isEmpty() ? new Query() : new Query(new Criteria().andOperator(recCriteria));
        for (ReceptionPressoir r : mongoTemplate.find(recQuery, ReceptionPressoir.class)) {
            events.add(new PressoirHistoriqueItemDTO(
                    "RECEPTION",
                    r.getReference(),
                    r.getPressoirId(),
                    r.getPressoirCode(),
                    r.getTourneeId(),
                    r.getTourneeCode(),
                    r.getLignes().size() == 1 ? r.getLignes().get(0).getRecolteId() : null,
                    r.getLignes().size() == 1 ? r.getLignes().get(0).getRecolteReference() : null,
                    r.getQuantiteDeclareeTotaleKg(),
                    r.getQuantiteEstimeeTotaleKg(),
                    null,
                    r.isTourneePartielle() ? "Réception partielle (tournée interrompue)" : r.getObservations(),
                    r.getReceptionneParId(),
                    r.getReceptionneParNom(),
                    r.getReceptionneParRole(),
                    r.getHorodatageReception()
            ));
        }

        List<Criteria> pesCriteria = new ArrayList<>();
        if (pressoirId != null && !pressoirId.isBlank()) {
            pesCriteria.add(Criteria.where("pressoirId").is(pressoirId.trim()));
        }
        if (recolteId != null && !recolteId.isBlank()) {
            pesCriteria.add(Criteria.where("recolteId").is(recolteId.trim()));
        }
        Query pesQuery = pesCriteria.isEmpty() ? new Query() : new Query(new Criteria().andOperator(pesCriteria));
        Instant startUtc = dateDebut != null ? dateDebut.atStartOfDay(TUNIS_ZONE).toInstant() : null;
        Instant endUtc = dateFin != null ? dateFin.plusDays(1).atStartOfDay(TUNIS_ZONE).toInstant() : null;

        for (Pesee p : mongoTemplate.find(pesQuery, Pesee.class)) {
            if (isWithinRange(p.getHorodatagePesee(), startUtc, endUtc)) {
                events.add(new PressoirHistoriqueItemDTO(
                        "PESEE",
                        p.getReference(),
                        p.getPressoirId(),
                        p.getPressoirCode(),
                        p.getTourneeId(),
                        p.getTourneeCode(),
                        p.getRecolteId(),
                        p.getRecolteReference(),
                        p.getPoidsInitialKg(),
                        p.getQuantiteDeclareeTerrainKg(),
                        null,
                        p.getMotifEcart(),
                        p.getPeseParId(),
                        p.getPeseParNom(),
                        p.getPeseParRole(),
                        p.getHorodatagePesee()
                ));
            }
            for (CorrectionPesee c : p.getCorrections()) {
                if (isWithinRange(c.getHorodatage(), startUtc, endUtc)) {
                    events.add(new PressoirHistoriqueItemDTO(
                            "CORRECTION_PESEE",
                            p.getReference(),
                            p.getPressoirId(),
                            p.getPressoirCode(),
                            p.getTourneeId(),
                            p.getTourneeCode(),
                            p.getRecolteId(),
                            p.getRecolteReference(),
                            c.getNouvelleValeurKg(),
                            c.getValeurInitialeKg(),
                            null,
                            c.getMotif(),
                            c.getActeurId(),
                            c.getActeurNom(),
                            c.getActeurRole(),
                            c.getHorodatage()
                    ));
                }
            }
            for (EvaluationQualite q : p.getQualiteHistorique()) {
                if (isWithinRange(q.getHorodatage(), startUtc, endUtc)) {
                    events.add(new PressoirHistoriqueItemDTO(
                            "QUALITE",
                            p.getReference(),
                            p.getPressoirId(),
                            p.getPressoirCode(),
                            p.getTourneeId(),
                            p.getTourneeCode(),
                            p.getRecolteId(),
                            p.getRecolteReference(),
                            p.getPoidsNetKg(),
                            null,
                            q.getGrade() != null ? q.getGrade().name() : null,
                            q.getObservations(),
                            q.getActeurId(),
                            q.getActeurNom(),
                            q.getActeurRole(),
                            q.getHorodatage()
                    ));
                }
            }
        }

        events.sort(Comparator.comparing(
                PressoirHistoriqueItemDTO::horodatage,
                Comparator.nullsLast(Comparator.reverseOrder())
        ));

        long total = events.size();
        int from = Math.min(boundedPage * boundedSize, events.size());
        int to = Math.min(from + boundedSize, events.size());
        List<PressoirHistoriqueItemDTO> slice = events.subList(from, to);
        int totalPages = (int) Math.ceil((double) total / boundedSize);
        return new PageResponse<>(slice, boundedPage, boundedSize, total, totalPages);
    }

    /**
     * Réservation atomique de capacité sur le document `pressoirs` via `findAndModify` + `$expr`,
     * garantissant l'absence de dépassement même si deux réceptions arrivent simultanément.
     */
    private void reservePressoirCapacityAtomically(String pressoirId, String pressoirCode, double weightKg) {
        if (weightKg <= 0) return;

        Document exprCheck = new Document("$lte", List.of(
                new Document("$add", List.of("$capaciteUtiliseeKg", weightKg)),
                "$capaciteTotaleKg"
        ));
        Query query = new Query(new Criteria().andOperator(
                Criteria.where("_id").is(pressoirId),
                Criteria.where("actif").is(true),
                Criteria.where("statut").is(StatutPressoir.OUVERT),
                Criteria.where("$expr").is(exprCheck)
        ));
        Update update = new Update().inc("capaciteUtiliseeKg", weightKg);

        Pressoir updated = mongoTemplate.findAndModify(
                query,
                update,
                FindAndModifyOptions.options().returnNew(true),
                Pressoir.class
        );
        if (updated == null) {
            Pressoir current = pressoirRepository.findByIdAndActifTrue(pressoirId).orElse(null);
            if (current != null && current.getStatut() != StatutPressoir.OUVERT) {
                throw new BusinessConflictException("Le pressoir " + pressoirCode + " n'est pas ouvert.");
            }
            double dispo = current != null ? round3(current.getCapaciteDisponibleKg()) : 0.0;
            throw new BusinessConflictException(
                    "Capacité disponible insuffisante au pressoir " + pressoirCode
                            + " (demandé : " + weightKg + " kg, disponible : " + dispo + " kg)."
            );
        }
    }

    private void releasePressoirCapacityAtomically(String pressoirId, double weightKg) {
        if (weightKg <= 0) return;
        Query query = new Query(Criteria.where("_id").is(pressoirId));
        Pressoir current = mongoTemplate.findOne(query, Pressoir.class);
        if (current == null) return;
        double currentUsed = current.getCapaciteUtiliseeKg() != null ? current.getCapaciteUtiliseeKg() : 0.0;
        double newUsed = round3(Math.max(0.0, currentUsed - weightKg));
        mongoTemplate.updateFirst(query, new Update().set("capaciteUtiliseeKg", newUsed), Pressoir.class);
    }

    private void adjustPressoirCapacityForDelta(String pressoirId, String pressoirCode, double deltaKg) {
        if (Math.abs(deltaKg) < 0.0001) return;
        if (deltaKg > 0) {
            Document exprCheck = new Document("$lte", List.of(
                    new Document("$add", List.of("$capaciteUtiliseeKg", deltaKg)),
                    "$capaciteTotaleKg"
            ));
            Query query = new Query(new Criteria().andOperator(
                    Criteria.where("_id").is(pressoirId),
                    Criteria.where("actif").is(true),
                    Criteria.where("$expr").is(exprCheck)
            ));
            Pressoir updated = mongoTemplate.findAndModify(
                    query,
                    new Update().inc("capaciteUtiliseeKg", deltaKg),
                    FindAndModifyOptions.options().returnNew(true),
                    Pressoir.class
            );
            if (updated == null) {
                throw new BusinessConflictException(
                        "Capacité disponible dépassée au pressoir " + pressoirCode + " lors de la mise à jour du poids (+ " + deltaKg + " kg)."
                );
            }
        } else {
            releasePressoirCapacityAtomically(pressoirId, -deltaKg);
        }
    }

    private Map<String, Double> extractDeclaredQuantities(Tournee tournee) {
        Map<String, Double> declared = new LinkedHashMap<>();
        if (tournee.getOperations() == null) return declared;
        for (OperationTerrain op : tournee.getOperations()) {
            if (op.recolteId() != null && op.quantiteKg() != null && op.quantiteKg() > 0) {
                declared.put(op.recolteId(), op.quantiteKg());
            }
        }
        return declared;
    }

    private List<String> resolveAndValidateBennes(Tournee tournee, List<String> requestedBennes) {
        List<String> tourneeBennes = tournee.getBenneIds() != null ? tournee.getBenneIds() : List.of();
        if (requestedBennes.isEmpty()) {
            return tourneeBennes;
        }
        for (String id : requestedBennes) {
            if (!tourneeBennes.contains(id)) {
                throw new ValidationException(
                        "Benne non affectée à la tournée " + tournee.getCode() + " : " + id,
                        Map.of("benneIds", "Sélectionnez uniquement des bennes affectées à la tournée.")
                );
            }
        }
        return requestedBennes;
    }

    private List<String> resolveAndValidateRecoltes(
            Tournee tournee, Map<String, Double> declaredByRecolte, List<String> requestedRecoltes) {
        if (requestedRecoltes.isEmpty()) {
            return tournee.getRecolteIds().stream()
                    .filter(declaredByRecolte::containsKey)
                    .toList();
        }
        for (String id : requestedRecoltes) {
            if (!tournee.getRecolteIds().contains(id)) {
                throw new ValidationException(
                        "Récolte hors tournée " + tournee.getCode() + " : " + id,
                        Map.of("recolteIds", "La récolte " + id + " n'appartient pas à cette tournée.")
                );
            }
            if (!declaredByRecolte.containsKey(id)) {
                throw new BusinessConflictException(
                        "La récolte " + id + " n'a pas de quantité déclarée sur le terrain (tournée interrompue avant collecte)."
                );
            }
        }
        return requestedRecoltes;
    }

    private LigneReception resolveTargetLine(ReceptionPressoir reception, String requestedRecolteId) {
        List<LigneReception> lignes = reception.getLignes();
        if (lignes == null || lignes.isEmpty()) {
            throw new BusinessConflictException("La réception ne contient aucune ligne de récolte.");
        }
        if (requestedRecolteId == null) {
            if (lignes.size() == 1) {
                return lignes.get(0);
            }
            throw new ValidationException(
                    "Précisez l'identifiant de récolte pour cette réception multi-lots.",
                    Map.of("recolteId", "Sélectionnez la récolte à peser.")
            );
        }
        return lignes.stream()
                .filter(l -> Objects.equals(l.getRecolteId(), requestedRecolteId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Récolte introuvable dans cette réception."));
    }

    private record DiscrepancyEvaluation(
            double ecartTerrainKg,
            double ecartTerrainPct,
            Double ecartEstimationKg,
            Double ecartEstimationPct,
            NiveauEcart niveauEcart,
            boolean ecartSignificatif
    ) {
    }

    private DiscrepancyEvaluation evaluateDiscrepancy(
            double poidsNetKg,
            Double declaredTerrainKg,
            Double estimeeKg,
            String motif,
            boolean confirmationEcart,
            String motifFieldName) {
        double declared = declaredTerrainKg != null ? declaredTerrainKg : 0.0;
        double ecartTerrainKg = round3(poidsNetKg - declared);
        double ecartTerrainPct = declared > 0.0 ? round2(((poidsNetKg - declared) / declared) * 100.0) : 0.0;
        double absPct = Math.abs(ecartTerrainPct);

        Double ecartEstKg = estimeeKg != null ? round3(poidsNetKg - estimeeKg) : null;
        Double ecartEstPct = (estimeeKg != null && estimeeKg > 0.0)
                ? round2(((poidsNetKg - estimeeKg) / estimeeKg) * 100.0)
                : null;

        NiveauEcart niveau;
        boolean significatif;
        if (absPct <= seuilEcartAlertePct) {
            niveau = NiveauEcart.CONFORME;
            significatif = false;
        } else if (absPct <= seuilEcartCritiquePct) {
            niveau = NiveauEcart.ECART_MODERE;
            significatif = true;
        } else {
            niveau = NiveauEcart.ECART_CRITIQUE;
            significatif = true;
        }

        if (absPct > seuilEcartJustificationPct && (motif == null || motif.isBlank())) {
            throw new ValidationException(
                    "Écart de poids de " + ecartTerrainPct + " % par rapport à la déclaration terrain (seuil " + seuilEcartJustificationPct + " %) : un motif est obligatoire.",
                    Map.of(motifFieldName, "Justifiez cet écart supérieur à " + seuilEcartJustificationPct + " %.")
            );
        }

        if (absPct > seuilEcartCritiquePct && !confirmationEcart) {
            throw new BusinessConflictException(
                    "Écart critique de " + ecartTerrainPct + " % par rapport à la déclaration terrain (seuil " + seuilEcartCritiquePct + " %) : confirmation explicite requise."
            );
        }

        return new DiscrepancyEvaluation(ecartTerrainKg, ecartTerrainPct, ecartEstKg, ecartEstPct, niveau, significatif);
    }

    private String validateAndNormalizeUnite(String rawUnite) {
        if (rawUnite == null || rawUnite.isBlank()) {
            throw new ValidationException("L'unité de poids est obligatoire.", Map.of("unite", "Utilisez l'unité KG."));
        }
        String normalized = rawUnite.trim().toUpperCase(Locale.ROOT);
        if (!"KG".equals(normalized)) {
            throw new ValidationException(
                    "Unité de poids non supportée : " + normalized + ". Seule l'unité KG est acceptée.",
                    Map.of("unite", "Seule l'unité KG est acceptée.")
            );
        }
        return normalized;
    }

    private double validateWeightValue(Double value, String fieldName) {
        if (value == null || !Double.isFinite(value) || value <= 0.0 || value > maxPoidsKg || hasMoreThanThreeDecimals(value)) {
            throw new ValidationException(
                    "Poids net invalide : indiquez un poids en kg strictement positif, inférieur ou égal à " + (long) maxPoidsKg + " kg et avec 3 décimales maximum.",
                    Map.of(fieldName, "Indiquez un poids positif en kg (3 décimales maximum, plafond " + (long) maxPoidsKg + " kg).")
            );
        }
        return value;
    }

    private void validateBrutAndTare(Double brut, Double tare, double net) {
        if (brut == null && tare == null) return;
        Map<String, String> errors = new HashMap<>();
        if (brut == null || !Double.isFinite(brut) || brut <= 0.0 || brut > maxPoidsKg || hasMoreThanThreeDecimals(brut)) {
            errors.put("poidsBrutKg", "Poids brut invalide.");
        }
        if (tare == null || !Double.isFinite(tare) || tare < 0.0 || tare > maxPoidsKg || hasMoreThanThreeDecimals(tare)) {
            errors.put("tareKg", "Tare invalide.");
        }
        if (errors.isEmpty() && brut != null && tare != null) {
            if (brut <= tare) {
                errors.put("poidsBrutKg", "Le poids brut doit être strictement supérieur à la tare.");
            } else if (Math.abs((brut - tare) - net) > 0.001) {
                errors.put("poidsNetKg", "Le poids net doit correspondre à (poids brut - tare).");
            }
        }
        if (!errors.isEmpty()) {
            throw new ValidationException("Vérifiez le poids brut, la tare et le poids net.", errors);
        }
    }

    private void validateQualiteFields(QualiteRequestDTO request) {
        Map<String, String> errors = new HashMap<>();
        if (request.getTauxAciditePct() != null && (!Double.isFinite(request.getTauxAciditePct())
                || request.getTauxAciditePct() < 0.0 || request.getTauxAciditePct() > 20.0)) {
            errors.put("tauxAciditePct", "Le taux d'acidité doit être compris entre 0 et 20 %.");
        }
        if (request.getTauxHumiditePct() != null && (!Double.isFinite(request.getTauxHumiditePct())
                || request.getTauxHumiditePct() < 0.0 || request.getTauxHumiditePct() > 100.0)) {
            errors.put("tauxHumiditePct", "Le taux d'humidité doit être compris entre 0 et 100 %.");
        }
        if (request.getIndiceMaturite() != null && (!Double.isFinite(request.getIndiceMaturite())
                || request.getIndiceMaturite() < 0.0 || request.getIndiceMaturite() > 1.0)) {
            errors.put("indiceMaturite", "L'indice de maturité doit être compris entre 0.0 et 1.0.");
        }
        if (request.getRendementHuileEstimePct() != null && (!Double.isFinite(request.getRendementHuileEstimePct())
                || request.getRendementHuileEstimePct() < 0.0 || request.getRendementHuileEstimePct() > 50.0)) {
            errors.put("rendementHuileEstimePct", "Le rendement estimé doit être compris entre 0 et 50 %.");
        }
        if (!errors.isEmpty()) {
            throw new ValidationException("Vérifiez les paramètres de qualité saisis.", errors);
        }
    }

    private boolean hasMoreThanThreeDecimals(double value) {
        BigDecimal bd = BigDecimal.valueOf(value).stripTrailingZeros();
        return Math.max(0, bd.scale()) > 3;
    }

    private TourneeEligibleDTO buildTourneeEligibleDTO(Tournee t, Map<String, Double> declaredMap) {
        String chefNom = t.getChefEquipeId() != null
                ? userRepository.findById(t.getChefEquipeId()).map(User::getName).orElse(t.getChefEquipeId())
                : null;
        List<String> bennesLabels = t.getBenneIds().stream()
                .map(id -> ressourceRepository.findById(id).map(r -> r.getCode() + " · " + r.getLibelle()).orElse(id))
                .toList();

        Map<String, Recolte> recoltesMap = recolteRepository.findAllById(t.getRecolteIds()).stream()
                .collect(Collectors.toMap(Recolte::getId, Function.identity(), (a, b) -> a));
        Map<String, Verger> vergerMap = loadVergersForRecoltes(recoltesMap.values());

        List<TourneeEligibleDTO.LigneCollecteEligible> collectees = new ArrayList<>();
        List<String> nonCollectees = new ArrayList<>();
        double totalDeclare = 0.0;

        for (String rId : t.getRecolteIds()) {
            Double decl = declaredMap.get(rId);
            if (decl == null) {
                nonCollectees.add(rId);
                continue;
            }
            Recolte r = recoltesMap.get(rId);
            if (r == null) continue;
            Verger v = vergerMap.get(r.getVergerId());
            collectees.add(new TourneeEligibleDTO.LigneCollecteEligible(
                    r.getId(),
                    r.getReference(),
                    r.getVergerId(),
                    v != null ? v.getNom() : r.getVergerId(),
                    r.getQuantiteEstimeeKg(),
                    decl
            ));
            totalDeclare += decl;
        }

        boolean partielle = t.getStatut() == StatutTournee.INTERROMPUE || !nonCollectees.isEmpty();
        return new TourneeEligibleDTO(
                t.getId(),
                t.getCode(),
                t.getStatut(),
                t.getDebut(),
                t.getFin(),
                chefNom,
                t.getBenneIds(),
                bennesLabels,
                collectees,
                round3(totalDeclare),
                nonCollectees,
                partielle
        );
    }

    private Map<String, Verger> loadVergersForRecoltes(Collection<Recolte> recoltes) {
        Set<String> vergerIds = recoltes.stream()
                .map(Recolte::getVergerId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (vergerIds.isEmpty()) return Map.of();
        return vergerRepository.findAllById(vergerIds).stream()
                .collect(Collectors.toMap(Verger::getId, Function.identity(), (a, b) -> a));
    }

    private ReceptionResult handleReceptionIdempotentHit(ReceptionPressoir existing, String requestHash) {
        if (!Objects.equals(existing.getRequestHash(), requestHash)) {
            throw new BusinessConflictException("Cette clé d'idempotence a déjà été utilisée pour une autre réception.");
        }
        return new ReceptionResult(ReceptionResponseDTO.fromEntity(existing), true);
    }

    private PeseeResult handlePeseeIdempotentHit(Pesee existing, String requestHash) {
        if (!Objects.equals(existing.getRequestHash(), requestHash)) {
            throw new BusinessConflictException("Cette clé d'idempotence a déjà été utilisée pour une autre pesée.");
        }
        return new PeseeResult(PeseeResponseDTO.fromEntity(existing), true);
    }

    private String normalizeIdempotencyKey(String rawKey) {
        if (rawKey == null) return null;
        String trimmed = rawKey.trim();
        if (trimmed.isEmpty() || trimmed.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
            throw new ValidationException(
                    "En-tête Idempotency-Key invalide.",
                    Map.of("Idempotency-Key", "La clé d'idempotence doit comporter entre 1 et 128 caractères.")
            );
        }
        return trimmed;
    }

    private String computeReceptionHash(String pressoirId, String tourneeId, List<String> bennes,
                                        List<String> recoltes, String observations) {
        String canonical = pressoirId + "|" + tourneeId + "|" + String.join(",", bennes)
                + "|" + String.join(",", recoltes) + "|" + (observations != null ? observations : "");
        return sha256(canonical);
    }

    private String computePeseeHash(String receptionId, String recolteId, double net, String unite,
                                    Double brut, Double tare, String motifEcart, boolean confirmationEcart) {
        String canonical = receptionId + "|" + (recolteId != null ? recolteId : "")
                + "|" + formatDecimal(net) + "|" + unite
                + "|" + formatDecimal(brut) + "|" + formatDecimal(tare)
                + "|" + (motifEcart != null ? motifEcart : "") + "|" + confirmationEcart;
        return sha256(canonical);
    }

    private String formatDecimal(Double v) {
        return v == null ? "null" : BigDecimal.valueOf(v).stripTrailingZeros().toPlainString();
    }

    private String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }

    private String generateReference(String prefix, Instant instant) {
        int year = instant.atZone(TUNIS_ZONE).getYear();
        return prefix + "-" + year + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
    }

    private void validateDateWindow(LocalDate dateDebut, LocalDate dateFin) {
        if (dateDebut != null && dateFin != null && dateDebut.isAfter(dateFin)) {
            throw new ValidationException("La date de début doit être antérieure ou égale à la date de fin.",
                    Map.of("dateDebut", "Intervalle de dates invalide."));
        }
    }

    private void addTunisDateRangeCriteria(List<Criteria> list, String field, LocalDate debut, LocalDate fin) {
        if (debut != null && fin != null) {
            Instant start = debut.atStartOfDay(TUNIS_ZONE).toInstant();
            Instant end = fin.plusDays(1).atStartOfDay(TUNIS_ZONE).toInstant();
            list.add(Criteria.where(field).gte(start).lt(end));
        } else if (debut != null) {
            Instant start = debut.atStartOfDay(TUNIS_ZONE).toInstant();
            list.add(Criteria.where(field).gte(start));
        } else if (fin != null) {
            Instant end = fin.plusDays(1).atStartOfDay(TUNIS_ZONE).toInstant();
            list.add(Criteria.where(field).lt(end));
        }
    }

    private boolean isWithinRange(Instant instant, Instant startInclusive, Instant endExclusive) {
        if (instant == null) return false;
        if (startInclusive != null && instant.isBefore(startInclusive)) return false;
        if (endExclusive != null && !instant.isBefore(endExclusive)) return false;
        return true;
    }

    private ActorInfo resolveActor() {
        String id = securityService.getCurrentUserId();
        if (id == null || id.isBlank()) {
            throw new BadCredentialsException("Authentification requise.");
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            return new ActorInfo(id, id, "RESPONSABLE_PRESSOIR");
        }
        String name = auth.getName();
        String resolvedId = id;
        if (auth.getPrincipal() instanceof CustomUserDetails details) {
            resolvedId = details.getId();
            name = details.getUser().getName();
        }
        String role = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .map(a -> a.startsWith("ROLE_") ? a.substring(5) : a)
                .sorted()
                .findFirst()
                .orElse("RESPONSABLE_PRESSOIR");
        return new ActorInfo(resolvedId, name, role);
    }

    private List<String> deduplicate(List<String> ids) {
        if (ids == null) return List.of();
        return new ArrayList<>(new LinkedHashSet<>(ids.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList()));
    }

    private String trimToEmpty(String s) {
        return s == null ? "" : s.trim();
    }

    private String trimNullable(String s) {
        if (s == null || s.isBlank()) return null;
        return s.trim();
    }

    private double round3(double v) {
        return BigDecimal.valueOf(v).setScale(3, RoundingMode.HALF_UP).doubleValue();
    }

    private double round2(double v) {
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return r * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    private record ActorInfo(String id, String name, String role) {
    }
}
