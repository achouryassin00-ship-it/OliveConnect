package com.oliveconnect.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public record DashboardIndicateursDTO(
        PeriodeInfo periode,
        long collectesActives,
        double tonnageDeclareTerrainKg,
        double tonnagePeseNetKg,
        double tonnagePeseInitialKg,
        long nombrePesees,
        long nombrePeseesCorrigees,
        long nombreReceptions,
        long nombreAnomaliesEcart,
        double ecartMoyenTerrainPressoirKg,
        long alertesMaturiteOuvertes,
        double tauxRealisationPct,
        double capacitePressoirsTotaleKg,
        double capacitePressoirsUtiliseeKg,
        double tauxOccupationPressoirsPct,
        Map<String, StatutCollecteStat> collectesParStatut,
        Map<String, Long> tourneesParStatut,
        List<VolumeJournalier> volumesJournaliers,
        List<PressoirOccupation> occupationPressoirs,
        Map<String, String> documentationIndicateurs
) {
    public record PeriodeInfo(
            String timezone,
            LocalDate dateDebut,
            LocalDate dateFin,
            Instant debutUtc,
            Instant finExclueUtc
    ) {
    }

    public record StatutCollecteStat(
            long count,
            double quantiteEstimeeKg
    ) {
    }

    public record VolumeJournalier(
            LocalDate date,
            double poidsNetKg,
            long nombrePesees
    ) {
    }

    public record PressoirOccupation(
            String pressoirId,
            String code,
            String nom,
            double capaciteTotaleKg,
            double capaciteUtiliseeKg,
            double capaciteDisponibleKg,
            double tauxOccupationPct
    ) {
    }
}
