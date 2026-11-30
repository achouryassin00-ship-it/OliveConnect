package com.oliveconnect.dto;

import com.oliveconnect.entity.StatutTournee;

import java.time.Instant;
import java.util.List;

public record TourneeEligibleDTO(
        String id,
        String code,
        StatutTournee statut,
        Instant debut,
        Instant fin,
        String chefEquipeNom,
        List<String> benneIds,
        List<String> bennesLabels,
        List<LigneCollecteEligible> recoltesCollectees,
        Double quantiteDeclareeTotaleKg,
        List<String> recoltesNonCollecteesIds,
        boolean tourneePartielle
) {
    public record LigneCollecteEligible(
            String recolteId,
            String reference,
            String vergerId,
            String vergerNom,
            Double quantiteEstimeeKg,
            Double quantiteDeclareeTerrainKg
    ) {
    }
}
