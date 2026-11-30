package com.oliveconnect.dto;

import java.time.Instant;

public record PressoirHistoriqueItemDTO(
        String typeOperation,
        String reference,
        String pressoirId,
        String pressoirCode,
        String tourneeId,
        String tourneeCode,
        String recolteId,
        String recolteReference,
        Double valeurKg,
        Double valeurInitialeKg,
        String gradeQualite,
        String motif,
        String acteurId,
        String acteurNom,
        String acteurRole,
        Instant horodatage
) {
}
