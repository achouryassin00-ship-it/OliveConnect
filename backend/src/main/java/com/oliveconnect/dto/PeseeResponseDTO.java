package com.oliveconnect.dto;

import com.oliveconnect.entity.CorrectionPesee;
import com.oliveconnect.entity.EvaluationQualite;
import com.oliveconnect.entity.NiveauEcart;
import com.oliveconnect.entity.Pesee;

import java.time.Instant;
import java.util.List;

public record PeseeResponseDTO(
        String id,
        String reference,
        String receptionId,
        String pressoirId,
        String pressoirCode,
        String tourneeId,
        String tourneeCode,
        String recolteId,
        String recolteReference,
        String vergerId,
        String vergerNom,
        String unite,
        Double poidsBrutKg,
        Double tareKg,
        Double poidsInitialKg,
        Double poidsNetKg,
        Double quantiteEstimeeKg,
        Double quantiteDeclareeTerrainKg,
        Double ecartTerrainKg,
        Double ecartTerrainPct,
        Double ecartEstimationKg,
        Double ecartEstimationPct,
        NiveauEcart niveauEcart,
        boolean ecartSignificatif,
        String motifEcart,
        boolean corrigee,
        List<CorrectionPesee> corrections,
        EvaluationQualite qualite,
        List<EvaluationQualite> qualiteHistorique,
        String peseParId,
        String peseParNom,
        String peseParRole,
        Instant horodatagePesee,
        Long version,
        Instant createdAt,
        Instant updatedAt
) {
    public static PeseeResponseDTO fromEntity(Pesee p) {
        if (p == null) return null;
        return new PeseeResponseDTO(
                p.getId(),
                p.getReference(),
                p.getReceptionId(),
                p.getPressoirId(),
                p.getPressoirCode(),
                p.getTourneeId(),
                p.getTourneeCode(),
                p.getRecolteId(),
                p.getRecolteReference(),
                p.getVergerId(),
                p.getVergerNom(),
                p.getUnite(),
                p.getPoidsBrutKg(),
                p.getTareKg(),
                p.getPoidsInitialKg(),
                p.getPoidsNetKg(),
                p.getQuantiteEstimeeKg(),
                p.getQuantiteDeclareeTerrainKg(),
                p.getEcartTerrainKg(),
                p.getEcartTerrainPct(),
                p.getEcartEstimationKg(),
                p.getEcartEstimationPct(),
                p.getNiveauEcart(),
                p.isEcartSignificatif(),
                p.getMotifEcart(),
                p.isCorrigee(),
                p.getCorrections(),
                p.getQualite(),
                p.getQualiteHistorique(),
                p.getPeseParId(),
                p.getPeseParNom(),
                p.getPeseParRole(),
                p.getHorodatagePesee(),
                p.getVersion(),
                p.getCreatedAt(),
                p.getUpdatedAt()
        );
    }
}
