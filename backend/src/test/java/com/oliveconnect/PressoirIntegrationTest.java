package com.oliveconnect;

import com.oliveconnect.config.MongoIndexConfig;
import com.oliveconnect.dto.*;
import com.oliveconnect.entity.*;
import com.oliveconnect.exception.BusinessConflictException;
import com.oliveconnect.exception.ValidationException;
import com.oliveconnect.repository.*;
import com.oliveconnect.service.PressoirService;
import com.oliveconnect.service.TerrainService;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class PressoirIntegrationTest {

    @Autowired private MongoIndexConfig mongoIndexConfig;
    @Autowired private PressoirRepository pressoirRepository;
    @Autowired private ReceptionPressoirRepository receptionRepository;
    @Autowired private PeseeRepository peseeRepository;
    @Autowired private TourneeRepository tourneeRepository;
    @Autowired private RecolteRepository recolteRepository;
    @Autowired private RessourceRepository ressourceRepository;
    @Autowired private VergerRepository vergerRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private TerrainService terrainService;
    @Autowired private PressoirService pressoirService;

    private User chefUser;
    private User pressoirUser;
    private Verger verger;
    private Ressource benne;
    private Pressoir pressoir;

    @BeforeEach
    void setUp() {
        peseeRepository.deleteAll();
        receptionRepository.deleteAll();
        tourneeRepository.deleteAll();
        recolteRepository.deleteAll();
        ressourceRepository.deleteAll();
        pressoirRepository.deleteAll();
        mongoIndexConfig.initIndexes();

        chefUser = userRepository.findByEmail("chef.j08@sfax.tn").orElseGet(() ->
                userRepository.save(new User(null, "Tarek Chef", "chef.j08@sfax.tn", "hash", Set.of(Role.CHEF_EQUIPE), true)));
        pressoirUser = userRepository.findByEmail("pressoir.j08@sfax.tn").orElseGet(() ->
                userRepository.save(new User(null, "Karim Pressoir", "pressoir.j08@sfax.tn", "hash", Set.of(Role.RESPONSABLE_PRESSOIR), true)));
        User farmer = userRepository.findByEmail("farmer.j08@sfax.tn").orElseGet(() ->
                userRepository.save(new User(null, "Ali Agriculteur", "farmer.j08@sfax.tn", "hash", Set.of(Role.AGRICULTEUR), true)));

        verger = vergerRepository.findByCode("VRG-J08-01").orElseGet(() ->
                vergerRepository.save(new Verger(null, "VRG-J08-01", "Verger Sfax J08", farmer.getId(), "Sakiet Ezzit",
                        new GeoJsonPoint(10.76, 34.80), 4.0, SourcePosition.AUTO, 12.0, 180, 2010, true)));

        benne = ressourceRepository.save(new Ressource(null, "BN-J08-01", TypeRessource.BENNE, "Benne 2T", StatutRessource.DISPONIBLE, 2500.0, true));
        pressoir = pressoirRepository.save(new Pressoir(null, "PRS-J08-01", "Pressoir Test", "Sfax",
                new GeoJsonPoint(10.77, 34.81), 5000.0, 0.0, StatutPressoir.OUVERT, true));
    }

    private void authAs(User u, Role role) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(u.getId(), null, List.of(new SimpleGrantedAuthority("ROLE_" + role.name())))
        );
    }

    private Recolte createRecoltePlanifiee(String ref, double estKg, int daysOffset) {
        Recolte r = new Recolte();
        r.setReference(ref);
        r.setProprietaireId(verger.getProprietaireId());
        r.setVergerId(verger.getId());
        r.setDateSouhaitee(LocalDate.now().plusDays(daysOffset));
        r.setQuantiteEstimeeKg(estKg);
        r.setStatut(StatutRecolte.PLANIFIEE);
        return recolteRepository.save(r);
    }

    private Tournee createTourneePlanifiee(String code, List<String> recolteIds) {
        Tournee t = new Tournee();
        t.setCode(code);
        t.setDebut(Instant.now().minusSeconds(3600));
        t.setFin(Instant.now().plusSeconds(3600));
        t.setStatut(StatutTournee.PLANIFIEE);
        t.setChefEquipeId(chefUser.getId());
        t.setBenneIds(List.of(benne.getId()));
        t.setRecolteIds(recolteIds);
        return tourneeRepository.save(t);
    }

    @Test
    @DisplayName("Parcours complet J07 -> Réception (LIVREE) -> Pesée (PESEE) -> Correction tracée -> Qualité -> Historique")
    void fullWorkflowReceptionPeseeCorrectionQualite() {
        Recolte rec = createRecoltePlanifiee("REC-J08-FULL", 1000.0, 1);
        Tournee t = createTourneePlanifiee("T-J08-FULL", List.of(rec.getId()));

        // 1. Chef démarre, saisit 950 kg terrain et clôture
        authAs(chefUser, Role.CHEF_EQUIPE);
        var d1 = terrainService.transition(t.getId(), t.getVersion(), StatutTournee.EN_COURS);
        var d2 = terrainService.quantity(t.getId(), rec.getId(), d1.version(), 950.0);
        terrainService.transition(t.getId(), d2.version(), StatutTournee.TERMINEE);

        // La demande J05 reste PLANIFIEE avant confirmation de livraison au pressoir
        assertEquals(StatutRecolte.PLANIFIEE, recolteRepository.findById(rec.getId()).orElseThrow().getStatut());

        // 2. Responsable pressoir consulte l'orientation et réceptionne
        authAs(pressoirUser, Role.RESPONSABLE_PRESSOIR);
        OrientationPressoirDTO orientation = pressoirService.recommanderPressoir(t.getId());
        assertNotNull(orientation.recommande());
        assertEquals(pressoir.getId(), orientation.recommande().pressoirId());

        ReceptionRequestDTO recReq = new ReceptionRequestDTO();
        recReq.setPressoirId(pressoir.getId());
        recReq.setTourneeId(t.getId());
        ReceptionResponseDTO reception = pressoirService.enregistrerReception(recReq, "idem-full-1").reception();

        assertEquals(StatutReception.RECEPTIONNEE, reception.statut());
        assertEquals(1, reception.lignes().size());
        assertEquals(1000.0, reception.lignes().get(0).getQuantiteEstimeeKg());
        assertEquals(950.0, reception.lignes().get(0).getQuantiteDeclareeTerrainKg());
        assertNull(reception.lignes().get(0).getPoidsMesurePressoirKg());

        // Demande J05 passée à LIVREE
        Recolte afterLivraison = recolteRepository.findById(rec.getId()).orElseThrow();
        assertEquals(StatutRecolte.LIVREE, afterLivraison.getStatut());
        assertEquals(950.0, pressoirRepository.findById(pressoir.getId()).orElseThrow().getCapaciteUtiliseeKg());

        // 3. Pesée au pressoir (940 kg -> dans tolérance 5%)
        PeseeRequestDTO pesReq = new PeseeRequestDTO();
        pesReq.setPoidsNetKg(940.0);
        pesReq.setUnite("KG");
        PeseeResponseDTO pesee = pressoirService.enregistrerPesee(reception.id(), pesReq, "idem-pes-1").pesee();

        assertEquals(940.0, pesee.poidsInitialKg());
        assertEquals(940.0, pesee.poidsNetKg());
        assertEquals(NiveauEcart.CONFORME, pesee.niveauEcart());
        assertEquals(StatutRecolte.PESEE, recolteRepository.findById(rec.getId()).orElseThrow().getStatut());
        assertEquals(940.0, pressoirRepository.findById(pressoir.getId()).orElseThrow().getCapaciteUtiliseeKg());

        // 4. Correction autorisée -> trace valeur initiale, nouvelle valeur et motif
        PeseeCorrectionRequestDTO corrReq = new PeseeCorrectionRequestDTO();
        corrReq.setNouveauPoidsNetKg(965.0);
        corrReq.setUnite("KG");
        corrReq.setMotif("Tare benne recalculée");
        corrReq.setVersion(pesee.version());
        PeseeResponseDTO corrected = pressoirService.corrigerPesee(pesee.id(), corrReq);

        assertEquals(940.0, corrected.poidsInitialKg());
        assertEquals(965.0, corrected.poidsNetKg());
        assertTrue(corrected.corrigee());
        assertEquals(1, corrected.corrections().size());
        assertEquals(940.0, corrected.corrections().get(0).getValeurInitialeKg());
        assertEquals(965.0, corrected.corrections().get(0).getNouvelleValeurKg());
        assertEquals("Tare benne recalculée", corrected.corrections().get(0).getMotif());
        assertEquals(965.0, pressoirRepository.findById(pressoir.getId()).orElseThrow().getCapaciteUtiliseeKg());

        // 5. Saisie qualité
        QualiteRequestDTO qReq = new QualiteRequestDTO();
        qReq.setGrade(GradeQualite.EXTRA_VIERGE);
        qReq.setTauxAciditePct(0.35);
        qReq.setTauxHumiditePct(42.0);
        qReq.setIndiceMaturite(0.71);
        qReq.setRendementHuileEstimePct(21.5);
        qReq.setObservations("Lot homogène");
        qReq.setVersion(corrected.version());
        PeseeResponseDTO withQuality = pressoirService.enregistrerQualite(corrected.id(), qReq);
        assertEquals(GradeQualite.EXTRA_VIERGE, withQuality.qualite().getGrade());

        // 6. Consultation de l'historique unifié
        PageResponse<PressoirHistoriqueItemDTO> hist = pressoirService.getHistorique(0, 20, pressoir.getId(), rec.getId(), null, null);
        assertEquals(4, hist.getTotalElements());
    }

    @Test
    @DisplayName("Tournée interrompue avec collecte partielle : seule la récolte collectée passe LIVREE/PESEE, l'autre passe INTERROMPUE")
    void interruptedTourneeWithPartialCollection() {
        Recolte rec1 = createRecoltePlanifiee("REC-PART-1", 800.0, 2);
        Recolte rec2 = createRecoltePlanifiee("REC-PART-2", 700.0, 3);
        Tournee t = createTourneePlanifiee("T-PART-1", List.of(rec1.getId(), rec2.getId()));

        authAs(chefUser, Role.CHEF_EQUIPE);
        var d1 = terrainService.transition(t.getId(), t.getVersion(), StatutTournee.EN_COURS);
        var d2 = terrainService.quantity(t.getId(), rec1.getId(), d1.version(), 780.0);
        terrainService.transition(t.getId(), d2.version(), StatutTournee.INTERROMPUE);

        authAs(pressoirUser, Role.RESPONSABLE_PRESSOIR);
        ReceptionRequestDTO req = new ReceptionRequestDTO();
        req.setPressoirId(pressoir.getId());
        req.setTourneeId(t.getId());
        ReceptionResponseDTO reception = pressoirService.enregistrerReception(req, null).reception();

        assertTrue(reception.tourneePartielle());
        assertEquals(1, reception.lignes().size());
        assertEquals(rec1.getId(), reception.lignes().get(0).getRecolteId());
        assertEquals(List.of(rec2.getId()), reception.recoltesNonCollecteesIds());

        assertEquals(StatutRecolte.LIVREE, recolteRepository.findById(rec1.getId()).orElseThrow().getStatut());
        assertEquals(StatutRecolte.INTERROMPUE, recolteRepository.findById(rec2.getId()).orElseThrow().getStatut());

        PeseeRequestDTO pReq = new PeseeRequestDTO();
        pReq.setPoidsNetKg(770.0);
        pReq.setUnite("KG");
        pressoirService.enregistrerPesee(reception.id(), pReq, null);

        assertEquals(StatutRecolte.PESEE, recolteRepository.findById(rec1.getId()).orElseThrow().getStatut());
        assertEquals(StatutRecolte.INTERROMPUE, recolteRepository.findById(rec2.getId()).orElseThrow().getStatut());
    }

    @Test
    @DisplayName("Règles d'écart de poids, validations d'unité/précision et protection anti-doublon")
    void discrepancyRulesAndDuplicateProtection() {
        Recolte rec = createRecoltePlanifiee("REC-ECART-1", 1000.0, 4);
        Tournee t = createTourneePlanifiee("T-ECART-1", List.of(rec.getId()));
        authAs(chefUser, Role.CHEF_EQUIPE);
        var d1 = terrainService.transition(t.getId(), t.getVersion(), StatutTournee.EN_COURS);
        var d2 = terrainService.quantity(t.getId(), rec.getId(), d1.version(), 1000.0);
        terrainService.transition(t.getId(), d2.version(), StatutTournee.TERMINEE);

        authAs(pressoirUser, Role.RESPONSABLE_PRESSOIR);
        ReceptionRequestDTO req = new ReceptionRequestDTO();
        req.setPressoirId(pressoir.getId());
        req.setTourneeId(t.getId());
        ReceptionResponseDTO reception = pressoirService.enregistrerReception(req, "idem-ecart").reception();

        // Double soumission sans clé d'idempotence refusée
        assertThrows(BusinessConflictException.class, () -> pressoirService.enregistrerReception(req, null));

        // Précision > 3 décimales refusée
        PeseeRequestDTO badPrecision = new PeseeRequestDTO();
        badPrecision.setPoidsNetKg(1000.1234);
        badPrecision.setUnite("KG");
        assertThrows(ValidationException.class, () -> pressoirService.enregistrerPesee(reception.id(), badPrecision, null));

        // Écart > 10% sans motif refusé (400)
        PeseeRequestDTO missingMotif = new PeseeRequestDTO();
        missingMotif.setPoidsNetKg(850.0);
        missingMotif.setUnite("KG");
        assertThrows(ValidationException.class, () -> pressoirService.enregistrerPesee(reception.id(), missingMotif, null));

        // Écart critique > 50% sans confirmation explicite refusé (409)
        PeseeRequestDTO criticalNoConfirm = new PeseeRequestDTO();
        criticalNoConfirm.setPoidsNetKg(400.0);
        criticalNoConfirm.setUnite("KG");
        criticalNoConfirm.setMotifEcart("Perte majeure");
        assertThrows(BusinessConflictException.class, () -> pressoirService.enregistrerPesee(reception.id(), criticalNoConfirm, null));

        // Écart > 10% avec motif -> accepté avec flag ecartSignificatif
        PeseeRequestDTO validWithMotif = new PeseeRequestDTO();
        validWithMotif.setPoidsNetKg(850.0);
        validWithMotif.setUnite("KG");
        validWithMotif.setMotifEcart("Égouttage prolongé");
        PeseeResponseDTO pesee = pressoirService.enregistrerPesee(reception.id(), validWithMotif, "idem-p-ecart").pesee();
        assertTrue(pesee.ecartSignificatif());
        assertEquals(NiveauEcart.ECART_MODERE, pesee.niveauEcart());

        // Double soumission de pesée sans clé d'idempotence -> 409
        assertThrows(BusinessConflictException.class, () -> pressoirService.enregistrerPesee(reception.id(), validWithMotif, null));
        // Rejeu idempotent -> 200 replay
        assertTrue(pressoirService.enregistrerPesee(reception.id(), validWithMotif, "idem-p-ecart").idempotentReplay());
    }

    @Test
    @DisplayName("Concurrence capacité pressoir : deux réceptions simultanées pour capacité restante insuffisante -> 1 succès, 1 conflit")
    void concurrentCapacityConflictBetweenTwoSimultaneousReceptions() throws Exception {
        // Capacité pressoir = 2000 kg ; deux tournées de 1200 kg arrivent simultanément
        pressoir.setCapaciteTotaleKg(2000.0);
        pressoir.setCapaciteUtiliseeKg(0.0);
        pressoirRepository.save(pressoir);

        Recolte r1 = createRecoltePlanifiee("REC-CONC-1", 1200.0, 5);
        Recolte r2 = createRecoltePlanifiee("REC-CONC-2", 1200.0, 6);
        Tournee t1 = createTourneePlanifiee("T-CONC-1", List.of(r1.getId()));
        Tournee t2 = createTourneePlanifiee("T-CONC-2", List.of(r2.getId()));

        authAs(chefUser, Role.CHEF_EQUIPE);
        var t1d = terrainService.transition(t1.getId(), t1.getVersion(), StatutTournee.EN_COURS);
        var t1q = terrainService.quantity(t1.getId(), r1.getId(), t1d.version(), 1200.0);
        terrainService.transition(t1.getId(), t1q.version(), StatutTournee.TERMINEE);

        var t2d = terrainService.transition(t2.getId(), t2.getVersion(), StatutTournee.EN_COURS);
        var t2q = terrainService.quantity(t2.getId(), r2.getId(), t2d.version(), 1200.0);
        terrainService.transition(t2.getId(), t2q.version(), StatutTournee.TERMINEE);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch gate = new CountDownLatch(1);
        List<Future<Boolean>> futures = new ArrayList<>();

        for (String tid : List.of(t1.getId(), t2.getId())) {
            futures.add(pool.submit(() -> {
                authAs(pressoirUser, Role.RESPONSABLE_PRESSOIR);
                try {
                    gate.await(5, TimeUnit.SECONDS);
                    ReceptionRequestDTO req = new ReceptionRequestDTO();
                    req.setPressoirId(pressoir.getId());
                    req.setTourneeId(tid);
                    pressoirService.enregistrerReception(req, null);
                    return true;
                } catch (BusinessConflictException conflict) {
                    return false;
                } finally {
                    SecurityContextHolder.clearContext();
                }
            }));
        }

        gate.countDown();
        int successes = 0;
        int conflicts = 0;
        for (Future<Boolean> f : futures) {
            if (f.get(10, TimeUnit.SECONDS)) successes++;
            else conflicts++;
        }
        pool.shutdownNow();

        assertEquals(1, successes, "Exactement une réception doit réussir");
        assertEquals(1, conflicts, "La seconde réception doit échouer en 409 conflit de capacité");
        assertEquals(1200.0, pressoirRepository.findById(pressoir.getId()).orElseThrow().getCapaciteUtiliseeKg());
        assertEquals(1, receptionRepository.count());
    }
}
