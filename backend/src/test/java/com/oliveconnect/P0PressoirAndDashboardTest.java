package com.oliveconnect;

import com.oliveconnect.config.MongoIndexConfig;
import com.oliveconnect.dto.*;
import com.oliveconnect.entity.*;
import com.oliveconnect.repository.*;
import com.oliveconnect.service.DashboardService;
import com.oliveconnect.service.MaturiteAlertService;
import com.oliveconnect.service.PressoirService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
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
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Tag("integration")
class P0PressoirAndDashboardTest {

    @Autowired private MongoIndexConfig mongoIndexConfig;
    @Autowired private DashboardService dashboardService;
    @Autowired private MaturiteAlertService maturiteAlertService;
    @Autowired private PressoirService pressoirService;
    @Autowired private AlerteRepository alerteRepository;
    @Autowired private PeseeRepository peseeRepository;
    @Autowired private ReceptionPressoirRepository receptionRepository;
    @Autowired private PressoirRepository pressoirRepository;
    @Autowired private TourneeRepository tourneeRepository;
    @Autowired private RecolteRepository recolteRepository;
    @Autowired private ParcelleRepository parcelleRepository;
    @Autowired private VergerRepository vergerRepository;
    @Autowired private VarieteRepository varieteRepository;
    @Autowired private UserRepository userRepository;

    private User admin;
    private User agriculteur;
    private Variete variete;
    private Verger verger;
    private Parcelle parcelle;
    private Pressoir pressoir;

    @BeforeEach
    void setup() {
        alerteRepository.deleteAll();
        peseeRepository.deleteAll();
        receptionRepository.deleteAll();
        pressoirRepository.deleteAll();
        tourneeRepository.deleteAll();
        recolteRepository.deleteAll();
        parcelleRepository.deleteAll();
        vergerRepository.deleteAll();
        varieteRepository.deleteAll();
        userRepository.deleteAll();
        mongoIndexConfig.initIndexes();

        admin = userRepository.save(new User(null, "Pressoir Admin", "pressoir@sfax.tn", "hash",
                Set.of(Role.RESPONSABLE_PRESSOIR, Role.ADMINISTRATEUR), true));
        agriculteur = userRepository.save(new User(null, "Ali", "ali@sfax.tn", "hash", Set.of(Role.AGRICULTEUR), true));
        variete = varieteRepository.save(new Variete(null, "CHEM", "Chemlali", 0.80, 2.2, true));
        verger = vergerRepository.save(new Verger(null, "VRG-PRS-1", "Verger Pressoir", agriculteur.getId(), "Sfax",
                new GeoJsonPoint(10.75, 34.74), 4.0, SourcePosition.AUTO, 10.0, 100, 2010, true));
        parcelle = parcelleRepository.save(new Parcelle(null, verger.getId(), "P1", variete.getId(), 5.0, true));
        parcelle.setIndiceMaturite(0.88);
        parcelle.setDateReleveMaturite(Instant.now());
        parcelleRepository.save(parcelle);

        pressoir = pressoirRepository.save(new Pressoir(null, "PRS-P0", "Pressoir P0", "Sfax",
                new GeoJsonPoint(10.75, 34.74), 50000.0, 0.0, StatutPressoir.OUVERT, true));

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(admin.getId(), null,
                        List.of(new SimpleGrantedAuthority("ROLE_RESPONSABLE_PRESSOIR"),
                                new SimpleGrantedAuthority("ROLE_ADMINISTRATEUR"))));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void DAT01_a_DAT05_saisonVideEtCapaciteNulle_aucuneDivisionParZero() {
        pressoirRepository.save(new Pressoir(null, "PRS-ZERO", "Pressoir Zero", "Sfax",
                new GeoJsonPoint(10.75, 34.74), 0.0, 0.0, StatutPressoir.OUVERT, true));

        DashboardIndicateursDTO dto = dashboardService.getIndicateurs(
                LocalDate.now().minusDays(7), LocalDate.now());
        assertNotNull(dto);
        assertEquals(0.0, dto.tonnagePeseNetKg());
        assertEquals(0.0, dto.tauxRealisationPct());
        assertFalse(Double.isNaN(dto.tauxOccupationPressoirsPct()));
        assertFalse(Double.isInfinite(dto.tauxOccupationPressoirsPct()));
    }

    @Test
    void PRS05_et_DAT08_correctionPeseeTracee_dashboardCompteDernierEtatValideUniquement() {
        Recolte recolte = new Recolte();
        recolte.setReference("REC-P0-01");
        recolte.setProprietaireId(agriculteur.getId());
        recolte.setVergerId(verger.getId());
        recolte.setDateSouhaitee(LocalDate.now());
        recolte.setQuantiteEstimeeKg(1000.0);
        recolte.setUrgent(false);
        recolte.setStatut(StatutRecolte.PLANIFIEE);
        recolte = recolteRepository.save(recolte);

        Tournee tournee = new Tournee();
        tournee.setCode("T-PRS-P0");
        tournee.setDebut(Instant.now().minusSeconds(7200));
        tournee.setFin(Instant.now().minusSeconds(3600));
        tournee.setStatut(StatutTournee.TERMINEE);
        tournee.setRecolteIds(List.of(recolte.getId()));
        tournee.setActif(true);
        tournee.getOperations().add(new OperationTerrain(
                StatutTournee.TERMINEE, recolte.getId(), 1000.0, admin.getId(), Instant.now().minusSeconds(3600)));
        tournee = tourneeRepository.save(tournee);

        ReceptionRequestDTO recReq = new ReceptionRequestDTO();
        recReq.setPressoirId(pressoir.getId());
        recReq.setTourneeId(tournee.getId());
        ReceptionResponseDTO reception = pressoirService.enregistrerReception(recReq, null).reception();

        PeseeRequestDTO pesReq = new PeseeRequestDTO();
        pesReq.setRecolteId(recolte.getId());
        pesReq.setUnite("KG");
        pesReq.setPoidsNetKg(1020.0);
        PeseeResponseDTO pesee = pressoirService.enregistrerPesee(reception.id(), pesReq, null).pesee();

        PeseeCorrectionRequestDTO corrReq = new PeseeCorrectionRequestDTO();
        corrReq.setNouveauPoidsNetKg(980.0);
        corrReq.setUnite("KG");
        corrReq.setMotif("Correction tare vérifiée");
        corrReq.setVersion(pesee.version());
        PeseeResponseDTO corrected = pressoirService.corrigerPesee(pesee.id(), corrReq);

        assertEquals(1020.0, corrected.poidsInitialKg());
        assertEquals(980.0, corrected.poidsNetKg());
        assertEquals(1, corrected.corrections().size());
        assertEquals("Correction tare vérifiée", corrected.corrections().get(0).getMotif());

        DashboardIndicateursDTO dto = dashboardService.getIndicateurs(LocalDate.now().minusDays(1), LocalDate.now());
        assertEquals(980.0, dto.tonnagePeseNetKg(), 0.001);
        assertEquals(1020.0, dto.tonnagePeseInitialKg(), 0.001);
    }

    @Test
    void ALR08_executionsMultiplesScheduler_uneSeuleAlerteParParcelleEtSeuil() {
        int c1 = maturiteAlertService.verifierMaturiteParcelles();
        int c2 = maturiteAlertService.verifierMaturiteParcelles();
        int c3 = maturiteAlertService.verifierMaturiteParcelles();

        assertEquals(1, c1);
        assertEquals(0, c2);
        assertEquals(0, c3);
        assertEquals(1, alerteRepository.count());
    }
}
