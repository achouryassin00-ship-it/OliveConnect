package com.oliveconnect.dto;

import java.util.List;

public record OrientationPressoirDTO(
        String tourneeId,
        String tourneeCode,
        Double chargeRequiseKg,
        PressoirRecommandation recommande,
        List<PressoirRecommandation> candidats
) {
    public record PressoirRecommandation(
            String pressoirId,
            String code,
            String nom,
            String commune,
            Double capaciteDisponibleKg,
            Double distanceKm,
            boolean capaciteSuffisante,
            double score
    ) {
    }
}
