package com.oliveconnect.importation;

import com.oliveconnect.config.MongoIndexConfig;
import com.oliveconnect.entity.*;
import com.oliveconnect.exception.BusinessConflictException;
import com.oliveconnect.importation.entity.ImportJob;
import com.oliveconnect.importation.entity.ImportStatut;
import com.oliveconnect.importation.repository.ImportJobRepository;
import com.oliveconnect.importation.repository.MeteoReleveRepository;
import com.oliveconnect.importation.repository.ReleveMaturiteRepository;
import com.oliveconnect.importation.service.ImportLockService;
import com.oliveconnect.importation.service.ImportScheduler;
import com.oliveconnect.importation.service.ImportService;
import com.oliveconnect.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.test.context.ActiveProfiles;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Tag("integration")
class ImportationIntegrationTest {

    @Autowired private MongoIndexConfig mongoIndexConfig;
    @Autowired private ImportService importService;
    @Autowired private ImportLockService importLockService;
    @Autowired private ImportJobRepository importJobRepository;
    @Autowired private VarieteRepository varieteRepository;
    @Autowired private VergerRepository vergerRepository;
    @Autowired private ParcelleRepository parcelleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PressoirRepository pressoirRepository;
    @Autowired private ReleveMaturiteRepository releveMaturiteRepository;
    @Autowired private MeteoReleveRepository meteoReleveRepository;

    private User agriculteur;

    @BeforeEach
    void setup() {
        importJobRepository.deleteAll();
        releveMaturiteRepository.deleteAll();
        meteoReleveRepository.deleteAll();
        parcelleRepository.deleteAll();
        vergerRepository.deleteAll();
        varieteRepository.deleteAll();
        pressoirRepository.deleteAll();
        userRepository.deleteAll();

        mongoIndexConfig.initIndexes();
        agriculteur = userRepository.save(new User(null, "Ali", "ali@sfax.tn", "hash", Set.of(Role.AGRICULTEUR), true));
    }

    @Test
    void IMP03_champManquantOuTypeErrone_importPartiel() {
        String csv = "code,nom,seuilMaturite,rendementMoyenTHa,actif\n"
                + "CHEM,Chemlali,0.80,2.2,true\n"
                + "BAD,Invalide,elevee,2.0,true\n";
        ImportJob job = importService.executeImport("varietes_20261202-0800.csv", null, csv.getBytes(StandardCharsets.UTF_8), "MANUEL", "admin");
        assertEquals(ImportStatut.PARTIEL, job.getStatut());
        assertEquals(2, job.getTotalLues());
        assertEquals(1, job.getTotalCreees());
        assertEquals(1, job.getTotalRejetees());
        assertEquals("seuilMaturite", job.getErreurs().get(0).getChamp());
    }

    @Test
    void IMP05_vergerProprietaireInexistant_ligneRejeteeSansFantome() {
        String csv = "code,nom,proprietaireEmail,commune,longitude,latitude,surfaceHa\n"
                + "VRG-OK,Verger OK,ali@sfax.tn,Sfax,10.75,34.74,10.0\n"
                + "VRG-NO,Verger KO,fantome@sfax.tn,Sfax,10.75,34.74,10.0\n";
        ImportJob job = importService.executeImport("vergers_20261202-0800.csv", null, csv.getBytes(StandardCharsets.UTF_8), "MANUEL", "admin");
        assertEquals(ImportStatut.PARTIEL, job.getStatut());
        assertEquals(1, vergerRepository.count());
        assertTrue(vergerRepository.findByCode("VRG-NO").isEmpty());
    }

    @Test
    void IMP06_reimportMemeFichier_doublonIgnoreSansCreation() {
        byte[] content = "code,nom,seuilMaturite,rendementMoyenTHa\nCHET,Chétoui,0.75,1.8\n".getBytes(StandardCharsets.UTF_8);
        ImportJob first = importService.executeImport("varietes_20261202-0800.csv", null, content, "MANUEL", "admin");
        assertEquals(ImportStatut.SUCCES, first.getStatut());

        ImportJob second = importService.executeImport("varietes_20261202-0800.csv", null, content, "MANUEL", "admin");
        assertEquals(ImportStatut.DOUBLON_IGNORE, second.getStatut());
        assertEquals(1, varieteRepository.count());
    }

    @Test
    void IMP04_et_IMP07_maturiteHorsPlageEtRelevePlusAncienNePasEcraserRecent() {
        Variete v = varieteRepository.save(new Variete(null, "CHEM", "Chemlali", 0.75, 2.0, true));
        Verger verger = vergerRepository.save(new Verger(null, "VRG-1", "Verger 1", agriculteur.getId(), "Sfax",
                new GeoJsonPoint(10.75, 34.74), 5.0, SourcePosition.AUTO, 10.0, 100, 2010, true));
        Parcelle parcelle = parcelleRepository.save(new Parcelle(null, verger.getId(), "P1", v.getId(), 5.0, true));

        String recentJson = "[{\"vergerCode\":\"VRG-1\",\"parcelleNom\":\"P1\",\"horodatage\":\"2026-12-02T10:00:00Z\",\"indiceMaturite\":0.85,\"source\":\"CAP1\"}]";
        ImportJob jobRecent = importService.executeImport("releves_maturite_20261202-1000.json", null, recentJson.getBytes(StandardCharsets.UTF_8), "MANUEL", "admin");
        assertEquals(ImportStatut.SUCCES, jobRecent.getStatut());

        String olderAndOutOfRange = "["
                + "{\"vergerCode\":\"VRG-1\",\"parcelleNom\":\"P1\",\"horodatage\":\"2026-11-01T10:00:00Z\",\"indiceMaturite\":0.30,\"source\":\"CAP1\"},"
                + "{\"vergerCode\":\"VRG-1\",\"parcelleNom\":\"P1\",\"horodatage\":\"2026-12-02T11:00:00Z\",\"indiceMaturite\":1.40,\"source\":\"CAP1\"}"
                + "]";
        ImportJob jobOld = importService.executeImport("releves_maturite_20261202-1100.json", null, olderAndOutOfRange.getBytes(StandardCharsets.UTF_8), "MANUEL", "admin");
        assertEquals(ImportStatut.PARTIEL, jobOld.getStatut());

        Parcelle reloaded = parcelleRepository.findById(parcelle.getId()).orElseThrow();
        assertEquals(0.85, reloaded.getIndiceMaturite());
        assertEquals(Instant.parse("2026-12-02T10:00:00Z"), reloaded.getDateReleveMaturite());
    }

    @Test
    void IMP08_importSimultaneVerrouOccupe_retourne409() {
        String owner = importLockService.tryAcquire();
        assertNotNull(owner);
        try {
            byte[] content = "code,nom,seuilMaturite,rendementMoyenTHa\nZAL,Zalmati,0.75,2.0\n".getBytes(StandardCharsets.UTF_8);
            assertThrows(BusinessConflictException.class,
                    () -> importService.executeImport("varietes_20261202-1200.csv", null, content, "MANUEL", "admin"));
        } finally {
            importLockService.release(owner);
        }
    }

    @Test
    void IMP09_repertoireAbsent_aucuneErreurFatale() {
        ImportScheduler scheduler = new ImportScheduler(importService, "./dossier_inexistant_j09", true);
        assertDoesNotThrow(scheduler::processInboxOnce);
    }

    @Test
    void IMP11_capacitePressoirSousUtilisee_rejetLigne() {
        pressoirRepository.save(new Pressoir(null, "PRS-1", "Pressoir 1", "Sfax",
                new GeoJsonPoint(10.75, 34.74), 50000.0, 20000.0, StatutPressoir.OUVERT, true));
        String json = "[{\"pressoirCode\":\"PRS-1\",\"horodatage\":\"2026-12-02T12:00:00Z\",\"capaciteTotaleKg\":15000.0}]";
        ImportJob job = importService.executeImport("capacite_pressoirs_20261202-1200.json", null, json.getBytes(StandardCharsets.UTF_8), "MANUEL", "admin");
        assertEquals(ImportStatut.ECHEC, job.getStatut());
        assertEquals(1, job.getTotalRejetees());
    }

    @Test
    void IMP14_meteoAberranteEtValeurManquanteNull_respecte() {
        String csv = "zone;horodatage;temperatureC;humiditePct;pluieMm;ventKmh\n"
                + "SFAX_NORD;2026-12-02T08:00:00Z;20,5;;0,0;10,0\n"
                + "SFAX_SUD;2026-12-02T08:00:00Z;80,0;50,0;-5,0;10,0\n";
        ImportJob job = importService.executeImport("meteo_20261202-0800.csv", null, csv.getBytes(StandardCharsets.UTF_8), "MANUEL", "admin");
        assertEquals(ImportStatut.PARTIEL, job.getStatut());
        assertEquals(1, meteoReleveRepository.count());
        var nord = meteoReleveRepository.findByZoneAndHorodatage("SFAX_NORD", Instant.parse("2026-12-02T08:00:00Z")).orElseThrow();
        assertNull(nord.getHumiditePct());
        assertEquals(20.5, nord.getTemperatureC());
    }
}
