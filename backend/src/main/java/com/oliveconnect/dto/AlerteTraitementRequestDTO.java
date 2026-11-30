package com.oliveconnect.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class AlerteTraitementRequestDTO {

    @Size(max = 500, message = "Le motif ne doit pas dépasser 500 caractères.")
    private String motif;

    @NotNull(message = "La version de l'alerte est obligatoire.")
    private Long version;

    public AlerteTraitementRequestDTO() {
    }

    public String getMotif() {
        return motif;
    }

    public void setMotif(String motif) {
        this.motif = motif;
    }

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long version) {
        this.version = version;
    }
}
