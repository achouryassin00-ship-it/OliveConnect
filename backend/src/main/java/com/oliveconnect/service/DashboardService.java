package com.oliveconnect.service;

import com.oliveconnect.dto.DashboardIndicateursDTO;
import com.oliveconnect.entity.*;
import com.oliveconnect.exception.ValidationException;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;
import org.springframework.data.mongodb.core.aggregation.DateOperators;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

@Service
public class DashboardService {

    public static final ZoneId TUNIS_ZONE = ZoneId.of("Africa/Tunis");
    private static final int MAX_PERIOD_DAYS = 366;

    private final MongoTemplate mongoTemplate;
    private final Clock clock;

    public DashboardService(MongoTemplate mongoTemplate, Clock clock) {
        this.mongoTemplate = mongoTemplate;
        this.clock = clock;
    }

    public DashboardIndicateursDTO getIndicateurs(LocalDate rawDateDebut, LocalDate rawDateFin) {
        LocalDate todayTunis = LocalDate.now(clock.withZone(TUNIS_ZONE));
        LocalDate dateFin = rawDateFin != null ? rawDateFin : todayTunis;
        LocalDate dateDebut = rawDateDebut != null ? rawDateDebut : dateFin.minusDays(6);

        if (dateDebut.isAfter(dateFin)) {
            throw new ValidationException(
                    "La date de début doit être antérieure ou égale à la date de fin.",
                    Map.of("dateDebut", "Intervalle de dates invalide.")
            );
        }
        if (dateDebut.plusDays(MAX_PERIOD_DAYS).isBefore(dateFin)) {
            throw new ValidationException(
                    "La période maximale consultable est de " + MAX_PERIOD_DAYS + " jours.",
                    Map.of("dateFin", "Réduisez la fenêtre d'analyse.")
            );
        }

        Instant debutUtc = dateDebut.atStartOfDay(TUNIS_ZONE).toInstant();
        Instant finExclueUtc = dateFin.plusDays(1).atStartOfDay(TUNIS_ZONE).toInstant();
        DashboardIndicateursDTO.PeriodeInfo periode = new DashboardIndicateursDTO.PeriodeInfo(
                TUNIS_ZONE.getId(), dateDebut, dateFin, debutUtc, finExclueUtc
        );

        // 1. Agrégation sur `recoltes` par statut
        Map<String, DashboardIndicateursDTO.StatutCollecteStat> collectesParStatut = aggregateRecoltesByStatut();
        long collectesActives = sumStatutCounts(collectesParStatut,
                StatutRecolte.DEMANDEE, StatutRecolte.VALIDEE, StatutRecolte.PLANIFIEE, StatutRecolte.EN_COURS);
        long recoltesRealisees = sumStatutCounts(collectesParStatut,
                StatutRecolte.LIVREE, StatutRecolte.PESEE, StatutRecolte.ARCHIVEE);
        long recoltesEngagees = recoltesRealisees + sumStatutCounts(collectesParStatut,
                StatutRecolte.VALIDEE, StatutRecolte.PLANIFIEE, StatutRecolte.EN_COURS, StatutRecolte.INTERROMPUE);
        double tauxRealisationPct = recoltesEngagees > 0
                ? round2((recoltesRealisees * 100.0) / recoltesEngagees)
                : 0.0;

        // 2. Agrégation sur `tournees` : tonnage déclaré terrain (inclus TERMINEE et INTERROMPUE partielles)
        double tonnageDeclareTerrainKg = aggregateTonnageDeclareTerrain(debutUtc, finExclueUtc);
        Map<String, Long> tourneesParStatut = aggregateTourneesByStatut(debutUtc, finExclueUtc);

        // 3. Agrégation sur `pesees` : totaux nets courants (après corrections), initiaux, écarts et séries journalières Africa/Tunis
        PeseeAggregateSummary peseeSummary = aggregatePeseesSummary(debutUtc, finExclueUtc);
        long nombrePeseesCorrigees = countPeseesMatching(debutUtc, finExclueUtc, Criteria.where("corrigee").is(true));
        long nombreAnomaliesEcart = countPeseesMatching(debutUtc, finExclueUtc, Criteria.where("ecartSignificatif").is(true));
        List<DashboardIndicateursDTO.VolumeJournalier> volumesJournaliers =
                aggregateDailyVolumes(dateDebut, dateFin, debutUtc, finExclueUtc);

        // 4. Agrégation sur `receptions`
        long nombreReceptions = countReceptionsInPeriod(debutUtc, finExclueUtc);

        // 5. Agrégation sur `alertes` (MATURITE + OUVERTE)
        long alertesMaturiteOuvertes = countOpenMaturiteAlertes();

        // 6. Agrégation sur `pressoirs`
        PressoirCapacityAggregate pressoirAgg = aggregatePressoirs();

        Map<String, String> docs = new LinkedHashMap<>();
        docs.put("collectesActives", "Unité : demandes. Instanciation courante (statuts DEMANDEE, VALIDEE, PLANIFIEE, EN_COURS).");
        docs.put("tonnageDeclareTerrainKg", "Unité : kg. Somme des opérations terrain dans `tournees.operations` horodatées sur la période Africa/Tunis (tournées EN_COURS, TERMINEE, INTERROMPUE).");
        docs.put("tonnagePeseNetKg", "Unité : kg. Somme des `poidsNetKg` courants dans `pesees` sur la période Africa/Tunis (reflète les corrections de pesée).");
        docs.put("tauxRealisationPct", "Unité : %. Ratio (LIVREE + PESEE + ARCHIVEE) / (VALIDEE + PLANIFIEE + EN_COURS + INTERROMPUE + LIVREE + PESEE + ARCHIVEE).");
        docs.put("alertesMaturiteOuvertes", "Unité : alertes. Alertes catégorie MATURITE au statut OUVERTE.");
        docs.put("occupationPressoirs", "Unité : kg et %. Agrégation des pressoirs actifs (`capaciteUtiliseeKg` / `capaciteTotaleKg`).");

        return new DashboardIndicateursDTO(
                periode,
                collectesActives,
                round3(tonnageDeclareTerrainKg),
                round3(peseeSummary.totalNetKg()),
                round3(peseeSummary.totalInitialKg()),
                peseeSummary.count(),
                nombrePeseesCorrigees,
                nombreReceptions,
                nombreAnomaliesEcart,
                peseeSummary.count() > 0 ? round3(peseeSummary.totalEcartKg() / peseeSummary.count()) : 0.0,
                alertesMaturiteOuvertes,
                tauxRealisationPct,
                round3(pressoirAgg.capaciteTotaleKg()),
                round3(pressoirAgg.capaciteUtiliseeKg()),
                pressoirAgg.tauxOccupationPct(),
                collectesParStatut,
                tourneesParStatut,
                volumesJournaliers,
                pressoirAgg.details(),
                docs
        );
    }

    private Map<String, DashboardIndicateursDTO.StatutCollecteStat> aggregateRecoltesByStatut() {
        Aggregation agg = Aggregation.newAggregation(
                Aggregation.group("statut")
                        .count().as("count")
                        .sum("quantiteEstimeeKg").as("quantiteEstimeeKg")
        );
        AggregationResults<Document> results = mongoTemplate.aggregate(agg, Recolte.class, Document.class);
        Map<String, DashboardIndicateursDTO.StatutCollecteStat> map = new LinkedHashMap<>();
        for (Document doc : results.getMappedResults()) {
            String statut = String.valueOf(doc.get("_id"));
            long count = toLong(doc.get("count"));
            double estKg = round3(toDouble(doc.get("quantiteEstimeeKg")));
            map.put(statut, new DashboardIndicateursDTO.StatutCollecteStat(count, estKg));
        }
        return map;
    }

    private double aggregateTonnageDeclareTerrain(Instant debutUtc, Instant finExclueUtc) {
        Aggregation agg = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("actif").is(true)
                        .and("statut").in(StatutTournee.EN_COURS, StatutTournee.TERMINEE, StatutTournee.INTERROMPUE)),
                Aggregation.unwind("operations"),
                Aggregation.match(Criteria.where("operations.quantiteKg").gt(0)
                        .and("operations.horodatage").gte(debutUtc).lt(finExclueUtc)),
                Aggregation.group().sum("operations.quantiteKg").as("totalKg")
        );
        Document doc = mongoTemplate.aggregate(agg, Tournee.class, Document.class).getUniqueMappedResult();
        return doc != null ? toDouble(doc.get("totalKg")) : 0.0;
    }

    private Map<String, Long> aggregateTourneesByStatut(Instant debutUtc, Instant finExclueUtc) {
        Aggregation agg = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("actif").is(true)
                        .and("debut").gte(debutUtc).lt(finExclueUtc)),
                Aggregation.group("statut").count().as("count")
        );
        AggregationResults<Document> results = mongoTemplate.aggregate(agg, Tournee.class, Document.class);
        Map<String, Long> map = new LinkedHashMap<>();
        for (Document doc : results.getMappedResults()) {
            map.put(String.valueOf(doc.get("_id")), toLong(doc.get("count")));
        }
        return map;
    }

    private record PeseeAggregateSummary(double totalNetKg, double totalInitialKg, double totalEcartKg, long count) {
    }

    private PeseeAggregateSummary aggregatePeseesSummary(Instant debutUtc, Instant finExclueUtc) {
        Aggregation agg = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("horodatagePesee").gte(debutUtc).lt(finExclueUtc)),
                Aggregation.group()
                        .sum("poidsNetKg").as("totalNetKg")
                        .sum("poidsInitialKg").as("totalInitialKg")
                        .sum("ecartTerrainKg").as("totalEcartKg")
                        .count().as("count")
        );
        Document doc = mongoTemplate.aggregate(agg, Pesee.class, Document.class).getUniqueMappedResult();
        if (doc == null) {
            return new PeseeAggregateSummary(0.0, 0.0, 0.0, 0L);
        }
        return new PeseeAggregateSummary(
                toDouble(doc.get("totalNetKg")),
                toDouble(doc.get("totalInitialKg")),
                toDouble(doc.get("totalEcartKg")),
                toLong(doc.get("count"))
        );
    }

    private long countPeseesMatching(Instant debutUtc, Instant finExclueUtc, Criteria extra) {
        Aggregation agg = Aggregation.newAggregation(
                Aggregation.match(new Criteria().andOperator(
                        Criteria.where("horodatagePesee").gte(debutUtc).lt(finExclueUtc),
                        extra
                )),
                Aggregation.count().as("total")
        );
        Document doc = mongoTemplate.aggregate(agg, Pesee.class, Document.class).getUniqueMappedResult();
        return doc != null ? toLong(doc.get("total")) : 0L;
    }

    private List<DashboardIndicateursDTO.VolumeJournalier> aggregateDailyVolumes(
            LocalDate dateDebut, LocalDate dateFin, Instant debutUtc, Instant finExclueUtc) {
        Aggregation agg = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("horodatagePesee").gte(debutUtc).lt(finExclueUtc)),
                Aggregation.project("poidsNetKg")
                        .and(DateOperators.DateToString.dateOf("horodatagePesee")
                                .toString("%Y-%m-%d")
                                .withTimezone(DateOperators.Timezone.valueOf(TUNIS_ZONE.getId())))
                        .as("jour"),
                Aggregation.group("jour")
                        .sum("poidsNetKg").as("poidsNetKg")
                        .count().as("nombrePesees")
        );
        AggregationResults<Document> results = mongoTemplate.aggregate(agg, Pesee.class, Document.class);
        Map<LocalDate, Document> byDay = new HashMap<>();
        for (Document doc : results.getMappedResults()) {
            Object id = doc.get("_id");
            if (id != null) {
                byDay.put(LocalDate.parse(String.valueOf(id)), doc);
            }
        }

        List<DashboardIndicateursDTO.VolumeJournalier> series = new ArrayList<>();
        for (LocalDate d = dateDebut; !d.isAfter(dateFin); d = d.plusDays(1)) {
            Document doc = byDay.get(d);
            double net = doc != null ? round3(toDouble(doc.get("poidsNetKg"))) : 0.0;
            long count = doc != null ? toLong(doc.get("nombrePesees")) : 0L;
            series.add(new DashboardIndicateursDTO.VolumeJournalier(d, net, count));
        }
        return series;
    }

    private long countReceptionsInPeriod(Instant debutUtc, Instant finExclueUtc) {
        Aggregation agg = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("horodatageReception").gte(debutUtc).lt(finExclueUtc)),
                Aggregation.count().as("total")
        );
        Document doc = mongoTemplate.aggregate(agg, ReceptionPressoir.class, Document.class).getUniqueMappedResult();
        return doc != null ? toLong(doc.get("total")) : 0L;
    }

    private long countOpenMaturiteAlertes() {
        Aggregation agg = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("statut").is(StatutAlerte.OUVERTE)
                        .and("categorie").is(CategorieAlerte.MATURITE)),
                Aggregation.count().as("total")
        );
        Document doc = mongoTemplate.aggregate(agg, Alerte.class, Document.class).getUniqueMappedResult();
        return doc != null ? toLong(doc.get("total")) : 0L;
    }

    private record PressoirCapacityAggregate(
            double capaciteTotaleKg,
            double capaciteUtiliseeKg,
            double tauxOccupationPct,
            List<DashboardIndicateursDTO.PressoirOccupation> details
    ) {
    }

    private PressoirCapacityAggregate aggregatePressoirs() {
        Aggregation agg = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("actif").is(true)),
                Aggregation.project("code", "nom", "capaciteTotaleKg", "capaciteUtiliseeKg")
        );
        List<Document> docs = mongoTemplate.aggregate(agg, Pressoir.class, Document.class).getMappedResults();
        double totalCap = 0.0;
        double totalUsed = 0.0;
        List<DashboardIndicateursDTO.PressoirOccupation> details = new ArrayList<>();
        for (Document doc : docs) {
            String id = String.valueOf(doc.get("_id"));
            String code = String.valueOf(doc.get("code"));
            String nom = String.valueOf(doc.get("nom"));
            double cap = toDouble(doc.get("capaciteTotaleKg"));
            double used = toDouble(doc.get("capaciteUtiliseeKg"));
            double dispo = Math.max(0.0, cap - used);
            double pct = cap > 0 ? round2((used * 100.0) / cap) : 0.0;
            totalCap += cap;
            totalUsed += used;
            details.add(new DashboardIndicateursDTO.PressoirOccupation(id, code, nom, round3(cap), round3(used), round3(dispo), pct));
        }
        details.sort(Comparator.comparing(DashboardIndicateursDTO.PressoirOccupation::code));
        double globalPct = totalCap > 0 ? round2((totalUsed * 100.0) / totalCap) : 0.0;
        return new PressoirCapacityAggregate(totalCap, totalUsed, globalPct, details);
    }

    private long sumStatutCounts(Map<String, DashboardIndicateursDTO.StatutCollecteStat> map, StatutRecolte... statuts) {
        long sum = 0L;
        for (StatutRecolte s : statuts) {
            DashboardIndicateursDTO.StatutCollecteStat stat = map.get(s.name());
            if (stat != null) {
                sum += stat.count();
            }
        }
        return sum;
    }

    private long toLong(Object val) {
        return val instanceof Number n ? n.longValue() : 0L;
    }

    private double toDouble(Object val) {
        return val instanceof Number n ? n.doubleValue() : 0.0;
    }

    private double round3(double v) {
        return BigDecimal.valueOf(v).setScale(3, RoundingMode.HALF_UP).doubleValue();
    }

    private double round2(double v) {
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
