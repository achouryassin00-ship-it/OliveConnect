package com.oliveconnect.dto;

import com.oliveconnect.entity.Pressoir;
import com.oliveconnect.entity.StatutPressoir;

import java.time.Instant;

public record PressoirResponseDTO(
        String id,
        String code,
        String nom,
        String commune,
        Double longitude,
        Double latitude,
        Double capaciteTotaleKg,
        Double capaciteUtiliseeKg,
        Double capaciteDisponibleKg,
        StatutPressoir statut,
        boolean actif,
        Long version,
        Instant createdAt,
        Instant updatedAt
) {
    public static PressoirResponseDTO fromEntity(Pressoir p) {
        if (p == null) return null;
        Double lng = p.getLocalisation() != null ? p.getLocalisation().getX() : null;
        Double lat = p.getLocalisation() != null ? p.getLocalisation().getY() : null;
        return new PressoirResponseDTO(
                p.getId(),
                p.getCode(),
                p.getNom(),
                p.getCommune(),
                lng,
                lat,
                p.getCapaciteTotaleKg(),
                p.getCapaciteUtiliseeKg(),
                p.getCapaciteDisponibleKg(),
                p.getStatut(),
                p.isActif(),
                p.getVersion(),
                p.getCreatedAt(),
                p.getUpdatedAt()
        );
    }
}
