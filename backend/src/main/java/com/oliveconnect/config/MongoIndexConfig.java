package com.oliveconnect.config;

import com.oliveconnect.entity.Alerte;
import com.oliveconnect.entity.Parcelle;
import com.oliveconnect.entity.Pesee;
import com.oliveconnect.entity.Pressoir;
import com.oliveconnect.entity.Recolte;
import com.oliveconnect.entity.ReceptionPressoir;
import com.oliveconnect.entity.Ressource;
import com.oliveconnect.entity.Tournee;
import com.oliveconnect.entity.User;
import com.oliveconnect.entity.Variete;
import com.oliveconnect.entity.Verger;
import com.oliveconnect.importation.entity.ImportJob;
import com.oliveconnect.importation.entity.MeteoReleve;
import com.oliveconnect.importation.entity.ReleveMaturite;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.GeoSpatialIndexType;
import org.springframework.data.mongodb.core.index.GeospatialIndex;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.PartialIndexFilter;
import org.springframework.data.mongodb.core.query.Criteria;

@Configuration
public class MongoIndexConfig {

    private static final Logger log = LoggerFactory.getLogger(MongoIndexConfig.class);

    private final MongoTemplate mongoTemplate;

    public MongoIndexConfig(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void initIndexes() {
        log.info("Initialisation explicite et idempotente des index MongoDB...");

        createUsersIndexes();
        createVergersIndexes();
        createParcellesIndexes();
        createVarietesIndexes();
        createRecoltesIndexes();
        createRessourcesIndexes();
        createTourneesIndexes();
        createPressoirsIndexes();
        createReceptionsIndexes();
        createPeseesIndexes();
        createAlertesIndexes();
        createImportIndexes();

        log.info("Tous les index MongoDB ont été initialisés avec succès.");
    }

    public void createUsersIndexes() {
        // CPT-01 : index unique sur email normalisé
        Index emailIndex = new Index().on("email", Sort.Direction.ASC).unique().named("idx_users_email_unique");
        mongoTemplate.indexOps(User.class).ensureIndex(emailIndex);
        log.info("Index créé ou vérifié : users [idx_users_email_unique]");
    }

    public void createVergersIndexes() {
        // VER-05 : index géospatial 2dsphere sur localisation
        GeospatialIndex geoIndex = new GeospatialIndex("localisation")
                .typed(GeoSpatialIndexType.GEO_2DSPHERE)
                .named("idx_vergers_localisation_2dsphere");
        try {
            mongoTemplate.indexOps(Verger.class).ensureIndex(geoIndex);
        } catch (Exception e) {
            log.warn("Recréation de l'index 2dsphere suite à conflit d'options : {}", e.getMessage());
            try {
                mongoTemplate.indexOps(Verger.class).dropIndex("idx_vergers_localisation_2dsphere");
                mongoTemplate.indexOps(Verger.class).ensureIndex(geoIndex);
            } catch (Exception ex) {
                log.error("Impossible de recréer l'index 2dsphere : {}", ex.getMessage());
            }
        }
        log.info("Index créé ou vérifié : vergers [idx_vergers_localisation_2dsphere] (2dsphere)");

        // Code unique
        Index codeIndex = new Index().on("code", Sort.Direction.ASC).unique().named("idx_vergers_code_unique");
        mongoTemplate.indexOps(Verger.class).ensureIndex(codeIndex);
        log.info("Index créé ou vérifié : vergers [idx_vergers_code_unique]");

        // Compound index proprietaireId + actif
        Index ownerActifIndex = new Index()
                .on("proprietaireId", Sort.Direction.ASC)
                .on("actif", Sort.Direction.ASC)
                .named("idx_vergers_owner_actif");
        mongoTemplate.indexOps(Verger.class).ensureIndex(ownerActifIndex);
        log.info("Index créé ou vérifié : vergers [idx_vergers_owner_actif]");
    }

    public void createParcellesIndexes() {
        // Compound index vergerId + actif
        Index vergerActifIndex = new Index()
                .on("vergerId", Sort.Direction.ASC)
                .on("actif", Sort.Direction.ASC)
                .named("idx_parcelles_verger_actif");
        mongoTemplate.indexOps(Parcelle.class).ensureIndex(vergerActifIndex);
        log.info("Index créé ou vérifié : parcelles [idx_parcelles_verger_actif]");

        // Index varieteId
        Index varieteIndex = new Index()
                .on("varieteId", Sort.Direction.ASC)
                .named("idx_parcelles_variete");
        mongoTemplate.indexOps(Parcelle.class).ensureIndex(varieteIndex);
        log.info("Index créé ou vérifié : parcelles [idx_parcelles_variete]");
    }

    public void createVarietesIndexes() {
        // Code unique
        Index codeIndex = new Index().on("code", Sort.Direction.ASC).unique().named("idx_varietes_code_unique");
        mongoTemplate.indexOps(Variete.class).ensureIndex(codeIndex);
        log.info("Index créé ou vérifié : varietes [idx_varietes_code_unique]");
    }

    public void createRecoltesIndexes() {
        Index referenceIndex = new Index().on("reference", Sort.Direction.ASC).unique().named("idx_recoltes_reference_unique");
        mongoTemplate.indexOps(Recolte.class).ensureIndex(referenceIndex);
        log.info("Index créé ou vérifié : recoltes [idx_recoltes_reference_unique]");

        Index ownerStatutDateIndex = new Index()
                .on("proprietaireId", Sort.Direction.ASC)
                .on("statut", Sort.Direction.ASC)
                .on("dateSouhaitee", Sort.Direction.ASC)
                .named("idx_recoltes_owner_statut_date");
        mongoTemplate.indexOps(Recolte.class).ensureIndex(ownerStatutDateIndex);
        log.info("Index créé ou vérifié : recoltes [idx_recoltes_owner_statut_date]");

        Index vergerStatutIndex = new Index()
                .on("vergerId", Sort.Direction.ASC)
                .on("statut", Sort.Direction.ASC)
                .named("idx_recoltes_verger_statut");
        mongoTemplate.indexOps(Recolte.class).ensureIndex(vergerStatutIndex);
        log.info("Index créé ou vérifié : recoltes [idx_recoltes_verger_statut]");

        Index activeDuplicateIndex = new Index()
                .on("vergerId", Sort.Direction.ASC)
                .on("dateSouhaitee", Sort.Direction.ASC)
                .unique()
                .partial(PartialIndexFilter.of(
                        Criteria.where("statut").in("DEMANDEE", "VALIDEE", "PLANIFIEE", "EN_COURS")
                ))
                .named("idx_recoltes_verger_date_active_unique");
        mongoTemplate.indexOps(Recolte.class).ensureIndex(activeDuplicateIndex);
        log.info("Index créé ou vérifié : recoltes [idx_recoltes_verger_date_active_unique]");

        Index idempotencyIndex = new Index()
                .on("proprietaireId", Sort.Direction.ASC)
                .on("idempotencyKey", Sort.Direction.ASC)
                .unique()
                .partial(PartialIndexFilter.of(new Document("idempotencyKey", new Document("$type", "string"))))
                .named("idx_recoltes_owner_idempotency_unique");
        mongoTemplate.indexOps(Recolte.class).ensureIndex(idempotencyIndex);
        log.info("Index créé ou vérifié : recoltes [idx_recoltes_owner_idempotency_unique]");
    }

    public void createRessourcesIndexes() {
        Index codeIndex = new Index().on("code", Sort.Direction.ASC).unique().named("idx_ressources_code_unique");
        mongoTemplate.indexOps(Ressource.class).ensureIndex(codeIndex);
        log.info("Index créé ou vérifié : ressources [idx_ressources_code_unique]");

        Index typeActifStatutIndex = new Index()
                .on("type", Sort.Direction.ASC)
                .on("actif", Sort.Direction.ASC)
                .on("statut", Sort.Direction.ASC)
                .named("idx_ressources_type_actif_statut");
        mongoTemplate.indexOps(Ressource.class).ensureIndex(typeActifStatutIndex);
        log.info("Index créé ou vérifié : ressources [idx_ressources_type_actif_statut]");
    }

    public void createTourneesIndexes() {
        Index codeIndex = new Index().on("code", Sort.Direction.ASC).unique().named("idx_tournees_code_unique");
        mongoTemplate.indexOps(Tournee.class).ensureIndex(codeIndex);
        log.info("Index créé ou vérifié : tournees [idx_tournees_code_unique]");

        Index tracteurCreneauIndex = new Index()
                .on("tracteurIds", Sort.Direction.ASC)
                .on("debut", Sort.Direction.ASC)
                .on("fin", Sort.Direction.ASC)
                .named("idx_tournees_tracteur_debut_fin");
        mongoTemplate.indexOps(Tournee.class).ensureIndex(tracteurCreneauIndex);
        log.info("Index créé ou vérifié : tournees [idx_tournees_tracteur_debut_fin]");

        Index benneCreneauIndex = new Index()
                .on("benneIds", Sort.Direction.ASC)
                .on("debut", Sort.Direction.ASC)
                .on("fin", Sort.Direction.ASC)
                .named("idx_tournees_benne_debut_fin");
        mongoTemplate.indexOps(Tournee.class).ensureIndex(benneCreneauIndex);
        log.info("Index créé ou vérifié : tournees [idx_tournees_benne_debut_fin]");

        Index ouvrierCreneauIndex = new Index()
                .on("ouvrierIds", Sort.Direction.ASC)
                .on("debut", Sort.Direction.ASC)
                .on("fin", Sort.Direction.ASC)
                .named("idx_tournees_ouvrier_debut_fin");
        mongoTemplate.indexOps(Tournee.class).ensureIndex(ouvrierCreneauIndex);
        log.info("Index créé ou vérifié : tournees [idx_tournees_ouvrier_debut_fin]");

        Index statutDebutIndex = new Index()
                .on("statut", Sort.Direction.ASC)
                .on("debut", Sort.Direction.ASC)
                .named("idx_tournees_statut_debut");
        mongoTemplate.indexOps(Tournee.class).ensureIndex(statutDebutIndex);
        log.info("Index créé ou vérifié : tournees [idx_tournees_statut_debut]");

        Index recolteIndex = new Index()
                .on("recolteIds", Sort.Direction.ASC)
                .named("idx_tournees_recolte");
        mongoTemplate.indexOps(Tournee.class).ensureIndex(recolteIndex);
        log.info("Index créé ou vérifié : tournees [idx_tournees_recolte]");
    }

    public void createPressoirsIndexes() {
        Index codeIndex = new Index().on("code", Sort.Direction.ASC).unique().named("idx_pressoirs_code_unique");
        mongoTemplate.indexOps(Pressoir.class).ensureIndex(codeIndex);
        log.info("Index créé ou vérifié : pressoirs [idx_pressoirs_code_unique]");

        Index actifStatutIndex = new Index()
                .on("actif", Sort.Direction.ASC)
                .on("statut", Sort.Direction.ASC)
                .named("idx_pressoirs_actif_statut");
        mongoTemplate.indexOps(Pressoir.class).ensureIndex(actifStatutIndex);
        log.info("Index créé ou vérifié : pressoirs [idx_pressoirs_actif_statut]");

        GeospatialIndex geoIndex = new GeospatialIndex("localisation")
                .typed(GeoSpatialIndexType.GEO_2DSPHERE)
                .named("idx_pressoirs_localisation_2dsphere");
        mongoTemplate.indexOps(Pressoir.class).ensureIndex(geoIndex);
        log.info("Index créé ou vérifié : pressoirs [idx_pressoirs_localisation_2dsphere]");
    }

    public void createReceptionsIndexes() {
        Index refIndex = new Index().on("reference", Sort.Direction.ASC).unique().named("idx_receptions_reference_unique");
        mongoTemplate.indexOps(ReceptionPressoir.class).ensureIndex(refIndex);
        log.info("Index créé ou vérifié : receptions [idx_receptions_reference_unique]");

        Index tourneeUniqueIndex = new Index().on("tourneeId", Sort.Direction.ASC).unique().named("idx_receptions_tournee_unique");
        mongoTemplate.indexOps(ReceptionPressoir.class).ensureIndex(tourneeUniqueIndex);
        log.info("Index créé ou vérifié : receptions [idx_receptions_tournee_unique]");

        Index pressoirHorodatageIndex = new Index()
                .on("pressoirId", Sort.Direction.ASC)
                .on("horodatageReception", Sort.Direction.DESC)
                .named("idx_receptions_pressoir_horodatage");
        mongoTemplate.indexOps(ReceptionPressoir.class).ensureIndex(pressoirHorodatageIndex);
        log.info("Index créé ou vérifié : receptions [idx_receptions_pressoir_horodatage]");

        Index idempotencyIndex = new Index()
                .on("idempotencyKey", Sort.Direction.ASC)
                .unique()
                .partial(PartialIndexFilter.of(new Document("idempotencyKey", new Document("$type", "string"))))
                .named("idx_receptions_idempotency_unique");
        mongoTemplate.indexOps(ReceptionPressoir.class).ensureIndex(idempotencyIndex);
        log.info("Index créé ou vérifié : receptions [idx_receptions_idempotency_unique]");
    }

    public void createPeseesIndexes() {
        Index refIndex = new Index().on("reference", Sort.Direction.ASC).unique().named("idx_pesees_reference_unique");
        mongoTemplate.indexOps(Pesee.class).ensureIndex(refIndex);
        log.info("Index créé ou vérifié : pesees [idx_pesees_reference_unique]");

        Index receptionRecolteUniqueIndex = new Index()
                .on("receptionId", Sort.Direction.ASC)
                .on("recolteId", Sort.Direction.ASC)
                .unique()
                .named("idx_pesees_reception_recolte_unique");
        mongoTemplate.indexOps(Pesee.class).ensureIndex(receptionRecolteUniqueIndex);
        log.info("Index créé ou vérifié : pesees [idx_pesees_reception_recolte_unique]");

        Index pressoirHorodatageIndex = new Index()
                .on("pressoirId", Sort.Direction.ASC)
                .on("horodatagePesee", Sort.Direction.DESC)
                .named("idx_pesees_pressoir_horodatage");
        mongoTemplate.indexOps(Pesee.class).ensureIndex(pressoirHorodatageIndex);
        log.info("Index créé ou vérifié : pesees [idx_pesees_pressoir_horodatage]");

        Index recolteIndex = new Index().on("recolteId", Sort.Direction.ASC).named("idx_pesees_recolte");
        mongoTemplate.indexOps(Pesee.class).ensureIndex(recolteIndex);
        log.info("Index créé ou vérifié : pesees [idx_pesees_recolte]");

        Index idempotencyIndex = new Index()
                .on("idempotencyKey", Sort.Direction.ASC)
                .unique()
                .partial(PartialIndexFilter.of(new Document("idempotencyKey", new Document("$type", "string"))))
                .named("idx_pesees_idempotency_unique");
        mongoTemplate.indexOps(Pesee.class).ensureIndex(idempotencyIndex);
        log.info("Index créé ou vérifié : pesees [idx_pesees_idempotency_unique]");
    }

    public void createAlertesIndexes() {
        Index openUniqueIndex = new Index()
                .on("parcelleId", Sort.Direction.ASC)
                .on("categorie", Sort.Direction.ASC)
                .unique()
                .partial(PartialIndexFilter.of(Criteria.where("statut").is("OUVERTE")))
                .named("idx_alertes_parcelle_categorie_ouverte_unique");
        mongoTemplate.indexOps(Alerte.class).ensureIndex(openUniqueIndex);
        log.info("Index créé ou vérifié : alertes [idx_alertes_parcelle_categorie_ouverte_unique]");

        Index statutCategorieDateIndex = new Index()
                .on("statut", Sort.Direction.ASC)
                .on("categorie", Sort.Direction.ASC)
                .on("horodatageDetection", Sort.Direction.DESC)
                .named("idx_alertes_statut_categorie_horodatage");
        mongoTemplate.indexOps(Alerte.class).ensureIndex(statutCategorieDateIndex);
        log.info("Index créé ou vérifié : alertes [idx_alertes_statut_categorie_horodatage]");

        Index vergerStatutIndex = new Index()
                .on("vergerId", Sort.Direction.ASC)
                .on("statut", Sort.Direction.ASC)
                .named("idx_alertes_verger_statut");
        mongoTemplate.indexOps(Alerte.class).ensureIndex(vergerStatutIndex);
        log.info("Index créé ou vérifié : alertes [idx_alertes_verger_statut]");
    }

    public void createImportIndexes() {
        // IMP-06 : unicité SHA-256 pour éviter le réimport d'un fichier déjà traité avec succès ou en cours
        Index sha256UniqueIndex = new Index()
                .on("sha256", Sort.Direction.ASC)
                .unique()
                .partial(PartialIndexFilter.of(
                        Criteria.where("statut").in("EN_COURS", "SUCCES", "PARTIEL")
                ))
                .named("idx_import_jobs_sha256_unique");
        mongoTemplate.indexOps(ImportJob.class).ensureIndex(sha256UniqueIndex);
        log.info("Index créé ou vérifié : import_jobs [idx_import_jobs_sha256_unique]");

        Index debutDescIndex = new Index()
                .on("debutUtc", Sort.Direction.DESC)
                .named("idx_import_jobs_debut");
        mongoTemplate.indexOps(ImportJob.class).ensureIndex(debutDescIndex);
        log.info("Index créé ou vérifié : import_jobs [idx_import_jobs_debut]");

        Index maturiteKeyIndex = new Index()
                .on("parcelleId", Sort.Direction.ASC)
                .on("horodatage", Sort.Direction.ASC)
                .on("source", Sort.Direction.ASC)
                .unique()
                .named("idx_releves_maturite_unique");
        mongoTemplate.indexOps(ReleveMaturite.class).ensureIndex(maturiteKeyIndex);
        log.info("Index créé ou vérifié : releves_maturite [idx_releves_maturite_unique]");

        Index meteoKeyIndex = new Index()
                .on("zone", Sort.Direction.ASC)
                .on("horodatage", Sort.Direction.ASC)
                .unique()
                .named("idx_meteo_zone_horodatage_unique");
        mongoTemplate.indexOps(MeteoReleve.class).ensureIndex(meteoKeyIndex);
        log.info("Index créé ou vérifié : meteo [idx_meteo_zone_horodatage_unique]");
    }
}
