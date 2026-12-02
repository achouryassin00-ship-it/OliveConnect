package com.oliveconnect;

import com.oliveconnect.config.MongoIndexConfig;
import com.oliveconnect.dto.*;
import com.oliveconnect.entity.*;
import com.oliveconnect.exception.BusinessConflictException;
import com.oliveconnect.exception.ValidationException;
import com.oliveconnect.repository.*;
import com.oliveconnect.service.RecolteService;
import com.oliveconnect.service.TourneeService;
import com.oliveconnect.service.VergerService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.Metrics;
import org.springframework.data.geo.Point;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Tag("integration")
class P0BusinessRulesTest {

    @Autowired private MongoIndexConfig mongoIndexConfig;
    @Autowired private UserRepository userRepository;
    @Autowired private VergerRepository vergerRepository;
    @Autowired private ParcelleRepository parcelleRepository;
    @Autowired private VarieteRepository varieteRepository;
    @Autowired private RecolteRepository recolteRepository;
    @Autowired private RessourceRepository ressourceRepository;
    @Autowired private TourneeRepository tourneeRepository;
    @Autowired private VergerService vergerService;
    @Autowired private RecolteService recolteService;
    @Autowired private TourneeService tourneeService;

    private User agriculteur;
    private User staff;
    private Verger verger;
    private Ressource tracteur;
    private Ressource benne;
    private Ressource ouvrier;

    @BeforeEach
    void setup() {
        tourneeRepository.deleteAll();
        ressourceRepository.deleteAll();
        recolteRepository.deleteAll();
        parcelleRepository.deleteAll();
        vergerRepository.deleteAll();
        varieteRepository.deleteAll();
        userRepository.deleteAll();
        mongoIndexConfig.initIndexes();

        agriculteur = userRepository.save(new User(null, "Ali", "ali@sfax.tn", "hash", Set.of(Role.AGRICULTEUR), true));
        staff = userRepository.save(new User(null, "Collecte", "collecte@sfax.tn", "hash",
                Set.of(Role.RESPONSABLE_COLLECTE, Role.RESPONSABLE_LOGISTIQUE), true));

        verger = vergerRepository.save(new Verger(null, "VRG-P0-01", "Verger P0", agriculteur.getId(), "El Hencha",
                new GeoJsonPoint(10.74, 35.13), 4.0, SourcePosition.AUTO, 20.0, 250, 2010, true));

        tracteur = ressourceRepository.save(new Ressource(null, "TR-P0", TypeRessource.TRACTEUR, "Tracteur P0", StatutRessource.DISPONIBLE, null, true));
        benne = ressourceRepository.save(new Ressource(null, "BN-P0", TypeRessource.BENNE, "Benne 2T", StatutRessource.DISPONIBLE, 2000.0, true));
        ouvrier = ressourceRepository.save(new Ressource(null, "OUV-P0", TypeRessource.OUVRIER, "Ouvrier P0", StatutRessource.DISPONIBLE, null, true));

        authenticateAs(agriculteur, "ROLE_AGRICULTEUR");
    }

    @AfterEach
    void clearAuth() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(User user, String... roles) {
        List<SimpleGrantedAuthority> authorities = java.util.Arrays.stream(roles)
                .map(SimpleGrantedAuthority::new)
                .toList();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user.getId(), null, authorities));
    }

    private VergerRequestDTO buildVergerReq(String code, double lng, double lat, double surface, Long version) {
        VergerRequestDTO dto = new VergerRequestDTO();
        dto.setCode(code);
        dto.setNom("Verger " + code);
        dto.setCommune("El Hencha");
        dto.setLongitude(lng);
        dto.setLatitude(lat);
        dto.setSourcePosition(SourcePosition.MANUEL);
        dto.setSurfaceHa(surface);
        dto.setNombreArbres(200);
        dto.setAnneePlantation(2010);
        dto.setVersion(version);
        return dto;
    }

    private RecolteRequestDTO buildRecolteReq(String vergerId, LocalDate date, Double kg) {
        RecolteRequestDTO dto = new RecolteRequestDTO();
        dto.setVergerId(vergerId);
        dto.setDateSouhaitee(date);
        dto.setQuantiteEstimeeKg(kg);
        dto.setUrgent(false);
        return dto;
    }

    private RecolteTransitionRequestDTO buildTransitionReq(StatutRecolte statut, Long version, String motif) {
        RecolteTransitionRequestDTO dto = new RecolteTransitionRequestDTO();
        dto.setStatutCible(statut);
        dto.setVersion(version);
        dto.setMotif(motif);
        return dto;
    }

    private TourneeRequestDTO buildTourneeReq(String code, Instant debut, Instant fin, List<String> recolteIds,
                                              List<String> ouvriers, List<String> tracteurs, List<String> bennes) {
        TourneeRequestDTO dto = new TourneeRequestDTO();
        dto.setCode(code);
        dto.setDebut(debut);
        dto.setFin(fin);
        dto.setRecolteIds(recolteIds);
        dto.setOuvrierIds(ouvriers);
        dto.setTracteurIds(tracteurs);
        dto.setBenneIds(bennes);
        return dto;
    }

    @Test
    void VER01_coordonneesHorsBornes_retourne400() {
        VergerRequestDTO bad = buildVergerReq("VRG-BAD", 190.0, 95.0, 10.0, null);
        assertThrows(ValidationException.class, () -> vergerService.createVerger(bad));
    }

    @Test
    void VER05_requeteSpatiale2dsphere_retourneVergerAttendu() {
        List<Verger> near = vergerRepository.findByLocalisationNear(new Point(10.74, 35.13), new Distance(5.0, Metrics.KILOMETERS));
        assertFalse(near.isEmpty());
        assertEquals("VRG-P0-01", near.get(0).getCode());
    }

    @Test
    void VER12_modifierSurfaceVergerAvecRecolteActive_retourne409() {
        recolteService.createRecolte(buildRecolteReq(verger.getId(), LocalDate.now().plusDays(2), 1000.0), null);
        VergerRequestDTO edit = buildVergerReq("VRG-P0-01", 10.74, 35.13, 25.0, verger.getVersion());
        assertThrows(BusinessConflictException.class, () -> vergerService.updateVerger(verger.getId(), edit));
    }

    @Test
    void REC03_et_REC04_doublonDateActive409_et_idempotenceSansDoublon() {
        LocalDate date = LocalDate.now().plusDays(3);
        RecolteRequestDTO req = buildRecolteReq(verger.getId(), date, 1500.0);

        var first = recolteService.createRecolte(req, "idem-key-1");
        assertFalse(first.idempotentReplay());

        var replay = recolteService.createRecolte(req, "idem-key-1");
        assertTrue(replay.idempotentReplay());
        assertEquals(first.recolte().getId(), replay.recolte().getId());

        assertThrows(BusinessConflictException.class, () -> recolteService.createRecolte(req, "idem-key-2"));
    }

    @Test
    void REC12_annulerRecolteDejaPlanifiee_retourne409() {
        var created = recolteService.createRecolte(buildRecolteReq(verger.getId(), LocalDate.now().plusDays(4), 1000.0), null);
        authenticateAs(staff, "ROLE_RESPONSABLE_COLLECTE", "ROLE_RESPONSABLE_LOGISTIQUE");
        recolteService.transitionStatut(created.recolte().getId(), buildTransitionReq(StatutRecolte.VALIDEE, 0L, "OK"));

        Instant debut = Instant.now().plusSeconds(3600);
        Instant fin = debut.plusSeconds(7200);
        TourneeResponseDTO tournee = tourneeService.createTournee(buildTourneeReq(
                "T-P0-1", debut, fin, List.of(created.recolte().getId()),
                List.of(ouvrier.getId()), List.of(tracteur.getId()), List.of(benne.getId())));
        tourneeService.planifierTournee(tournee.getId(), tournee.getVersion());

        authenticateAs(agriculteur, "ROLE_AGRICULTEUR");
        assertThrows(BusinessConflictException.class,
                () -> recolteService.annulerRecolte(created.recolte().getId(), buildTransitionReq(StatutRecolte.ANNULEE, null, "Trop tard")));
    }

    @Test
    void TOU01_et_TOU02_chevauchement409_et_creneauxAdjacentsAutorises() {
        authenticateAs(staff, "ROLE_RESPONSABLE_COLLECTE", "ROLE_RESPONSABLE_LOGISTIQUE");
        Instant t1Start = Instant.parse("2026-12-10T08:00:00Z");
        Instant t1End = Instant.parse("2026-12-10T12:00:00Z");
        tourneeService.createTournee(buildTourneeReq(
                "T-MATIN", t1Start, t1End, List.of(),
                List.of(ouvrier.getId()), List.of(tracteur.getId()), List.of(benne.getId())));

        BusinessConflictException conflict = assertThrows(BusinessConflictException.class,
                () -> tourneeService.createTournee(buildTourneeReq(
                        "T-CHEVAUCHE", Instant.parse("2026-12-10T11:00:00Z"), Instant.parse("2026-12-10T14:00:00Z"),
                        List.of(), List.of(), List.of(tracteur.getId()), List.of())));
        assertTrue(conflict.getMessage().contains("T-MATIN"));

        TourneeResponseDTO adjacent = tourneeService.createTournee(buildTourneeReq(
                "T-APREM", t1End, Instant.parse("2026-12-10T16:00:00Z"),
                List.of(), List.of(ouvrier.getId()), List.of(tracteur.getId()), List.of(benne.getId())));
        assertEquals("T-APREM", adjacent.getCode());
    }

    @Test
    void TOU03_affectationsConcurrentesMemeTracteur_conflitOptimiste409() throws Exception {
        authenticateAs(staff, "ROLE_RESPONSABLE_COLLECTE", "ROLE_RESPONSABLE_LOGISTIQUE");
        Instant debut = Instant.parse("2026-12-11T08:00:00Z");
        Instant fin = Instant.parse("2026-12-11T12:00:00Z");
        TourneeResponseDTO t = tourneeService.createTournee(buildTourneeReq(
                "T-CONC", debut, fin, List.of(), List.of(), List.of(), List.of()));

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> futures = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            futures.add(pool.submit(() -> {
                authenticateAs(staff, "ROLE_RESPONSABLE_COLLECTE", "ROLE_RESPONSABLE_LOGISTIQUE");
                start.await();
                try {
                    TourneeAffectationDTO aff = new TourneeAffectationDTO();
                    aff.setDebut(debut);
                    aff.setFin(fin);
                    aff.setRecolteIds(List.of());
                    aff.setOuvrierIds(List.of());
                    aff.setTracteurIds(List.of(tracteur.getId()));
                    aff.setBenneIds(List.of());
                    aff.setVersion(0L);
                    tourneeService.updateAffectations(t.getId(), aff);
                    return true;
                } catch (BusinessConflictException | org.springframework.dao.OptimisticLockingFailureException ex) {
                    return false;
                } finally {
                    SecurityContextHolder.clearContext();
                }
            }));
        }
        start.countDown();
        int successes = 0;
        for (Future<Boolean> f : futures) {
            if (Boolean.TRUE.equals(f.get(10, TimeUnit.SECONDS))) {
                successes++;
            }
        }
        pool.shutdownNow();
        assertEquals(1, successes);
    }

    @Test
    void TOU08_capaciteBennesInsuffisante_retourne409() {
        var created = recolteService.createRecolte(buildRecolteReq(verger.getId(), LocalDate.now().plusDays(5), 5000.0), null);
        authenticateAs(staff, "ROLE_RESPONSABLE_COLLECTE", "ROLE_RESPONSABLE_LOGISTIQUE");
        recolteService.transitionStatut(created.recolte().getId(), buildTransitionReq(StatutRecolte.VALIDEE, 0L, "OK"));

        TourneeResponseDTO t = tourneeService.createTournee(buildTourneeReq(
                "T-CAP", Instant.now().plusSeconds(3600), Instant.now().plusSeconds(7200),
                List.of(created.recolte().getId()), List.of(ouvrier.getId()), List.of(tracteur.getId()), List.of(benne.getId())));

        assertThrows(BusinessConflictException.class, () -> tourneeService.planifierTournee(t.getId(), t.getVersion()));
    }

    @Test
    void STA01_et_STA03_et_STA04_transitionsInvalidesIdempotenceEtConcurrence() {
        var created = recolteService.createRecolte(buildRecolteReq(verger.getId(), LocalDate.now().plusDays(6), 1000.0), null);
        String id = created.recolte().getId();

        authenticateAs(staff, "ROLE_RESPONSABLE_COLLECTE", "ROLE_RESPONSABLE_LOGISTIQUE");
        assertThrows(BusinessConflictException.class,
                () -> recolteService.transitionStatut(id, buildTransitionReq(StatutRecolte.EN_COURS, 0L, "Saut")));

        RecolteResponseDTO v1 = recolteService.transitionStatut(id, buildTransitionReq(StatutRecolte.VALIDEE, 0L, "OK"));
        int histSize = v1.getHistorique().size();
        assertThrows(BusinessConflictException.class,
                () -> recolteService.transitionStatut(id, buildTransitionReq(StatutRecolte.VALIDEE, v1.getVersion(), "OK")));
        assertEquals(histSize, recolteRepository.findById(id).orElseThrow().getHistorique().size());

        assertThrows(BusinessConflictException.class,
                () -> recolteService.transitionStatut(id, buildTransitionReq(StatutRecolte.ANNULEE, 0L, "Obsolète")));
    }
}
