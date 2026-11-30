package com.oliveconnect.dto;

import com.oliveconnect.entity.LigneReception;
import com.oliveconnect.entity.ReceptionPressoir;
import com.oliveconnect.entity.StatutReception;

import java.time.Instant;
import java.util.List;

public record ReceptionResponseDTO(
        String id,
        String reference,
        String pressoirId,
        String pressoirCode,
        String pressoirNom,
        String tourneeId,
        String tourneeCode,
        List<String> benneIds,
        List<LigneReception> lignes,
        Double quantiteEstimeeTotaleKg,
        Double quantiteDeclareeTotaleKg,
        Double quantiteReserveeKg,
        boolean tourneePartielle,
        List<String> recoltesNonCollecteesIds,
        StatutReception statut,
        String receptionneParId,
        String receptionneParNom,
        String receptionneParRole,
        Instant horodatageReception,
        String observations,
        Long version,
        Instant createdAt,
        Instant updatedAt
) {
    public static ReceptionResponseDTO fromEntity(ReceptionPressoir r) {
        if (r == null) return null;
        return new ReceptionResponseDTO(
                r.getId(),
                r.getReference(),
                r.getPressoirId(),
                r.getPressoirCode(),
                r.getPressoirNom(),
                r.getTourneeId(),
                r.getTourneeCode(),
                r.getBenneIds(),
                r.getLignes(),
                r.getQuantiteEstimeeTotaleKg(),
                r.getQuantiteDeclareeTotaleKg(),
                r.getQuantiteReserveeKg(),
                r.isTourneePartielle(),
                r.getRecoltesNonCollecteesIds(),
                r.getStatut(),
                r.getReceptionneParId(),
                r.getReceptionneParNom(),
                r.getReceptionneParRole(),
                r.getHorodatageReception(),
                r.getObservations(),
                r.getVersion(),
                r.getCreatedAt(),
                r.getUpdatedAt()
        );
    }
}
