package com.oliveconnect;

import com.oliveconnect.config.MongoIndexConfig;
import com.oliveconnect.dto.AlerteTraitementRequestDTO;
import com.oliveconnect.dto.DashboardIndicateursDTO;
import com.oliveconnect.entity.*;
import com.oliveconnect.repository.*;
import com.oliveconnect.service.DashboardService;
import com.oliveconnect.service.MaturiteAlertService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class DashboardAndMaturiteIntegrationTest {

    private static final ZoneId TUNIS = ZoneId.of("Africa/Tunis");

    @Autowired private MongoIndexConfig mongoIndexConfig;
    @Autowired private DashboardService dashboardService;
    @Autowired private MaturiteAlertService maturiteAlertService;
    @Autowired private AlerteRepository alerteRepository;
    @Autowired private ParcelleRepository parcelleRepository;
    @Autowired private VergerRepository vergerRepository;
    @Autowired private VarieteRepository varieteRepository;
    @Autowired private RecolteRepository recolteRepository;
    @Autowired private TourneeRepository tourneeRepository;
    @Autowired private ReceptionPressoirRepository receptionRepository;
    @Autowired private PeseeRepository peseeRepository;
    @Autowired private PressoirRepository pressoirRepository;
    @Autowired private UserRepository userRepository;

    private User adminUser;
    private Verger verger;
    private Variete chemlali;

    @BeforeEach
    void setUp() {
        alerteRepository.deleteAll();
        peseeRepository.deleteAll();
        receptionRepository.deleteAll();
        tourneeRepository.deleteAll();
        recolteRepository.deleteAll();
        parcelleRepository.deleteAll();
        pressoirRepository.deleteAll();
        mongoIndexConfig.initIndexes();

        adminUser = userRepository.findByEmail("admin.dash@sfax.tn").orElseGet(() ->
                userRepository.save(new User(null, "Admin Dash", "admin.dash@sfax.tn", "hash", Set.of(Role.ADMINISTRATEUR), true)));

        chemlali = varieteRepository.findByCode("CHEMLALI").orElseGet(() ->
                varieteRepository.save(new Variete(null, "CHEMLALI", "Chemlali", 0.65, 2.2, true)));

        verger = vergerRepository.findByCode("VRG-DASH-01").orElseGet(() ->
                vergerRepository.save(new Verger(null, "VRG-DASH-01", "Verger Dash", adminUser.getId(), "Sfax",
                        new GeoJsonPoint(10.75, 34.80), 4.0, SourcePosition.AUTO, 20.0, 200, 2010, true)));

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(adminUser.getId(), null, List.of(new SimpleGrantedAuthority("ROLE_ADMINISTRATEUR")))
        );
    }

    @Test
    @DisplayName("Dashboard agrégations MongoDB : totaux calculables à la main, Africa/Tunis, interruptions, corrections et période vide")
    void dashboardAggregationsHandCalculatedAndEmptyPeriod() {
        LocalDate d1 = LocalDate.of(2026, 11, 20);
        LocalDate d2 = LocalDate.of(2026, 11, 21);

        // 2026-11-20T23:30:00Z == 2026-11-21T00:30:00+01:00 en Africa/Tunis (doit tomber sur d2 !)
        Instant tsDay1Tunis = LocalDate.of(2026, 11, 20).atTime(14, 0).atZone(TUNIS).toInstant();
        Instant tsCrossMidnightUtcToDay2Tunis = Instant.parse("2026-11-20T23:30:00Z");

        pressoirRepository.save(new Pressoir(null, "PRS-D1", "Pressoir D1", "Sfax", null, 10000.0, 1450.0, StatutPressoir.OUVERT, true));

        Recolte r1 = new Recolte();
        r1.setReference("REC-D-1"); r1.setVergerId(verger.getId()); r1.setProprietaireId(adminUser.getId());
        r1.setDateSouhaitee(d1); r1.setQuantiteEstimeeKg(1000.0); r1.setStatut(StatutRecolte.PESEE);
        recolteRepository.save(r1);

        Recolte r2 = new Recolte();
        r2.setReference("REC-D-2"); r2.setVergerId(verger.getId()); r2.setProprietaireId(adminUser.getId());
        r2.setDateSouhaitee(d2); r2.setQuantiteEstimeeKg(500.0); r2.setStatut(StatutRecolte.PESEE);
        recolteRepository.save(r2);

        Recolte r3 = new Recolte();
        r3.setReference("REC-D-3"); r3.setVergerId(verger.getId()); r3.setProprietaireId(adminUser.getId());
        r3.setDateSouhaitee(d2); r3.setQuantiteEstimeeKg(600.0); r3.setStatut(StatutRecolte.INTERROMPUE);
        recolteRepository.save(r3);

        // Tournée 1 TERMINEE : 1000 kg déclarés
        Tournee t1 = new Tournee();
        t1.setCode("T-D-1"); t1.setDebut(tsDay1Tunis); t1.setFin(tsDay1Tunis.plusSeconds(3600));
        t1.setStatut(StatutTournee.TERMINEE); t1.setRecolteIds(List.of(r1.getId()));
        t1.getOperations().add(new OperationTerrain(StatutTournee.EN_COURS, r1.getId(), 1000.0, "chef", tsDay1Tunis));
        tourneeRepository.save(t1);

        // Tournée 2 INTERROMPUE partielle : 450 kg déclarés pour r2, r3 non collectée
        Tournee t2 = new Tournee();
        t2.setCode("T-D-2"); t2.setDebut(tsCrossMidnightUtcToDay2Tunis); t2.setFin(tsCrossMidnightUtcToDay2Tunis.plusSeconds(3600));
        t2.setStatut(StatutTournee.INTERROMPUE); t2.setRecolteIds(List.of(r2.getId(), r3.getId()));
        t2.getOperations().add(new OperationTerrain(StatutTournee.EN_COURS, r2.getId(), 450.0, "chef", tsCrossMidnightUtcToDay2Tunis));
        tourneeRepository.save(t2);

        // Pesée 1 corrigée : initial 980 -> net courant 1010 (sur d1 Tunis)
        Pesee p1 = new Pesee();
        p1.setReference("PES-D-1"); p1.setReceptionId("rcp-d1"); p1.setRecolteId(r1.getId());
        p1.setPoidsInitialKg(980.0); p1.setPoidsNetKg(1010.0); p1.setCorrigee(true);
        p1.setEcartTerrainKg(10.0); p1.setEcartSignificatif(false);
        p1.setHorodatagePesee(tsDay1Tunis);
        peseeRepository.save(p1);

        // Pesée 2 non corrigée : 440 kg (à 23:30Z -> d2 en Africa/Tunis)
        Pesee p2 = new Pesee();
        p2.setReference("PES-D-2"); p2.setReceptionId("rcp-d2"); p2.setRecolteId(r2.getId());
        p2.setPoidsInitialKg(440.0); p2.setPoidsNetKg(440.0); p2.setCorrigee(false);
        p2.setEcartTerrainKg(-10.0); p2.setEcartSignificatif(false);
        p2.setHorodatagePesee(tsCrossMidnightUtcToDay2Tunis);
        peseeRepository.save(p2);

        DashboardIndicateursDTO dto = dashboardService.getIndicateurs(d1, d2);

        assertEquals(0L, dto.collectesActives());
        assertEquals(1450.0, dto.tonnageDeclareTerrainKg(), 0.001);
        assertEquals(1450.0, dto.tonnagePeseNetKg(), 0.001);
        assertEquals(1420.0, dto.tonnagePeseInitialKg(), 0.001);
        assertEquals(2L, dto.nombrePesees());
        assertEquals(1L, dto.nombrePeseesCorrigees());
        assertEquals(1L, dto.tourneesParStatut().get("INTERROMPUE"));
        assertEquals(1L, dto.tourneesParStatut().get("TERMINEE"));
        // Taux réalisation : 2 réalisées (PESEE) / 3 engagées (2 PESEE + 1 INTERROMPUE) = 66.67%
        assertEquals(66.67, dto.tauxRealisationPct(), 0.01);
        assertEquals(14.5, dto.tauxOccupationPressoirsPct(), 0.01);

        // Vérification groupement Africa/Tunis
        assertEquals(2, dto.volumesJournaliers().size());
        assertEquals(d1, dto.volumesJournaliers().get(0).date());
        assertEquals(1010.0, dto.volumesJournaliers().get(0).poidsNetKg(), 0.001);
        assertEquals(d2, dto.volumesJournaliers().get(1).date());
        assertEquals(440.0, dto.volumesJournaliers().get(1).poidsNetKg(), 0.001);

        // Période vide : 0.0 sans erreur ni NaN
        DashboardIndicateursDTO empty = dashboardService.getIndicateurs(
                LocalDate.of(2020, 1, 1), LocalDate.of(2020, 1, 3));
        assertEquals(0.0, empty.tonnageDeclareTerrainKg());
        assertEquals(0.0, empty.tonnagePeseNetKg());
        assertEquals(0L, empty.nombrePesees());
        assertEquals(3, empty.volumesJournaliers().size());
        assertTrue(empty.volumesJournaliers().stream().allMatch(v -> v.poidsNetKg() == 0.0 && v.nombrePesees() == 0L));
    }

    @Test
    @DisplayName("Alerte de maturité : seuil, idempotence après passages/redémarrage, cooldown et absence de doublon en concurrence")
    void maturityAlertSchedulerNoDuplicatesOnRerunAndConcurrency() throws Exception {
        Parcelle mature = parcelleRepository.save(new Parcelle(null, verger.getId(), "Parcelle Mûre", chemlali.getId(), 5.0, true));
        mature.setIndiceMaturite(0.72); // >= 0.65
        parcelleRepository.save(mature);

        Parcelle immature = parcelleRepository.save(new Parcelle(null, verger.getId(), "Parcelle Verte", chemlali.getId(), 4.0, true));
        immature.setIndiceMaturite(0.45); // < 0.65
        parcelleRepository.save(immature);

        // Exécution concurrente sur 4 threads simultanés
        ExecutorService pool = Executors.newFixedThreadPool(4);
        CountDownLatch gate = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            futures.add(pool.submit(() -> {
                gate.await(5, TimeUnit.SECONDS);
                return maturiteAlertService.verifierMaturiteParcelles();
            }));
        }
        gate.countDown();
        int totalCreated = 0;
        for (Future<Integer> f : futures) {
            totalCreated += f.get(10, TimeUnit.SECONDS);
        }
        pool.shutdownNow();

        assertEquals(1, totalCreated, "Une seule alerte créée malgré 4 exécutions concurrentes");
        assertEquals(1, alerteRepository.count());

        // Passages répétés (simule plusieurs ticks @Scheduled ou redémarrage) -> 0 doublon
        assertEquals(0, maturiteAlertService.verifierMaturiteParcelles());
        assertEquals(0, maturiteAlertService.verifierMaturiteParcelles());
        assertEquals(1, alerteRepository.count());

        // Traitement de l'alerte -> respect du cooldown (24h), pas de réémission immédiate
        Alerte existing = alerteRepository.findAll().get(0);
        AlerteTraitementRequestDTO treatReq = new AlerteTraitementRequestDTO();
        treatReq.setVersion(existing.getVersion());
        treatReq.setMotif("Collecte programmée");
        var treated = maturiteAlertService.traiterAlerte(existing.getId(), treatReq);
        assertEquals(StatutAlerte.TRAITEE, treated.statut());

        assertEquals(0, maturiteAlertService.verifierMaturiteParcelles());
        assertEquals(1, alerteRepository.count());
    }
}
