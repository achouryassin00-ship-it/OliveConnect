package com.oliveconnect.dto;

import com.oliveconnect.entity.Alerte;
import com.oliveconnect.entity.CategorieAlerte;
import com.oliveconnect.entity.SeveriteAlerte;
import com.oliveconnect.entity.StatutAlerte;

import java.time.Instant;

public record AlerteResponseDTO(
        String id,
        CategorieAlerte categorie,
        SeveriteAlerte severite,
        StatutAlerte statut,
        String titre,
        String message,
        String vergerId,
        String vergerNom,
        String proprietaireId,
        String parcelleId,
        String parcelleNom,
        String varieteId,
        String varieteCode,
        Double indiceMaturite,
        Double seuilMaturite,
        Instant horodatageDetection,
        String traiteeParId,
        String traiteeParNom,
        String motifTraitement,
        Instant horodatageTraitement,
        Long version
) {
    public static AlerteResponseDTO fromEntity(Alerte a) {
        if (a == null) return null;
        return new AlerteResponseDTO(
                a.getId(),
                a.getCategorie(),
                a.getSeverite(),
                a.getStatut(),
                a.getTitre(),
                a.getMessage(),
                a.getVergerId(),
                a.getVergerNom(),
                a.getProprietaireId(),
                a.getParcelleId(),
                a.getParcelleNom(),
                a.getVarieteId(),
                a.getVarieteCode(),
                a.getIndiceMaturite(),
                a.getSeuilMaturite(),
                a.getHorodatageDetection(),
                a.getTraiteeParId(),
                a.getTraiteeParNom(),
                a.getMotifTraitement(),
                a.getHorodatageTraitement(),
                a.getVersion()
        );
    }
}
