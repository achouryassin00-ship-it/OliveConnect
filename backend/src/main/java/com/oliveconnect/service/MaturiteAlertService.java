package com.oliveconnect.service;

import com.oliveconnect.dto.AlerteResponseDTO;
import com.oliveconnect.dto.AlerteTraitementRequestDTO;
import com.oliveconnect.dto.PageResponse;
import com.oliveconnect.entity.*;
import com.oliveconnect.exception.BusinessConflictException;
import com.oliveconnect.exception.ResourceNotFoundException;
import com.oliveconnect.repository.*;
import com.oliveconnect.security.CustomUserDetails;
import com.oliveconnect.security.SecurityService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class MaturiteAlertService {

    private static final Logger log = LoggerFactory.getLogger(MaturiteAlertService.class);
    public static final String LOCK_ID = "maturite-alert-job";

    private final ParcelleRepository parcelleRepository;
    private final VergerRepository vergerRepository;
    private final VarieteRepository varieteRepository;
    private final AlerteRepository alerteRepository;
    private final SecurityService securityService;
    private final MongoTemplate mongoTemplate;
    private final Clock clock;

    private final boolean enabled;
    private final long cooldownHeures;
    private final long lockTtlSecondes;

    @Autowired
    public MaturiteAlertService(
            ParcelleRepository parcelleRepository,
            VergerRepository vergerRepository,
            VarieteRepository varieteRepository,
            AlerteRepository alerteRepository,
            SecurityService securityService,
            MongoTemplate mongoTemplate,
            Clock clock,
            @Value("${oliveconnect.alerte.maturite.enabled:true}") boolean enabled,
            @Value("${oliveconnect.alerte.maturite.cooldown-heures:24}") long cooldownHeures,
            @Value("${oliveconnect.alerte.maturite.lock-ttl-secondes:120}") long lockTtlSecondes) {
        this.parcelleRepository = parcelleRepository;
        this.vergerRepository = vergerRepository;
        this.varieteRepository = varieteRepository;
        this.alerteRepository = alerteRepository;
        this.securityService = securityService;
        this.mongoTemplate = mongoTemplate;
        this.clock = clock;
        this.enabled = enabled;
        this.cooldownHeures = cooldownHeures;
        this.lockTtlSecondes = lockTtlSecondes;
    }

    /**
     * Tâche planifiée périodique de détection des parcelles ayant atteint le seuil de maturité de leur variété.
     */
    @Scheduled(cron = "${oliveconnect.alerte.maturite.cron:0 */15 * * * *}", zone = "Africa/Tunis")
    public void executerVerificationPlanifiee() {
        if (!enabled) {
            return;
        }
        int creees = verifierMaturiteParcelles();
        if (creees > 0) {
            log.info("Alerte de maturité : {} nouvelle(s) alerte(s) émise(s).", creees);
        }
    }

    /**
     * Exécute un passage de vérification de maturité protégé par verrou distribué MongoDB + index unique partiel.
     *
     * @return nombre d'alertes nouvellement créées lors de ce passage.
     */
    public int verifierMaturiteParcelles() {
        String owner = UUID.randomUUID().toString();
        Instant now = Instant.now(clock);
        if (!acquireDistributedLock(owner, now)) {
            log.debug("Passage de vérification maturité ignoré : verrou déjà détenu par une autre exécution.");
            return 0;
        }

        try {
            List<Parcelle> parcelles = mongoTemplate.find(
                    new Query(Criteria.where("actif").is(true).and("indiceMaturite").ne(null)),
                    Parcelle.class
            );
            if (parcelles.isEmpty()) {
                return 0;
            }

            Map<String, Verger> vergerMap = vergerRepository.findAll().stream()
                    .filter(Verger::isActif)
                    .collect(Collectors.toMap(Verger::getId, Function.identity(), (a, b) -> a));

            Map<String, Variete> varieteMap = varieteRepository.findByActifTrue().stream()
                    .collect(Collectors.toMap(Variete::getId, Function.identity(), (a, b) -> a));

            int createdCount = 0;
            for (Parcelle parcelle : parcelles) {
                Verger verger = vergerMap.get(parcelle.getVergerId());
                Variete variete = varieteMap.get(parcelle.getVarieteId());
                if (verger == null || variete == null || variete.getSeuilMaturite() == null) {
                    continue;
                }
                double indice = parcelle.getIndiceMaturite();
                double seuil = variete.getSeuilMaturite();
                if (!Double.isFinite(indice) || indice < seuil) {
                    continue;
                }
                if (creerAlerteSiEligible(parcelle, verger, variete, indice, seuil, now)) {
                    createdCount++;
                }
            }
            return createdCount;
        } finally {
            releaseDistributedLock(owner);
        }
    }

    private boolean creerAlerteSiEligible(
            Parcelle parcelle, Verger verger, Variete variete, double indice, double seuil, Instant now) {
        if (alerteRepository.existsByParcelleIdAndCategorieAndStatut(
                parcelle.getId(), CategorieAlerte.MATURITE, StatutAlerte.OUVERTE)) {
            return false;
        }

        Optional<Alerte> latestOpt = alerteRepository
                .findTopByParcelleIdAndCategorieOrderByHorodatageDetectionDesc(parcelle.getId(), CategorieAlerte.MATURITE);
        if (latestOpt.isPresent()) {
            Alerte latest = latestOpt.get();
            Instant referenceTime = latest.getHorodatageTraitement() != null
                    ? latest.getHorodatageTraitement()
                    : latest.getHorodatageDetection();
            if (referenceTime != null && referenceTime.plus(cooldownHeures, ChronoUnit.HOURS).isAfter(now)) {
                return false;
            }
        }

        SeveriteAlerte severite = (indice >= seuil + 0.15 || indice >= 0.90)
                ? SeveriteAlerte.URGENTE
                : SeveriteAlerte.ELEVEE;

        int indicePct = (int) Math.round(indice * 100);
        int seuilPct = (int) Math.round(seuil * 100);

        Alerte alerte = new Alerte();
        alerte.setCategorie(CategorieAlerte.MATURITE);
        alerte.setSeverite(severite);
        alerte.setStatut(StatutAlerte.OUVERTE);
        alerte.setTitre(severite == SeveriteAlerte.URGENTE
                ? "Maturité critique atteinte (" + indicePct + " %)"
                : "Seuil de maturité atteint (" + indicePct + " %)");
        alerte.setMessage("La parcelle " + parcelle.getNom() + " (" + verger.getNom()
                + ", variété " + variete.getNom() + ") a atteint un indice de " + indicePct
                + " % (seuil : " + seuilPct + " %).");
        alerte.setVergerId(verger.getId());
        alerte.setVergerNom(verger.getNom());
        alerte.setProprietaireId(verger.getProprietaireId());
        alerte.setParcelleId(parcelle.getId());
        alerte.setParcelleNom(parcelle.getNom());
        alerte.setVarieteId(variete.getId());
        alerte.setVarieteCode(variete.getCode());
        alerte.setIndiceMaturite(indice);
        alerte.setSeuilMaturite(seuil);
        alerte.setCleDeduplication(parcelle.getId() + "|MATURITE|OUVERTE");
        alerte.setHorodatageDetection(now);

        try {
            alerteRepository.insert(alerte);
            return true;
        } catch (DuplicateKeyException ex) {
            // Protection atomique par l'index unique partiel `idx_alertes_parcelle_categorie_ouverte_unique`
            log.debug("Doublon d'alerte évité par index unique pour la parcelle {}", parcelle.getId());
            return false;
        }
    }

    public PageResponse<AlerteResponseDTO> listAlertes(
            int page, int size, StatutAlerte statut, CategorieAlerte categorie, SeveriteAlerte severite, String vergerId) {
        int boundedSize = Math.min(Math.max(size, 1), 100);
        int boundedPage = Math.max(page, 0);
        String currentUserId = requireCurrentUserId();
        boolean staff = isStaff();

        List<Criteria> criteria = new ArrayList<>();
        if (!staff) {
            criteria.add(Criteria.where("proprietaireId").is(currentUserId));
        }
        if (statut != null) {
            criteria.add(Criteria.where("statut").is(statut));
        }
        if (categorie != null) {
            criteria.add(Criteria.where("categorie").is(categorie));
        }
        if (severite != null) {
            criteria.add(Criteria.where("severite").is(severite));
        }
        if (vergerId != null && !vergerId.isBlank()) {
            criteria.add(Criteria.where("vergerId").is(vergerId.trim()));
        }

        Query query = new Query();
        if (!criteria.isEmpty()) {
            query.addCriteria(new Criteria().andOperator(criteria));
        }
        long total = mongoTemplate.count(query, Alerte.class);
        query.with(PageRequest.of(boundedPage, boundedSize, Sort.by(Sort.Order.desc("horodatageDetection"), Sort.Order.desc("id"))));
        List<AlerteResponseDTO> items = mongoTemplate.find(query, Alerte.class).stream()
                .map(AlerteResponseDTO::fromEntity)
                .toList();
        int totalPages = (int) Math.ceil((double) total / boundedSize);
        return new PageResponse<>(items, boundedPage, boundedSize, total, totalPages);
    }

    public AlerteResponseDTO traiterAlerte(String id, AlerteTraitementRequestDTO request) {
        String currentUserId = requireCurrentUserId();
        boolean staff = isStaff();

        Alerte alerte = alerteRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Alerte introuvable."));

        if (!staff && !currentUserId.equals(alerte.getProprietaireId())) {
            throw new ResourceNotFoundException("Alerte introuvable.");
        }

        if (!Objects.equals(request.getVersion(), alerte.getVersion())) {
            throw new BusinessConflictException("Conflit de version : l'alerte a été modifiée par un autre utilisateur.");
        }

        if (alerte.getStatut() != StatutAlerte.OUVERTE) {
            throw new BusinessConflictException("Cette alerte a déjà été traitée.");
        }

        String actorName = resolveCurrentUserName(currentUserId);
        alerte.setStatut(StatutAlerte.TRAITEE);
        alerte.setTraiteeParId(currentUserId);
        alerte.setTraiteeParNom(actorName);
        alerte.setMotifTraitement(request.getMotif() != null && !request.getMotif().isBlank() ? request.getMotif().trim() : null);
        alerte.setHorodatageTraitement(Instant.now(clock));

        Alerte saved = alerteRepository.save(alerte);
        return AlerteResponseDTO.fromEntity(saved);
    }

    private boolean acquireDistributedLock(String owner, Instant now) {
        Instant lockedUntil = now.plusSeconds(lockTtlSecondes);
        Query query = new Query(new Criteria().andOperator(
                Criteria.where("_id").is(LOCK_ID),
                new Criteria().orOperator(
                        Criteria.where("lockedUntil").is(null),
                        Criteria.where("lockedUntil").lte(now)
                )
        ));
        Update update = new Update()
                .set("owner", owner)
                .set("lockedAt", now)
                .set("lockedUntil", lockedUntil);
        try {
            SchedulerLock lock = mongoTemplate.findAndModify(
                    query,
                    update,
                    FindAndModifyOptions.options().upsert(true).returnNew(true),
                    SchedulerLock.class
            );
            return lock != null && owner.equals(lock.getOwner());
        } catch (DuplicateKeyException ex) {
            // Course concurrente sur l'insertion initiale du verrou
            return false;
        }
    }

    private void releaseDistributedLock(String owner) {
        Query query = new Query(Criteria.where("_id").is(LOCK_ID).and("owner").is(owner));
        mongoTemplate.updateFirst(
                query,
                new Update().set("lockedUntil", Instant.now(clock).minusSeconds(1)).unset("owner"),
                SchedulerLock.class
        );
    }

    private String requireCurrentUserId() {
        String id = securityService.getCurrentUserId();
        if (id == null || id.isBlank()) {
            throw new BadCredentialsException("Authentification requise.");
        }
        return id;
    }

    private boolean isStaff() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) return false;
        return auth.getAuthorities().stream().anyMatch(a ->
                "ROLE_ADMINISTRATEUR".equals(a.getAuthority())
                        || "ROLE_RESPONSABLE_COLLECTE".equals(a.getAuthority())
                        || "ROLE_CHEF_EQUIPE".equals(a.getAuthority())
                        || "ROLE_RESPONSABLE_LOGISTIQUE".equals(a.getAuthority())
                        || "ROLE_RESPONSABLE_PRESSOIR".equals(a.getAuthority())
        );
    }

    private String resolveCurrentUserName(String fallbackId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof CustomUserDetails details) {
            return details.getUser().getName();
        }
        return auth != null ? auth.getName() : fallbackId;
    }
}
